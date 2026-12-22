package app.prancheta;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Chamadas do Android 8+ feitas por reflexão, para o projeto compilar tanto no Gradle
 * quanto com o SDK antigo usado para gerar o APK de teste.
 */
final class Compat {

    private Compat() {}

    static Notification.Builder notificacao(Context c, String canal, String nome) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                Class<?> tipo = Class.forName("android.app.NotificationChannel");
                Object novo = tipo.getConstructor(String.class, CharSequence.class, int.class)
                        .newInstance(canal, nome, 2); // 2 = IMPORTANCE_LOW, sem som
                NotificationManager nm =
                        (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                NotificationManager.class.getMethod("createNotificationChannel", tipo)
                        .invoke(nm, novo);
                return Notification.Builder.class.getConstructor(Context.class, String.class)
                        .newInstance(c, canal);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        return new Notification.Builder(c);
    }

    static void iniciar(Context c, Intent i) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
                return;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        c.startService(i);
    }
}
