package app.prancheta;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import java.util.List;

/** Uma comp em miniatura: o campeão principal grande e os outros seis ao lado, sem texto. */
final class MiniCompView extends View {

    private static final int OUTROS = 6; // duas fileiras de três

    private final int grande;
    private final int pequeno;
    private final int vao;
    private final int folga; // espaço de toque em cima e embaixo
    private final boolean fixada;
    private final int corNota;
    private final List<Dados.Unidade> time;
    private final Bitmap[] fotos;
    private final Paint pincel = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint borda = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF caixa = new RectF();
    private final Path forma = new Path();

    MiniCompView(Context c, Dados.Comp comp, boolean fixada) {
        super(c);
        this.fixada = fixada;
        grande = Ui.dp(c, 34);
        vao = Ui.dp(c, 2);
        pequeno = (grande - vao) / 2;
        folga = Ui.dp(c, 5);
        corNota = Ui.corNota(comp.nota);
        time = comp.time.subList(0, Math.min(comp.time.size(), OUTROS + 1));
        fotos = new Bitmap[time.size()];
        borda.setStyle(Paint.Style.STROKE);
        borda.setStrokeWidth(Ui.dp(c, 2));
        setContentDescription("Abrir a comp " + comp.nome + ", nota " + comp.nota);
        for (int i = 0; i < fotos.length; i++) {
            final int posicao = i;
            Fotos.pedir(c, time.get(i).foto, new Fotos.Pronta() {
                @Override
                public void chegou(Bitmap b) {
                    fotos[posicao] = b;
                    invalidate();
                }
            });
        }
    }

    @Override
    protected void onMeasure(int l, int a) {
        int colunas = (Math.max(0, time.size() - 1) + 1) / 2;
        setMeasuredDimension(grande + colunas * (pequeno + vao), grande + 2 * folga);
    }

    @Override
    protected void onDraw(Canvas tela) {
        for (int i = 0; i < fotos.length; i++) {
            if (i == 0) {
                float meia = borda.getStrokeWidth() / 2;
                caixa.set(meia, folga + meia, grande - meia, folga + grande - meia);
            } else {
                int coluna = (i - 1) / 2;
                int linha = (i - 1) % 2;
                float x = grande + vao + coluna * (pequeno + vao);
                float y = folga + linha * (pequeno + vao);
                caixa.set(x, y, x + pequeno, y + pequeno);
            }
            float raio = caixa.width() * 0.16f;
            forma.reset();
            forma.addRoundRect(caixa, raio, raio, Path.Direction.CW);
            RetratoView.pintar(tela, fotos[i], forma, caixa, pincel);
            if (i == 0) {
                borda.setColor(fixada ? Ui.AMARELO : corNota);
                tela.drawPath(forma, borda);
            }
        }
    }
}
