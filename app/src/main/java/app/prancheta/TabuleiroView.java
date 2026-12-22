package app.prancheta;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Tabuleiro de 4 linhas por 7 colunas. A linha de cima é a frente, perto do inimigo. */
final class TabuleiroView extends View {

    private static final float RAIZ3 = 1.7320508f;

    private final List<Casa> casas = new ArrayList<Casa>();
    private final Paint pincel = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint borda = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint letras = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path forma = new Path();
    private final RectF caixa = new RectF();
    private float raio;

    private final class Casa implements Fotos.Pronta {
        final Dados.Unidade unidade;
        Bitmap foto;

        Casa(Dados.Unidade u) {
            unidade = u;
        }

        @Override
        public void chegou(Bitmap b) {
            foto = b;
            invalidate();
        }
    }

    TabuleiroView(Context c, Dados.Comp comp) {
        super(c);
        borda.setStyle(Paint.Style.STROKE);
        borda.setStrokeJoin(Paint.Join.ROUND);
        letras.setTypeface(Ui.TITULO);
        letras.setTextAlign(Paint.Align.CENTER);
        letras.setColor(Ui.GIZ);
        letras.setShadowLayer(Ui.dp(c, 2), 0, 0, 0xFF000000);
        StringBuilder fala = new StringBuilder("Posicionamento. ");
        for (Dados.Unidade u : comp.time) {
            if (!u.noTabuleiro()) continue;
            Casa casa = new Casa(u);
            casas.add(casa);
            Fotos.pedir(c, u.foto, casa);
            fala.append(u.nome).append(": linha ").append(u.linha + 1)
                    .append(", coluna ").append(u.coluna + 1).append(". ");
        }
        setContentDescription(fala);
    }

    @Override
    protected void onMeasure(int larguraSpec, int alturaSpec) {
        // largura = 7 casas e meia, porque as linhas pares e ímpares são desencontradas
        int largura = Math.min(MeasureSpec.getSize(larguraSpec), Ui.dp(getContext(), 420));
        raio = largura / (7.5f * RAIZ3);
        setMeasuredDimension(largura, Math.round(raio * 6.5f) + 1);
    }

    @Override
    protected void onDraw(Canvas tela) {
        borda.setStrokeWidth(Ui.dp(getContext(), 1));
        borda.setColor(Ui.LINHA);
        for (int l = 0; l < Dados.LINHAS; l++) {
            for (int c = 0; c < Dados.COLUNAS; c++) {
                montar(l, c);
                RetratoView.pintar(tela, null, forma, caixa, pincel);
                tela.drawPath(forma, borda);
            }
        }
        borda.setStrokeWidth(Ui.dp(getContext(), 2));
        for (Casa casa : casas) {
            montar(casa.unidade.linha, casa.unidade.coluna);
            RetratoView.pintar(tela, casa.foto, forma, caixa, pincel);
            borda.setColor(Ui.corCusto(casa.unidade.custo));
            tela.drawPath(forma, borda);
            escrever(tela, casa.unidade.nome);
        }
    }

    private void escrever(Canvas tela, String nome) {
        float maximo = caixa.width() * 0.92f;
        letras.setTextSize(raio * 0.42f);
        float largura = letras.measureText(nome);
        if (largura > maximo) letras.setTextSize(letras.getTextSize() * maximo / largura);
        tela.drawText(nome, caixa.centerX(), caixa.centerY() + raio * 0.52f, letras);
    }

    /** Prepara o contorno da casa em "forma" e os limites dela em "caixa". */
    private void montar(int linha, int coluna) {
        float largura = raio * RAIZ3;
        float x = largura * (coluna + 0.5f + (linha % 2 == 1 ? 0.5f : 0f));
        float y = raio * (1 + 1.5f * linha);
        float r = raio * 0.94f;
        caixa.set(x - r * RAIZ3 / 2, y - r, x + r * RAIZ3 / 2, y + r);
        forma.reset();
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(60 * i - 90);
            float px = x + (float) (r * Math.cos(a));
            float py = y + (float) (r * Math.sin(a));
            if (i == 0) forma.moveTo(px, py);
            else forma.lineTo(px, py);
        }
        forma.close();
    }
}
