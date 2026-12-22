package app.prancheta;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Modelo e leitura do meta.json. Não usa nada de Android, então dá para testar no PC. */
final class Dados {

    static final int LINHAS = 4;
    static final int COLUNAS = 7;

    static final String POR_TOP1 = "top1";
    static final String POR_TOP4 = "top4";
    static final String POR_MEDIA = "media";

    /** As fotos só podem vir do servidor oficial da Riot, mesmo que o meta.json diga outra coisa. */
    private static final String SERVIDOR_FOTOS = "https://ddragon.leagueoflegends.com/";

    static final class Augment {
        String id;
        String nome;
        String raridade; // prata, ouro ou prismatico
        String efeito;
        String nota;     // S, A, B, C ou vazio quando não há base para dar nota
        String foto;
        boolean geral;   // serve em qualquer comp

        /** Primeira letra, sem acento, para achar rápido na lista. */
        char letra() {
            String s = Normalizer.normalize(nome, Normalizer.Form.NFD).toUpperCase(Locale.ROOT);
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c >= 'A' && c <= 'Z') return c;
                if (c >= '0' && c <= '9') return '#';
            }
            return '#';
        }
    }

    static final class Unidade {
        String nome;
        int custo;       // 0 quando não se sabe
        int estrelas;    // 0 quando não importa
        String foto;     // endereço completo, ou null
        int linha = -1;  // 0 = frente, perto do inimigo
        int coluna = -1;

        boolean noTabuleiro() {
            return linha >= 0 && linha < LINHAS && coluna >= 0 && coluna < COLUNAS;
        }
    }

    static final class Item {
        String nome;
        String foto;
    }

    static final class Itens {
        String quem;
        List<Item> lista = new ArrayList<Item>();
    }

    static final class Escolha {
        Augment augment;
        boolean prioridade;
    }

    static final class Comp {
        String id;
        String nome;
        String nota;
        String estilo;
        double top1 = Double.NaN;  // em %
        double top4 = Double.NaN;  // em %
        double media = Double.NaN; // colocação média
        int partidas;              // em quantos times os números se baseiam
        String origemPosicao = "";
        List<Unidade> time = new ArrayList<Unidade>();
        List<Itens> itens = new ArrayList<Itens>();
        List<Item> componentes = new ArrayList<Item>();
        List<String> dicas = new ArrayList<String>();
        List<Escolha> augments = new ArrayList<Escolha>();

        boolean temTabuleiro() {
            for (Unidade u : time) {
                if (u.noTabuleiro()) return true;
            }
            return false;
        }

        Unidade unidade(String nome) {
            for (Unidade u : time) {
                if (u.nome.equals(nome)) return u;
            }
            return null;
        }
    }

    int set;
    String patch = "";
    String atualizado = "";
    String origem = "";
    int partidas;
    private String imagens = "";
    final List<Comp> comps = new ArrayList<Comp>();
    final Map<String, Augment> augments = new LinkedHashMap<String, Augment>();

    boolean deTeste() {
        return "teste".equals(origem);
    }

    Comp comp(String id) {
        for (Comp c : comps) {
            if (c.id.equals(id)) return c;
        }
        return null;
    }

    /** Comps da melhor para a pior no critério. Quem não tem o número vai para o fim. */
    List<Comp> ordenadas(final String criterio) {
        List<Comp> lista = new ArrayList<Comp>(comps);
        Collections.sort(lista, new Comparator<Comp>() {
            @Override
            public int compare(Comp a, Comp b) {
                int r = Double.compare(chave(a), chave(b));
                return r != 0 ? r : Double.compare(ordem(a.media), ordem(b.media));
            }

            private double chave(Comp c) {
                if (POR_TOP1.equals(criterio)) return ordem(-c.top1);
                if (POR_TOP4.equals(criterio)) return ordem(-c.top4);
                return ordem(c.media);
            }

            private double ordem(double v) {
                return Double.isNaN(v) ? Double.MAX_VALUE : v;
            }
        });
        return lista;
    }

    /** Todas as fotos usadas, sem repetir. Os ícones dos augments vão no fim da fila. */
    List<String> fotos() {
        Set<String> todas = new LinkedHashSet<String>();
        for (Comp c : comps) {
            for (Unidade u : c.time) todas.add(u.foto);
        }
        for (Comp c : comps) {
            for (Itens g : c.itens) {
                for (Item i : g.lista) todas.add(i.foto);
            }
            for (Item i : c.componentes) todas.add(i.foto);
        }
        for (Augment a : augments.values()) todas.add(a.foto);
        todas.remove(null);
        return new ArrayList<String>(todas);
    }

    /** Comps que recomendam este augment: primeiro onde ele é prioridade, depois as mais fortes. */
    List<Comp> compsDoAugment(String augmentId) {
        List<Comp> prioridade = new ArrayList<Comp>();
        List<Comp> outras = new ArrayList<Comp>();
        for (Comp c : ordenadas(POR_MEDIA)) {
            for (Escolha e : c.augments) {
                if (!e.augment.id.equals(augmentId)) continue;
                (e.prioridade ? prioridade : outras).add(c);
                break;
            }
        }
        prioridade.addAll(outras);
        return prioridade;
    }

    /** Augments de uma raridade e de uma letra, da melhor nota para a pior. Vazio ou 0 = todos. */
    List<Augment> filtrar(String raridade, char letra) {
        List<Augment> lista = new ArrayList<Augment>();
        for (Augment a : augments.values()) {
            if (!raridade.isEmpty() && !raridade.equals(a.raridade)) continue;
            if (letra != 0 && letra != a.letra()) continue;
            lista.add(a);
        }
        Collections.sort(lista, new Comparator<Augment>() {
            @Override
            public int compare(Augment a, Augment b) {
                return ordem(a) - ordem(b); // empate mantém a ordem alfabética do arquivo
            }
        });
        return lista;
    }

    /** Os gerais ficam no meio: não são piores, só não dá para compará-los com os outros. */
    private static int ordem(Augment a) {
        return a.nota.isEmpty() && a.geral ? 5 : 2 * peso(a.nota);
    }

    static int peso(String nota) {
        int i = nota == null || nota.isEmpty() ? -1 : "SABCD".indexOf(nota.charAt(0));
        return i < 0 ? 9 : i;
    }

    static Dados ler(String texto) throws JSONException {
        JSONObject raiz = new JSONObject(texto);
        Dados d = new Dados();
        d.set = raiz.optInt("set");
        d.patch = raiz.optString("patch", "");
        d.atualizado = raiz.optString("atualizado", "");
        d.origem = raiz.optString("origem", "");
        d.partidas = raiz.optInt("partidas");
        String base = raiz.optString("imagens", "");
        if (base.startsWith(SERVIDOR_FOTOS)) d.imagens = base;

        JSONArray listaAug = raiz.getJSONArray("augments");
        for (int i = 0; i < listaAug.length(); i++) {
            JSONObject o = listaAug.getJSONObject(i);
            Augment a = new Augment();
            a.id = o.getString("id");
            a.nome = o.getString("nome");
            a.raridade = o.optString("raridade", "");
            a.efeito = o.optString("efeito", "");
            a.nota = o.optString("nota", "");
            a.geral = o.optBoolean("geral");
            a.foto = d.foto("tft-augment", o.optString("foto", ""));
            d.augments.put(a.id, a);
        }

        JSONArray listaComps = raiz.getJSONArray("comps");
        for (int i = 0; i < listaComps.length(); i++) {
            d.comps.add(d.lerComp(listaComps.getJSONObject(i)));
        }
        return d;
    }

    private Comp lerComp(JSONObject o) throws JSONException {
        Comp c = new Comp();
        c.id = o.getString("id");
        c.nome = o.getString("nome");
        c.nota = o.optString("nota", "");
        c.estilo = o.optString("estilo", "");
        c.top1 = o.optDouble("top1", Double.NaN);
        c.top4 = o.optDouble("top4", Double.NaN);
        c.media = o.optDouble("media", Double.NaN);
        c.partidas = o.optInt("partidas");
        c.origemPosicao = o.optString("origem_posicao", "");

        JSONArray time = o.optJSONArray("time");
        for (int i = 0; time != null && i < time.length(); i++) {
            JSONObject u = time.getJSONObject(i);
            Unidade un = new Unidade();
            un.nome = u.getString("nome");
            un.custo = u.optInt("custo");
            un.estrelas = u.optInt("estrelas");
            un.foto = foto("tft-champion", u.optString("foto", ""));
            un.linha = u.optInt("linha", -1);
            un.coluna = u.optInt("coluna", -1);
            c.time.add(un);
        }
        JSONArray itens = o.optJSONArray("itens");
        for (int i = 0; itens != null && i < itens.length(); i++) {
            JSONObject it = itens.getJSONObject(i);
            Itens grupo = new Itens();
            grupo.quem = it.getString("quem");
            lerItens(it.optJSONArray("lista"), grupo.lista);
            c.itens.add(grupo);
        }
        lerItens(o.optJSONArray("componentes"), c.componentes);
        JSONArray dicas = o.optJSONArray("dicas");
        for (int i = 0; dicas != null && i < dicas.length(); i++) c.dicas.add(dicas.getString(i));

        JSONArray augs = o.optJSONArray("augments");
        for (int i = 0; augs != null && i < augs.length(); i++) {
            JSONObject a = augs.getJSONObject(i);
            Augment achado = augments.get(a.getString("id"));
            if (achado == null) continue; // augment saiu do set: ignora em vez de quebrar
            Escolha e = new Escolha();
            e.augment = achado;
            e.prioridade = a.optBoolean("prioridade");
            c.augments.add(e);
        }
        Collections.sort(c.augments, new Comparator<Escolha>() {
            @Override
            public int compare(Escolha a, Escolha b) {
                if (a.prioridade != b.prioridade) return a.prioridade ? -1 : 1;
                return peso(a.augment.nota) - peso(b.augment.nota);
            }
        });
        return c;
    }

    private void lerItens(JSONArray de, List<Item> para) throws JSONException {
        for (int i = 0; de != null && i < de.length(); i++) {
            JSONObject o = de.getJSONObject(i);
            Item item = new Item();
            item.nome = o.getString("nome");
            item.foto = foto("tft-item", o.optString("foto", ""));
            para.add(item);
        }
    }

    private String foto(String pasta, String arquivo) {
        if (imagens.isEmpty() || !arquivo.matches("[A-Za-z0-9_.+-]+\\.png")) return null;
        return imagens + "/" + pasta + "/" + arquivo.replace("+", "%2B");
    }
}
