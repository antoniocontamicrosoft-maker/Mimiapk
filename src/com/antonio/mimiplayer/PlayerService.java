package com.antonio.mimiplayer;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Servico em primeiro plano do Mimi Player: mantem a notificacao com
 * controles viva (e a musica tocando) com o app em segundo plano ou
 * a tela bloqueada. Os botoes da notificacao chegam aqui como intents
 * e sao repassados pra MainActivity, que e quem toca a musica.
 */
public class PlayerService extends Service {

    static final String ACTION_TOGGLE = "com.antonio.mimiplayer.TOGGLE";
    static final String ACTION_NEXT = "com.antonio.mimiplayer.NEXT";
    static final String ACTION_PREV = "com.antonio.mimiplayer.PREV";
    static final String ACTION_STOP = "com.antonio.mimiplayer.STOP";
    static final String EXTRA_NOTIFICATION = "notification";

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification notification = null;
        if (intent != null) {
            notification = intent.getParcelableExtra(EXTRA_NOTIFICATION);
        }
        if (notification != null) {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(MainActivity.NOTIF_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(MainActivity.NOTIF_ID, notification);
            }
        }
        String action = intent != null ? intent.getAction() : null;
        if (action != null && !action.equals(Intent.ACTION_MAIN)) {
            MainActivity activity = MainActivity.instance;
            if (activity != null) {
                activity.handleNotificationAction(action);
            } else if (ACTION_STOP.equals(action)) {
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
