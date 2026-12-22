package app.prancheta;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Foto quadrada de um campeão ou item, com borda na cor do custo e estrelas. */
final class RetratoView extends View implements Fotos.Pronta {

    private final int lado;
    private final int faixa; // espaço das estrelas, em cima
    private final int estrelas;
    private final String iniciais;
    private final Paint pincel = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint borda = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint letras = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF caixa = new RectF();
    private final Path forma = new Path();
    private Bitmap foto;

    static RetratoView de(Context c, Dados.Unidade u, int ladoDp) {
        return new RetratoView(c, u.nome, u.foto, Ui.corCusto(u.custo), u.estrelas, ladoDp);
    }

    static RetratoView de(Context c, Dados.Item i, int ladoDp) {
        return new RetratoView(c, i.nome, i.foto, Ui.LINHA, 0, ladoDp);
    }

    static RetratoView de(Context c, Dados.Augment a, int ladoDp) {
        return new RetratoView(c, a.nome, a.foto, Ui.corRaridade(a.raridade), 0, ladoDp);
    }

    private RetratoView(Context c, String nome, String url, int cor, int estrelas, int ladoDp) {
        super(c);
        this.lado = Ui.dp(c, ladoDp);
        this.estrelas = estrelas;
        this.faixa = estrelas > 0 ? Ui.dp(c, 8) : 0;
        this.iniciais = iniciais(nome);
        borda.setStyle(Paint.Style.STROKE);
        borda.setStrokeWidth(Ui.dp(c, 2));
        borda.setColor(cor);
        letras.setColor(Ui.GIZ);
        letras.setTypeface(Ui.TITULO);
        letras.setTextAlign(Paint.Align.CENTER);
        setContentDescription(nome);
        Fotos.pedir(c, url, this);
    }

    @Override
    public void chegou(Bitmap b) {
        foto = b;
        invalidate();
    }

    @Override
    protected void onMeasure(int l, int a) {
        setMeasuredDimension(lado, lado + faixa);
    }

    @Override
    protected void onDraw(Canvas tela) {
        float meia = borda.getStrokeWidth() / 2;
        caixa.set(meia, faixa + meia, lado - meia, faixa + lado - meia);
        float raio = lado * 0.14f;
        forma.reset();
        forma.addRoundRect(caixa, raio, raio, Path.Direction.CW);
        pintar(tela, null, forma, caixa, pincel); // fundo: os ícones de augment são transparentes
        if (foto != null) pintar(tela, foto, forma, caixa, pincel);
        if (foto == null) {
            letras.setTextSize(lado * 0.38f);
            tela.drawText(iniciais, lado / 2f, faixa + lado / 2f + letras.getTextSize() * 0.35f, letras);
        }
        tela.drawPath(forma, borda);
        if (estrelas > 0) {
            pincel.setShader(null);
            pincel.setColor(Ui.AMARELO);
            pincel.setTextAlign(Paint.Align.CENTER);
            pincel.setTextSize(faixa * 1.15f);
            tela.drawText("★★★".substring(0, Math.min(3, estrelas)), lado / 2f, faixa * 0.95f, pincel);
        }
    }

    /** Preenche a forma com a foto; sem foto, com a cor da lousa. */
    static void pintar(Canvas tela, Bitmap foto, Path forma, RectF caixa, Paint pincel) {
        if (foto == null) {
            pincel.setShader(null);
            pincel.setColor(Ui.LOUSA_ALTA);
        } else {
            BitmapShader s = new BitmapShader(foto, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float escala = Math.max(caixa.width() / foto.getWidth(), caixa.height() / foto.getHeight());
            Matrix m = new Matrix();
            m.setScale(escala, escala);
            m.postTranslate(caixa.centerX() - foto.getWidth() * escala / 2,
                    caixa.centerY() - foto.getHeight() * escala / 2);
            s.setLocalMatrix(m);
            pincel.setColor(0xFFFFFFFF);
            pincel.setShader(s);
        }
        tela.drawPath(forma, pincel);
        pincel.setShader(null);
    }

    static String iniciais(String nome) {
        return nome.length() <= 2 ? nome : nome.substring(0, 2);
    }
}
