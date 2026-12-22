package app.prancheta;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** Cores e peças de tela. O visual é de prancheta tática: lousa verde-escura e giz. */
final class Ui {

    static final int LOUSA = 0xFF13201B;
    static final int LOUSA_ALTA = 0xFF1D2E27;
    static final int LINHA = 0xFF30473C;
    static final int GIZ = 0xFFF3EEDF;
    static final int GIZ_FRACO = 0xFFAEBDB3;
    static final int AMARELO = 0xFFF5C84B;

    static final Typeface TITULO = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    static final Typeface FORTE = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static int corCusto(int custo) {
        switch (custo) {
            case 1: return 0xFF9FABA5;
            case 2: return 0xFF45C473;
            case 3: return 0xFF5A9CF0;
            case 4: return 0xFFCB6BE0;
            case 5: return 0xFFF2B233;
            case 7: return 0xFFFF7D5C;
            default: return LINHA;
        }
    }

    static int corRaridade(String r) {
        if ("prata".equals(r)) return 0xFFC3CED4;
        if ("ouro".equals(r)) return 0xFFE9B949;
        if ("prismatico".equals(r)) return 0xFFD2A8FF;
        return LINHA;
    }

    static String nomeRaridade(String r) {
        if ("prata".equals(r)) return "Prata";
        if ("ouro".equals(r)) return "Ouro";
        if ("prismatico".equals(r)) return "Prismático";
        return "Todos";
    }

    static int corNota(String nota) {
        switch (Dados.peso(nota)) {
            case 0: return 0xFFFF7A66;
            case 1: return 0xFFF5AE4F;
            case 2: return 0xFFF1DA7A;
            case 3: return 0xFF9CCB88;
            case 4: return 0xFF93A8C4;
            default: return GIZ_FRACO;
        }
    }

    static GradientDrawable caixa(Context c, int cor, float raioDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(c, raioDp));
        return g;
    }

    static GradientDrawable contorno(Context c, int cor, int borda, float raioDp) {
        GradientDrawable g = caixa(c, cor, raioDp);
        g.setStroke(dp(c, 1), borda);
        return g;
    }

    static TextView texto(Context c, String s, float sp, int cor) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(cor);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1.18f);
        return t;
    }

    static TextView botao(Context c, String s, int fundo, int cor) {
        TextView t = texto(c, s, 16, cor);
        t.setTypeface(FORTE);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 52));
        t.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
        t.setBackground(caixa(c, fundo, 10));
        return t;
    }

    static TextView quadradoNota(Context c, String nota, int ladoDp) {
        TextView t = texto(c, nota, 15, LOUSA);
        t.setTypeface(TITULO);
        t.setGravity(Gravity.CENTER);
        t.setBackground(caixa(c, corNota(nota), 6));
        t.setWidth(dp(c, ladoDp));
        t.setHeight(dp(c, ladoDp));
        return t;
    }

    static void umaLinha(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
    }

    static String juntar(Iterable<String> partes, String meio) {
        return TextUtils.join(meio, partes);
    }

    /** Coloca os filhos lado a lado e quebra a linha quando não cabe. */
    static final class Fluxo extends ViewGroup {
        private final int vao;

        Fluxo(Context c, int vaoDp) {
            super(c);
            vao = dp(c, vaoDp);
        }

        @Override
        protected void onMeasure(int larguraSpec, int alturaSpec) {
            int largura = MeasureSpec.getSize(larguraSpec);
            int altura = percorrer(largura, false);
            setMeasuredDimension(largura, altura);
        }

        @Override
        protected void onLayout(boolean mudou, int l, int t, int r, int b) {
            percorrer(r - l, true);
        }

        private int percorrer(int largura, boolean posicionar) {
            int x = 0;
            int y = 0;
            int linha = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (!posicionar) {
                    v.measure(MeasureSpec.makeMeasureSpec(largura, MeasureSpec.AT_MOST),
                            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                }
                int w = v.getMeasuredWidth();
                int h = v.getMeasuredHeight();
                if (x > 0 && x + w > largura) {
                    x = 0;
                    y += linha + vao;
                    linha = 0;
                }
                if (posicionar) v.layout(x, y, x + w, y + h);
                x += w + vao;
                linha = Math.max(linha, h);
            }
            return y + linha;
        }
    }
}
