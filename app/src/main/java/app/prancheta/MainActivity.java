package app.prancheta;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Tela do app: liga a bolha e deixa consultar as comps fora do jogo. */
public final class MainActivity extends Activity {

    private LinearLayout raiz;
    private SharedPreferences prefs;
    private TextView avisoFotos;
    private int rodadaDeFotos;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        prefs = getSharedPreferences(BolhaService.PREFS, MODE_PRIVATE);
        raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(Ui.LOUSA);
        // no Android 15+ o app desenha atrás das barras do sistema: afasta o conteúdo delas
        raiz.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                        in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
                return in;
            }
        });
        setContentView(raiz);
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        if (Repositorio.temEndereco(this)) buscarDados(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        montar();
    }

    private void montar() {
        final Context c = this;
        final boolean podeSobrepor = Settings.canDrawOverlays(this);
        final Dados dados = Repositorio.carregar(this);
        raiz.removeAllViews();

        LinearLayout cima = new LinearLayout(c);
        cima.setOrientation(LinearLayout.VERTICAL);
        cima.setPadding(Ui.dp(c, 16), Ui.dp(c, 18), Ui.dp(c, 16), Ui.dp(c, 12));

        TextView titulo = Ui.texto(c, getString(R.string.app_name), 28, Ui.GIZ);
        titulo.setTypeface(Ui.TITULO);
        cima.addView(titulo);

        TextView situacao = Ui.texto(c, situacao(dados), 13, Ui.GIZ_FRACO);
        situacao.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 14));
        cima.addView(situacao);

        avisoFotos = Ui.texto(c, "", 13, Ui.AMARELO);
        avisoFotos.setPadding(0, 0, 0, Ui.dp(c, 14));
        avisoFotos.setVisibility(View.GONE);
        cima.addView(avisoFotos);

        TextView principal;
        if (!podeSobrepor) {
            cima.addView(Ui.texto(c, "Para a bolha aparecer por cima do jogo, o Android pede uma "
                    + "permissão. Na próxima tela, ache Prancheta e ative.", 14, Ui.GIZ));
            principal = Ui.botao(c, "Dar permissão", Ui.AMARELO, Ui.LOUSA);
        } else if (BolhaService.ligada) {
            principal = Ui.botao(c, "Desligar a bolha", Ui.LOUSA_ALTA, Ui.GIZ);
        } else {
            principal = Ui.botao(c, "Ligar a bolha", Ui.AMARELO, Ui.LOUSA);
        }
        principal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!podeSobrepor) {
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                    return;
                }
                if (BolhaService.ligada) {
                    BolhaService.desligar(c);
                } else {
                    BolhaService.ligar(c);
                    Toast.makeText(c, "Bolha ligada. Pode abrir o TFT.", Toast.LENGTH_SHORT).show();
                }
                // o serviço leva um instante para subir
                raiz.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing()) montar();
                    }
                }, 400);
            }
        });
        LinearLayout.LayoutParams pb = largo();
        pb.topMargin = Ui.dp(c, podeSobrepor ? 0 : 12);
        cima.addView(principal, pb);

        if (Repositorio.temEndereco(this)) {
            TextView atualizar = Ui.botao(c, "Atualizar dados", Ui.LOUSA, Ui.AMARELO);
            atualizar.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    buscarDados(true);
                }
            });
            cima.addView(atualizar, largo());
        }
        raiz.addView(cima);

        View risco = new View(c);
        risco.setBackgroundColor(Ui.LINHA);
        raiz.addView(risco, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(c, 1)));

        PainelView painel = new PainelView(c, dados, prefs, null);
        raiz.addView(painel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView legal = Ui.texto(c, getString(R.string.aviso_riot), 10, Ui.GIZ_FRACO);
        legal.setPadding(Ui.dp(c, 16), Ui.dp(c, 8), Ui.dp(c, 16), Ui.dp(c, 8));
        raiz.addView(legal);
        baixarFotos(dados);
    }

    /** Baixa tudo antes da partida e avisa se alguma foto ficou faltando. */
    private void baixarFotos(final Dados dados) {
        final int rodada = ++rodadaDeFotos;
        final long inicio = SystemClock.uptimeMillis();
        final TextView aviso = avisoFotos;
        aviso.setOnClickListener(null);
        Fotos.baixarTodas(this, dados.fotos(), new Fotos.Progresso() {
            @Override
            public void andou(int prontas, int faltaram, int total) {
                if (rodada != rodadaDeFotos || isDestroyed()) return;
                if (prontas == total) {
                    aviso.setVisibility(View.GONE);
                    return;
                }
                boolean baixando = prontas + faltaram < total;
                // já guardadas no celular, elas abrem num instante: não pisca o aviso à toa
                if (baixando && SystemClock.uptimeMillis() - inicio < 600) return;
                aviso.setVisibility(View.VISIBLE);
                if (baixando) {
                    aviso.setText("Baixando fotos: " + prontas + " de " + total);
                    return;
                }
                aviso.setText("Faltaram " + faltaram + " fotos. Confira a internet e toque aqui.");
                aviso.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        montar();
                    }
                });
            }
        });
    }

    private static String situacao(Dados d) {
        if (d.comps.isEmpty()) return "Sem dados carregados.";
        String data = d.atualizado;
        if (data.length() >= 10) {
            data = data.substring(8, 10) + "/" + data.substring(5, 7) + "/" + data.substring(0, 4);
        }
        String s = "Set " + d.set + (d.patch.isEmpty() ? "" : ", patch " + d.patch)
                + ". Dados de " + data
                + (d.partidas > 0 ? ", de " + d.partidas + " partidas ranqueadas." : ".");
        return d.deTeste() ? s + "\nVersão de teste: não use estes dados para publicar." : s;
    }

    private void buscarDados(final boolean avisar) {
        Repositorio.atualizar(this, new Repositorio.Aviso() {
            @Override
            public void terminou(boolean atualizou) {
                if (isFinishing() || isDestroyed()) return;
                if (avisar) {
                    Toast.makeText(MainActivity.this, atualizou
                            ? "Dados atualizados."
                            : "Não deu para baixar. Confira a internet e tente de novo.",
                            Toast.LENGTH_SHORT).show();
                }
                if (atualizou) montar();
            }
        });
    }

    private static LinearLayout.LayoutParams largo() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}
