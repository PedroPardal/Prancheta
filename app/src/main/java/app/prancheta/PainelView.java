package app.prancheta;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * Painel de consulta, igual dentro do app e por cima do jogo.
 * Só mostra dados fixos: quem escolhe a comp é o jogador. Nada aqui lê a partida.
 */
final class PainelView extends LinearLayout {

    static final String FIXADA = "comp_fixada";
    private static final String ORDEM = "ordem";

    private static final int TABULEIRO = 0;
    private static final int AUGMENTS = 1;
    private static final int ITENS = 2;

    private static final String[] RARIDADES = {"", "prata", "ouro", "prismatico"};
    private static final String[] ORDENS = {Dados.POR_TOP1, Dados.POR_TOP4, Dados.POR_MEDIA};
    private static final Locale BR = new Locale("pt", "BR");

    interface AoFechar {
        void fechar();
    }

    private interface Escolher {
        void escolheu(int posicao);
    }

    private final Dados dados;
    private final SharedPreferences prefs;
    private final AoFechar aoFechar; // null quando o painel está dentro do app
    private final LinearLayout topo;
    private final LinearLayout filtros;
    private final LinearLayout corpo;
    private final ScrollView rolagem;

    private String fixada;
    private String ordem;
    private String aberta;
    private boolean listaDeAugments;
    private int parte = TABULEIRO;
    private String raridade = "";

    PainelView(Context c, Dados dados, SharedPreferences prefs, AoFechar aoFechar) {
        super(c);
        this.dados = dados;
        this.prefs = prefs;
        this.aoFechar = aoFechar;
        this.fixada = prefs.getString(FIXADA, null);
        this.ordem = prefs.getString(ORDEM, Dados.POR_TOP1);
        if (aoFechar != null && fixada != null && dados.comp(fixada) != null) aberta = fixada;

        setOrientation(VERTICAL);
        setBackground(aoFechar != null
                ? Ui.contorno(c, Ui.LOUSA, Ui.LINHA, 14)
                : Ui.caixa(c, Ui.LOUSA, 0));

        topo = new LinearLayout(c);
        topo.setGravity(Gravity.CENTER_VERTICAL);
        addView(topo, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 48)));

        filtros = new LinearLayout(c);
        filtros.setOrientation(VERTICAL);
        filtros.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), 0);
        addView(filtros, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        rolagem = new ScrollView(c);
        corpo = new LinearLayout(c);
        corpo.setOrientation(VERTICAL);
        corpo.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), Ui.dp(c, 16));
        rolagem.addView(corpo);
        addView(rolagem, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        desenhar();
    }

    private void desenhar() {
        topo.removeAllViews();
        filtros.removeAllViews();
        corpo.removeAllViews();
        Dados.Comp comp = aberta == null ? null : dados.comp(aberta);
        if (comp != null) {
            topoDaComp(comp);
            if (parte == AUGMENTS) augmentsDaComp(comp);
            else if (parte == ITENS) itensDaComp(comp);
            else tabuleiroDaComp(comp);
        } else {
            topoGeral();
            if (listaDeAugments) corpoAugments();
            else corpoComps();
        }
        rolagem.scrollTo(0, 0);
    }

    // ---------- topo ----------

    private void topoGeral() {
        topo.setPadding(Ui.dp(getContext(), 4), 0, 0, 0);
        topo.addView(aba("Comps", false));
        topo.addView(aba("Augments", true));
        topo.addView(new View(getContext()), new LayoutParams(0, 1, 1f));
        if (aoFechar != null) topo.addView(botaoFechar());
        if (listaDeAugments) {
            filtrosDeRaridade();
        } else {
            faixa(new String[]{"Top 1", "Top 4", "Média"}, posicao(ORDENS, ordem), null, new Escolher() {
                @Override
                public void escolheu(int i) {
                    ordem = ORDENS[i];
                    prefs.edit().putString(ORDEM, ordem).apply();
                    desenhar();
                }
            });
        }
    }

    private TextView aba(String nome, final boolean augments) {
        boolean ativa = augments == listaDeAugments;
        TextView t = Ui.texto(getContext(), nome, 17, ativa ? Ui.AMARELO : Ui.GIZ_FRACO);
        t.setTypeface(Ui.TITULO);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(getContext(), 10), 0, Ui.dp(getContext(), 10), 0);
        t.setLayoutParams(new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        t.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listaDeAugments = augments;
                raridade = "";
                desenhar();
            }
        });
        return t;
    }

    private void topoDaComp(final Dados.Comp comp) {
        Context c = getContext();
        topo.setPadding(0, 0, 0, 0);
        TextView voltar = simbolo("‹", "Voltar para a lista");
        voltar.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                aberta = null;
                raridade = "";
                desenhar();
            }
        });
        topo.addView(voltar);

        TextView nome = Ui.texto(c, comp.nome, 18, Ui.GIZ);
        nome.setTypeface(Ui.TITULO);
        Ui.umaLinha(nome);
        topo.addView(nome, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        final boolean estaFixada = comp.id.equals(fixada);
        final TextView fixar = Ui.texto(c, estaFixada ? "Fixada" : "Fixar", 13,
                estaFixada ? Ui.LOUSA : Ui.AMARELO);
        fixar.setTypeface(Ui.FORTE);
        fixar.setGravity(Gravity.CENTER);
        fixar.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), 0);
        fixar.setBackground(estaFixada
                ? Ui.caixa(c, Ui.AMARELO, 8)
                : Ui.contorno(c, Ui.LOUSA, Ui.AMARELO, 8));
        LayoutParams p = new LayoutParams(LayoutParams.WRAP_CONTENT, Ui.dp(c, 34));
        p.setMargins(Ui.dp(c, 8), 0, Ui.dp(c, aoFechar != null ? 0 : 12), 0);
        fixar.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                fixada = estaFixada ? null : comp.id;
                prefs.edit().putString(FIXADA, fixada).apply();
                desenhar();
            }
        });
        topo.addView(fixar, p);
        if (aoFechar != null) topo.addView(botaoFechar());

        faixa(new String[]{"Tabuleiro", "Augments", "Itens"}, parte, null, new Escolher() {
            @Override
            public void escolheu(int i) {
                parte = i;
                desenhar();
            }
        });
        if (parte == AUGMENTS) filtrosDeRaridade();
    }

    private TextView botaoFechar() {
        TextView x = simbolo("×", "Fechar o painel");
        x.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                aoFechar.fechar();
            }
        });
        return x;
    }

    private TextView simbolo(String s, String descricao) {
        TextView t = Ui.texto(getContext(), s, 26, Ui.GIZ);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(descricao);
        t.setLayoutParams(new LayoutParams(Ui.dp(getContext(), 48), LayoutParams.MATCH_PARENT));
        return t;
    }

    /** No jogo os três augments oferecidos têm a mesma raridade, então filtrar por ela é o atalho. */
    private void filtrosDeRaridade() {
        String[] nomes = new String[RARIDADES.length];
        int[] cores = new int[RARIDADES.length];
        for (int i = 0; i < nomes.length; i++) {
            nomes[i] = Ui.nomeRaridade(RARIDADES[i]);
            cores[i] = i == 0 ? Ui.GIZ : Ui.corRaridade(RARIDADES[i]);
        }
        faixa(nomes, posicao(RARIDADES, raridade), cores, new Escolher() {
            @Override
            public void escolheu(int i) {
                raridade = RARIDADES[i];
                desenhar();
            }
        });
    }

    /** Uma fileira de opções em que só uma fica marcada. */
    private void faixa(String[] nomes, int marcada, int[] cores, final Escolher acao) {
        Context c = getContext();
        LinearLayout fila = new LinearLayout(c);
        for (int i = 0; i < nomes.length; i++) {
            final int posicao = i;
            boolean ativo = i == marcada;
            int cor = cores == null ? Ui.GIZ : cores[i];
            TextView t = Ui.texto(c, nomes[i], 13, ativo ? Ui.LOUSA : cor);
            t.setTypeface(Ui.FORTE);
            t.setGravity(Gravity.CENTER);
            t.setSelected(ativo);
            Ui.umaLinha(t);
            t.setBackground(Ui.caixa(c, ativo ? cor : Ui.LOUSA_ALTA, 8));
            t.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    acao.escolheu(posicao);
                }
            });
            LayoutParams p = new LayoutParams(0, Ui.dp(c, 36), nomes[i].length() > 9 ? 1.35f : 1f);
            if (i > 0) p.leftMargin = Ui.dp(c, 6);
            fila.addView(t, p);
        }
        filtros.addView(fila, comMargem(8));
    }

    private static int posicao(String[] lista, String valor) {
        for (int i = 0; i < lista.length; i++) {
            if (lista[i].equals(valor)) return i;
        }
        return 0;
    }

    // ---------- lista de comps ----------

    private void corpoComps() {
        if (dados.comps.isEmpty()) {
            corpo.addView(aviso("Nenhuma comp carregada. Abra o app e toque em Atualizar dados."));
            return;
        }
        for (Dados.Comp comp : dados.ordenadas(ordem)) corpo.addView(linhaComp(comp));
    }

    private View linhaComp(final Dados.Comp comp) {
        Context c = getContext();
        LinearLayout cartao = new LinearLayout(c);
        cartao.setOrientation(VERTICAL);
        cartao.setPadding(Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10));
        cartao.setBackground(comp.id.equals(fixada)
                ? Ui.contorno(c, Ui.LOUSA_ALTA, Ui.AMARELO, 10)
                : Ui.caixa(c, Ui.LOUSA_ALTA, 10));

        LinearLayout cima = new LinearLayout(c);
        cima.setGravity(Gravity.CENTER_VERTICAL);
        cima.addView(Ui.quadradoNota(c, comp.nota, 32));
        LinearLayout textos = new LinearLayout(c);
        textos.setOrientation(VERTICAL);
        TextView nome = Ui.texto(c, comp.nome, 16, Ui.GIZ);
        nome.setTypeface(Ui.TITULO);
        Ui.umaLinha(nome);
        textos.addView(nome);
        TextView estilo = Ui.texto(c, comp.partidas > 0
                ? comp.estilo + ", visto em " + comp.partidas + " times"
                : comp.estilo, 12, Ui.GIZ_FRACO);
        estilo.setPadding(0, Ui.dp(c, 2), 0, 0);
        Ui.umaLinha(estilo);
        textos.addView(estilo);
        LayoutParams pt = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        pt.leftMargin = Ui.dp(c, 10);
        cima.addView(textos, pt);
        cartao.addView(cima);

        cartao.addView(numeros(comp), comMargem(8));
        cartao.addView(retratos(comp.time, 30));

        cartao.setLayoutParams(comMargem(8));
        cartao.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                aberta = comp.id;
                raridade = "";
                desenhar();
            }
        });
        return cartao;
    }

    /** Top 1, Top 4 e colocação média, com o critério da ordenação em destaque. */
    private View numeros(Dados.Comp comp) {
        LinearLayout fila = new LinearLayout(getContext());
        fila.setPadding(0, Ui.dp(getContext(), 8), 0, 0);
        fila.addView(numero("Top 1", porcento(comp.top1), Dados.POR_TOP1), umTerco());
        fila.addView(numero("Top 4", porcento(comp.top4), Dados.POR_TOP4), umTerco());
        fila.addView(numero("Média", Double.isNaN(comp.media) ? "sem dado"
                : String.format(BR, "%.2f", comp.media), Dados.POR_MEDIA), umTerco());
        return fila;
    }

    private View numero(String nome, String valor, String criterio) {
        Context c = getContext();
        LinearLayout par = new LinearLayout(c);
        par.setGravity(Gravity.BOTTOM);
        TextView n = Ui.texto(c, nome, 12, Ui.GIZ_FRACO);
        n.setPadding(0, 0, Ui.dp(c, 5), Ui.dp(c, 1));
        par.addView(n);
        TextView v = Ui.texto(c, valor, 15, criterio.equals(ordem) ? Ui.AMARELO : Ui.GIZ);
        v.setTypeface(Ui.TITULO);
        par.addView(v);
        return par;
    }

    private static String porcento(double v) {
        return Double.isNaN(v) ? "sem dado" : String.format(BR, "%.1f%%", v);
    }

    private LayoutParams umTerco() {
        return new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
    }

    private View retratos(List<Dados.Unidade> time, int ladoDp) {
        Ui.Fluxo fluxo = new Ui.Fluxo(getContext(), 4);
        for (Dados.Unidade u : time) fluxo.addView(RetratoView.de(getContext(), u, ladoDp));
        return fluxo;
    }

    // ---------- comp aberta ----------

    private void tabuleiroDaComp(Dados.Comp comp) {
        Context c = getContext();
        if (comp.temTabuleiro()) {
            LayoutParams p = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            p.gravity = Gravity.CENTER_HORIZONTAL;
            p.bottomMargin = Ui.dp(c, 6);
            corpo.addView(new TabuleiroView(c, comp), p);
            corpo.addView(Ui.texto(c, legenda(comp.origemPosicao), 12, Ui.GIZ_FRACO), comMargem(6));
        } else {
            corpo.addView(aviso("Ainda não há posicionamento para esta comp."));
            corpo.addView(retratos(comp.time, 40), comMargem(8));
        }
        corpo.addView(numeros(comp), comMargem(4));
        corpo.addView(secao("Como jogar"));
        corpo.addView(Ui.texto(c, comp.estilo + ".", 14, Ui.GIZ), comMargem(6));
        for (String dica : comp.dicas) corpo.addView(Ui.texto(c, dica, 14, Ui.GIZ), comMargem(6));
    }

    private static String legenda(String origem) {
        String frente = " A fileira de cima fica perto do inimigo.";
        if ("mais_usada".equals(origem)) return "Posicionamento mais usado." + frente;
        if ("curada".equals(origem)) return "Posicionamento escolhido por nós." + frente;
        return "Posicionamento sugerido pela função de cada campeão." + frente;
    }

    private void augmentsDaComp(Dados.Comp comp) {
        int mostrados = 0;
        for (Dados.Escolha e : comp.augments) {
            if (!raridade.isEmpty() && !raridade.equals(e.augment.raridade)) continue;
            corpo.addView(linhaAugment(e.augment, e.prioridade, null));
            mostrados++;
        }
        if (mostrados == 0) {
            corpo.addView(aviso(raridade.isEmpty()
                    ? "Nenhum augment indicado para esta comp."
                    : "Nenhum augment " + Ui.nomeRaridade(raridade).toLowerCase(BR)
                            + " indicado para esta comp."));
        }
    }

    private void itensDaComp(Dados.Comp comp) {
        Context c = getContext();
        for (Dados.Itens grupo : comp.itens) {
            LinearLayout linha = new LinearLayout(c);
            linha.setBackground(Ui.caixa(c, Ui.LOUSA_ALTA, 10));
            linha.setPadding(Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 4));
            Dados.Unidade dono = comp.unidade(grupo.quem);
            if (dono != null) linha.addView(RetratoView.de(c, dono, 52));

            LinearLayout lado = new LinearLayout(c);
            lado.setOrientation(VERTICAL);
            TextView quem = Ui.texto(c, grupo.quem, 16, Ui.GIZ);
            quem.setTypeface(Ui.TITULO);
            lado.addView(quem, comMargem(6));
            for (Dados.Item i : grupo.lista) lado.addView(linhaItem(i), comMargem(6));
            LayoutParams p = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            p.leftMargin = Ui.dp(c, 12);
            linha.addView(lado, p);
            corpo.addView(linha, comMargem(8));
        }
        if (!comp.componentes.isEmpty()) {
            corpo.addView(secao("Prioridade no carrossel"));
            for (Dados.Item i : comp.componentes) corpo.addView(linhaItem(i), comMargem(6));
        }
        if (comp.itens.isEmpty() && comp.componentes.isEmpty()) {
            corpo.addView(aviso("Ainda não há itens para esta comp."));
        }
    }

    private View linhaItem(Dados.Item i) {
        Context c = getContext();
        LinearLayout linha = new LinearLayout(c);
        linha.setGravity(Gravity.CENTER_VERTICAL);
        linha.addView(RetratoView.de(c, i, 26));
        TextView nome = Ui.texto(c, i.nome, 14, Ui.GIZ);
        LayoutParams p = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        p.leftMargin = Ui.dp(c, 8);
        linha.addView(nome, p);
        return linha;
    }

    // ---------- lista de augments ----------

    private void corpoAugments() {
        String notaAtual = null;
        for (String nota : new String[]{"S", "A", "B", "C", "D", ""}) {
            for (Dados.Augment a : dados.augments.values()) {
                if (!nota.equals(a.nota)) continue;
                if (!raridade.isEmpty() && !raridade.equals(a.raridade)) continue;
                if (!nota.equals(notaAtual)) {
                    notaAtual = nota;
                    if (!nota.isEmpty()) {
                        LayoutParams p = new LayoutParams(Ui.dp(getContext(), 32), Ui.dp(getContext(), 32));
                        p.setMargins(0, Ui.dp(getContext(), 8), 0, Ui.dp(getContext(), 8));
                        corpo.addView(Ui.quadradoNota(getContext(), nota, 32), p);
                    }
                }
                corpo.addView(linhaAugment(a, false, dados.compsDoAugment(a.id)));
            }
        }
    }

    private View linhaAugment(Dados.Augment a, boolean prioridade, List<String> comps) {
        Context c = getContext();
        LinearLayout linha = new LinearLayout(c);
        linha.setBackground(Ui.caixa(c, Ui.LOUSA_ALTA, 8));
        linha.setPadding(Ui.dp(c, 10), Ui.dp(c, 9), Ui.dp(c, 10), Ui.dp(c, 9));
        linha.setGravity(Gravity.CENTER_VERTICAL);

        View cor = new View(c);
        cor.setBackground(Ui.caixa(c, Ui.corRaridade(a.raridade), 5));
        linha.addView(cor, new LayoutParams(Ui.dp(c, 10), Ui.dp(c, 10)));

        LinearLayout textos = new LinearLayout(c);
        textos.setOrientation(VERTICAL);
        TextView nome = Ui.texto(c, a.nome, 15, Ui.GIZ);
        nome.setTypeface(Ui.FORTE);
        textos.addView(nome);
        if (!a.efeito.isEmpty()) {
            TextView ef = Ui.texto(c, a.efeito, 12, Ui.GIZ_FRACO);
            ef.setPadding(0, Ui.dp(c, 2), 0, 0);
            textos.addView(ef);
        }
        if (comps != null && !comps.isEmpty()) {
            TextView bom = Ui.texto(c, "Bom para " + Ui.juntar(comps, ", "), 12, Ui.AMARELO);
            bom.setPadding(0, Ui.dp(c, 3), 0, 0);
            textos.addView(bom);
        }
        LayoutParams p = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        p.leftMargin = Ui.dp(c, 10);
        linha.addView(textos, p);

        if (prioridade) {
            TextView selo = Ui.texto(c, "Prioridade", 11, Ui.LOUSA);
            selo.setTypeface(Ui.FORTE);
            selo.setPadding(Ui.dp(c, 7), Ui.dp(c, 4), Ui.dp(c, 7), Ui.dp(c, 4));
            selo.setBackground(Ui.caixa(c, Ui.AMARELO, 6));
            LayoutParams ps = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            ps.leftMargin = Ui.dp(c, 8);
            linha.addView(selo, ps);
        }
        linha.setLayoutParams(comMargem(6));
        return linha;
    }

    private View secao(String nome) {
        TextView t = Ui.texto(getContext(), nome, 17, Ui.GIZ);
        t.setTypeface(Ui.TITULO);
        LayoutParams p = comMargem(8);
        p.topMargin = Ui.dp(getContext(), 14);
        t.setLayoutParams(p);
        return t;
    }

    private View aviso(String s) {
        TextView t = Ui.texto(getContext(), s, 14, Ui.GIZ_FRACO);
        t.setLayoutParams(comMargem(8));
        return t;
    }

    private LayoutParams comMargem(int embaixoDp) {
        LayoutParams p = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        p.bottomMargin = Ui.dp(getContext(), embaixoDp);
        return p;
    }
}
