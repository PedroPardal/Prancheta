package app.prancheta;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Guarda os dados do meta: os que vêm no app e os baixados depois. */
final class Repositorio {

    interface Aviso {
        void terminou(boolean atualizou);
    }

    private static final String ARQUIVO = "meta.json";
    private static final int LIMITE_BYTES = 2 * 1024 * 1024;

    private Repositorio() {}

    static boolean temEndereco(Context c) {
        return c.getString(R.string.url_dados).startsWith("https://");
    }

    /** Usa o arquivo baixado quando ele é tão novo quanto o que veio no app. */
    static Dados carregar(Context c) {
        Dados doApp = null;
        Dados baixado = null;
        try {
            doApp = Dados.ler(texto(c.getAssets().open(ARQUIVO)));
        } catch (Exception e) {
            // segue: pode haver um baixado
        }
        File f = new File(c.getFilesDir(), ARQUIVO);
        if (f.exists()) {
            try {
                baixado = Dados.ler(texto(new FileInputStream(f)));
            } catch (Exception e) {
                f.delete(); // corrompido: volta para o que veio no app
            }
        }
        if (baixado != null
                && (doApp == null || baixado.atualizado.compareTo(doApp.atualizado) >= 0)) {
            return baixado;
        }
        return doApp != null ? doApp : new Dados();
    }

    /** Baixa em segundo plano. Só troca o arquivo se o novo for válido. */
    static void atualizar(Context contexto, final Aviso aviso) {
        final Context c = contexto.getApplicationContext();
        final Handler tela = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean ok = baixar(c);
                tela.post(new Runnable() {
                    @Override
                    public void run() {
                        aviso.terminou(ok);
                    }
                });
            }
        }).start();
    }

    private static boolean baixar(Context c) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(c.getString(R.string.url_dados)).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            if (con.getResponseCode() != 200) return false;
            String novo = texto(con.getInputStream());
            if (Dados.ler(novo).comps.isEmpty()) return false;
            File temp = new File(c.getFilesDir(), ARQUIVO + ".novo");
            FileOutputStream saida = new FileOutputStream(temp);
            try {
                saida.write(novo.getBytes("UTF-8"));
            } finally {
                saida.close();
            }
            return temp.renameTo(new File(c.getFilesDir(), ARQUIVO));
        } catch (Exception e) {
            return false;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String texto(InputStream entrada) throws IOException {
        try {
            ByteArrayOutputStream tudo = new ByteArrayOutputStream();
            byte[] bloco = new byte[8192];
            int n;
            while ((n = entrada.read(bloco)) > 0) {
                tudo.write(bloco, 0, n);
                if (tudo.size() > LIMITE_BYTES) throw new IOException("arquivo grande demais");
            }
            return tudo.toString("UTF-8");
        } finally {
            entrada.close();
        }
    }
}
