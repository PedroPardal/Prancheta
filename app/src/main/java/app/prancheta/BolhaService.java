package app.prancheta;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;

/** Mantém a bolha por cima do jogo. Não lê a tela e não toca no jogo; da rede, só baixa as fotos. */
public final class BolhaService extends Service {

    static final String PARAR = "app.prancheta.PARAR";
    static final String PREFS = "prancheta";
    private static final int TIPO_SOBREPOSICAO = 2038; // TYPE_APPLICATION_OVERLAY (Android 8+)
    private static final int AVISO_ID = 1;

    static volatile boolean ligada;

    private WindowManager janelas;
    private SharedPreferences prefs;
    private BolhaView bolha;
    private WindowManager.LayoutParams posBolha;
    private PainelView painel;

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        janelas = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        startForeground(AVISO_ID, notificacao());
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        ligada = true;
        mostrarBolha();
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && PARAR.equals(i.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        ligada = false;
        remover(painel);
        remover(bolha);
        painel = null;
        bolha = null;
        super.onDestroy();
    }

    /** Girou a tela (o TFT abre deitado): fecha o painel e traz a bolha de volta para a borda. */
    @Override
    public void onConfigurationChanged(Configuration nova) {
        super.onConfigurationChanged(nova);
        if (bolha == null) return;
        fecharPainel();
        encostar();
    }

    // ---------- bolha ----------

    private WindowManager.LayoutParams parametros(int largura, int altura) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                largura, altura, TIPO_SOBREPOSICAO,
                // não rouba o foco: o que for tocado fora da janela vai para o jogo
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        return p;
    }

    private void mostrarBolha() {
        int lado = Ui.dp(this, 50);
        bolha = new BolhaView(this);
        bolha.setAlpha(0.88f);
        bolha.setOnTouchListener(new Arrasto());
        posBolha = parametros(lado, lado);
        posBolha.x = 0;
        posBolha.y = tela().y / 3;
        try {
            janelas.addView(bolha, posBolha);
        } catch (RuntimeException e) { // permissão retirada no meio do caminho
            bolha = null;
            stopSelf();
        }
    }

    private Point tela() {
        Point p = new Point();
        janelas.getDefaultDisplay().getRealSize(p);
        return p;
    }

    private void encostar() {
        Point t = tela();
        boolean direita = posBolha.x + posBolha.width / 2 > t.x / 2;
        posBolha.x = direita ? t.x - posBolha.width : 0;
        posBolha.y = Math.max(0, Math.min(posBolha.y, t.y - posBolha.height));
        moverBolha();
    }

    private void moverBolha() {
        if (bolha != null && bolha.isAttachedToWindow()) janelas.updateViewLayout(bolha, posBolha);
    }

    private final class Arrasto implements View.OnTouchListener {
        private float toqueX, toqueY;
        private int inicioX, inicioY;
        private boolean arrastando;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    toqueX = e.getRawX();
                    toqueY = e.getRawY();
                    inicioX = posBolha.x;
                    inicioY = posBolha.y;
                    arrastando = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - toqueX;
                    float dy = e.getRawY() - toqueY;
                    int folga = ViewConfiguration.get(BolhaService.this).getScaledTouchSlop();
                    if (!arrastando && Math.hypot(dx, dy) < folga) return true;
                    arrastando = true;
                    posBolha.x = inicioX + Math.round(dx);
                    posBolha.y = inicioY + Math.round(dy);
                    moverBolha();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (arrastando) encostar();
                    else abrirPainel();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    encostar();
                    return true;
                default:
                    return false;
            }
        }
    }

    // ---------- painel ----------

    private void abrirPainel() {
        if (painel != null) return;
        Point t = tela();
        boolean deitado = t.x > t.y;
        int borda = Ui.dp(this, 8);
        int largura = deitado
                ? Math.min(Ui.dp(this, 350), t.x / 2)
                : Math.min(Ui.dp(this, 420), t.x - 2 * borda);
        int altura = deitado ? t.y - 2 * borda : Math.round(t.y * 0.68f);
        boolean direita = posBolha.x + posBolha.width / 2 > t.x / 2;

        WindowManager.LayoutParams p = parametros(largura, altura);
        p.x = direita ? t.x - largura - borda : borda;
        p.y = deitado ? borda : (t.y - altura) / 2;

        painel = new PainelView(this, Repositorio.carregar(this), prefs, new PainelView.AoFechar() {
            @Override
            public void fechar() {
                fecharPainel();
            }
        });
        try {
            janelas.addView(painel, p);
            bolha.setVisibility(View.GONE);
        } catch (RuntimeException e) {
            painel = null;
        }
    }

    private void fecharPainel() {
        remover(painel);
        painel = null;
        if (bolha != null) bolha.setVisibility(View.VISIBLE);
    }

    private void remover(View v) {
        if (v == null) return;
        try {
            janelas.removeView(v);
        } catch (IllegalArgumentException e) {
            // já tinha saído da tela
        }
    }

    // ---------- notificação ----------

    private Notification notificacao() {
        int fixo = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent abrir = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), fixo);
        PendingIntent parar = PendingIntent.getService(this, 1,
                new Intent(this, BolhaService.class).setAction(PARAR), fixo);
        return Compat.notificacao(this, "bolha", "Bolha ligada")
                .setSmallIcon(R.drawable.ic_aviso)
                .setContentTitle("Prancheta ligada")
                .setContentText("Toque na bolha para ver comps e augments.")
                .setContentIntent(abrir)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Desligar", parar).build())
                .build();
    }

    static void ligar(Context c) {
        Compat.iniciar(c, new Intent(c, BolhaService.class));
    }

    static void desligar(Context c) {
        ligada = false;
        c.stopService(new Intent(c, BolhaService.class));
    }
}
