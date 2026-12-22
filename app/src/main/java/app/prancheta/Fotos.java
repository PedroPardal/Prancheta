package app.prancheta;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Fotos dos campeões e itens, do servidor oficial da Riot (Data Dragon).
 * Cada foto é baixada uma vez e fica guardada no celular; depois abre sem internet.
 */
final class Fotos {

    interface Pronta {
        void chegou(Bitmap foto);
    }

    interface Progresso {
        void andou(int prontas, int faltaram, int total);
    }

    private static final LruCache<String, Bitmap> MEMORIA = new LruCache<String, Bitmap>(300);
    private static final ExecutorService FILA = Executors.newFixedThreadPool(4);
    private static final Handler TELA = new Handler(Looper.getMainLooper());
    private static final int LIMITE_BYTES = 1024 * 1024;

    private Fotos() {}

    /** Entrega a foto na hora se já estiver na memória; senão, avisa quando chegar. */
    static void pedir(Context contexto, final String url, final Pronta quando) {
        if (url == null) return;
        Bitmap pronta = MEMORIA.get(url);
        if (pronta != null) {
            quando.chegou(pronta);
            return;
        }
        final Context c = contexto.getApplicationContext();
        FILA.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap b = carregar(c, url);
                if (b == null) return;
                TELA.post(new Runnable() {
                    @Override
                    public void run() {
                        quando.chegou(b);
                    }
                });
            }
        });
    }

    /** Deixa todas as fotos guardadas antes de a partida começar. */
    static void baixarTodas(Context contexto, List<String> urls, final Progresso progresso) {
        final Context c = contexto.getApplicationContext();
        final int total = urls.size();
        final AtomicInteger prontas = new AtomicInteger();
        final AtomicInteger faltaram = new AtomicInteger();
        for (final String url : urls) {
            FILA.execute(new Runnable() {
                @Override
                public void run() {
                    if (garantir(c, url)) prontas.incrementAndGet();
                    else faltaram.incrementAndGet();
                    TELA.post(new Runnable() {
                        @Override
                        public void run() {
                            progresso.andou(prontas.get(), faltaram.get(), total);
                        }
                    });
                }
            });
        }
    }

    /** Só confere se está guardada; abrir centenas de fotos aqui travaria a fila à toa. */
    private static boolean garantir(Context c, String url) {
        return arquivo(c, url).length() > 0 || carregar(c, url) != null;
    }

    private static Bitmap carregar(Context c, String url) {
        Bitmap b = MEMORIA.get(url);
        if (b != null) return b;
        File guardada = arquivo(c, url);
        if (guardada.exists()) {
            b = BitmapFactory.decodeFile(guardada.getPath());
            if (b == null) guardada.delete(); // download cortado: baixa de novo
        }
        for (int tentativa = 0; b == null && tentativa < 3; tentativa++) {
            if (baixar(url, guardada)) b = BitmapFactory.decodeFile(guardada.getPath());
        }
        if (b != null) MEMORIA.put(url, b);
        return b;
    }

    private static File arquivo(Context c, String url) {
        File pasta = new File(c.getFilesDir(), "fotos");
        pasta.mkdirs();
        int nome = url.lastIndexOf('/');
        int tipo = url.lastIndexOf('/', nome - 1);
        return new File(pasta, url.substring(tipo + 1).replace('/', '_'));
    }

    private static boolean baixar(String url, File destino) {
        HttpURLConnection con = null;
        File temp = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            if (con.getResponseCode() != 200) return false;
            temp = File.createTempFile("foto", null, destino.getParentFile());
            InputStream entrada = con.getInputStream();
            FileOutputStream saida = new FileOutputStream(temp);
            try {
                byte[] bloco = new byte[8192];
                int n;
                int soma = 0;
                while ((n = entrada.read(bloco)) > 0) {
                    soma += n;
                    if (soma > LIMITE_BYTES) throw new IOException("foto grande demais");
                    saida.write(bloco, 0, n);
                }
            } finally {
                saida.close();
                entrada.close();
            }
            return temp.renameTo(destino);
        } catch (IOException e) {
            return false;
        } finally {
            if (temp != null) temp.delete(); // não faz nada se já foi renomeado
            if (con != null) con.disconnect();
        }
    }
}
