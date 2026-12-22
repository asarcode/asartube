package com.newtube.mobile.ui.common;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** AsarTube Continue Watching widget (Flow-style recently played card). */
public class RecentlyPlayedWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_recently_played);
        WidgetGlass.apply(context, views);
        views.setOnClickPendingIntent(R.id.widget_recent_root, AppShortcuts.open(context, AppShortcuts.HOME));
        manager.updateAppWidget(ids, views);
    }
}
