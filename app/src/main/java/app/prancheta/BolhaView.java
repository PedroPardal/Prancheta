package app.prancheta;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** A bolha: três casas de tabuleiro, uma delas marcada. */
final class BolhaView extends View {

    private final Paint fundo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borda = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint traco = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cheio = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path casa = new Path();

    BolhaView(Context c) {
        super(c);
        fundo.setColor(Ui.LOUSA);
        borda.setColor(Ui.AMARELO);
        borda.setStyle(Paint.Style.STROKE);
        borda.setStrokeWidth(Ui.dp(c, 2));
        traco.setColor(Ui.GIZ);
        traco.setStyle(Paint.Style.STROKE);
        traco.setStrokeWidth(Ui.dp(c, 1.6f));
        traco.setStrokeJoin(Paint.Join.ROUND);
        cheio.setColor(Ui.AMARELO);
        setContentDescription("Abrir comps e augments");
    }

    @Override
    protected void onDraw(Canvas tela) {
        float meio = getWidth() / 2f;
        float raio = meio - borda.getStrokeWidth();
        tela.drawCircle(meio, meio, raio, fundo);
        tela.drawCircle(meio, meio, raio, borda);
        float r = raio * 0.30f;
        float passo = r * 2.05f;
        float cima = meio - r * 0.78f;
        hexagono(tela, meio - passo / 2, cima, r, traco);
        hexagono(tela, meio + passo / 2, cima, r, cheio);
        hexagono(tela, meio, cima + passo * 0.87f, r, traco);
    }

    private void hexagono(Canvas tela, float x, float y, float r, Paint tinta) {
        casa.reset();
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(60 * i - 90);
            float px = x + (float) (r * Math.cos(a));
            float py = y + (float) (r * Math.sin(a));
            if (i == 0) casa.moveTo(px, py);
            else casa.lineTo(px, py);
        }
        casa.close();
        tela.drawPath(casa, tinta);
    }
}
