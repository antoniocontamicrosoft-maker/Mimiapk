package com.antonio.mimiplayer;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.widget.RemoteViews;

/**
 * Widget de tela inicial do Mimi Player: faixa atual + anterior/play/proxima
 * em vidro cinza, combinando com o app. Tocar no corpo abre o player.
 */
public class PlayerWidgetProvider extends AppWidgetProvider {

    static final String ACTION_TOGGLE = "com.antonio.mimiplayer.WIDGET_TOGGLE";
    static final String ACTION_NEXT = "com.antonio.mimiplayer.WIDGET_NEXT";
    static final String ACTION_PREV = "com.antonio.mimiplayer.WIDGET_PREV";

    static RemoteViews buildViews(Context context, String title, String artist, boolean playing) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_player);
        views.setTextViewText(R.id.widget_title, title != null ? title : "mimi player");
        views.setTextViewText(R.id.widget_artist, artist != null ? artist : "toque pra abrir ☆");
        views.setTextViewText(R.id.widget_play, playing ? "❚❚" : "▶");

        Intent open = new Intent(context, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(
                context, 10, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        views.setOnClickPendingIntent(R.id.widget_prev,
                broadcast(context, ACTION_PREV, 11));
        views.setOnClickPendingIntent(R.id.widget_play,
                broadcast(context, ACTION_TOGGLE, 12));
        views.setOnClickPendingIntent(R.id.widget_next,
                broadcast(context, ACTION_NEXT, 13));
        return views;
    }

    private static PendingIntent broadcast(Context context, String action, int requestCode) {
        Intent intent = new Intent(context, PlayerWidgetProvider.class).setAction(action);
        return PendingIntent.getBroadcast(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void updateAll(Context context, String title, String artist, boolean playing) {
        updateAll(context, title, artist, playing, null);
    }

    static void updateAll(Context context, String title, String artist, boolean playing,
                          Bitmap art) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName component = new ComponentName(context, PlayerWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(component);
        if (ids.length == 0) return;
        RemoteViews views = buildViews(context, title, artist, playing);
        if (art != null) {
            try {
                Bitmap small = Bitmap.createScaledBitmap(art, 160, 160, true);
                views.setImageViewBitmap(R.id.widget_art, small);
            } catch (Exception ignored) { }
        }
        for (int id : ids) manager.updateAppWidget(id, views);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        MainActivity activity = MainActivity.instance;
        String title = activity != null ? activity.widgetTitle() : null;
        String artist = activity != null ? activity.widgetArtist() : null;
        boolean playing = activity != null && activity.widgetPlaying();
        RemoteViews views = buildViews(context, title, artist, playing);
        for (int id : appWidgetIds) manager.updateAppWidget(id, views);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        if (action == null) return;
        MainActivity activity = MainActivity.instance;
        if (activity == null) {
            if (ACTION_TOGGLE.equals(action) || ACTION_NEXT.equals(action)
                    || ACTION_PREV.equals(action)) {
                Intent open = new Intent(context, MainActivity.class)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(open);
            }
            return;
        }
        if (ACTION_TOGGLE.equals(action)) {
            activity.handleNotificationAction(PlayerService.ACTION_TOGGLE);
        } else if (ACTION_NEXT.equals(action)) {
            activity.handleNotificationAction(PlayerService.ACTION_NEXT);
        } else if (ACTION_PREV.equals(action)) {
            activity.handleNotificationAction(PlayerService.ACTION_PREV);
        }
    }
}
