package com.newtube.mobile.ui.common;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** AsarTube Playlist / Watch Later widget (Flow-style quick access card). */
public class PlaylistFlowWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_playlist_flow);
        WidgetGlass.apply(context, views);
        views.setOnClickPendingIntent(R.id.widget_playlist_root, AppShortcuts.open(context, AppShortcuts.HOME));
        views.setOnClickPendingIntent(R.id.widget_playlist_refresh, AppShortcuts.open(context, AppShortcuts.HOME));
        manager.updateAppWidget(ids, views);
    }
}
