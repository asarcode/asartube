package com.newtube.mobile.ui.common;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** AsarTube Turntable widget (Flow-style vinyl music card). */
public class TurntableWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_turntable);
        WidgetGlass.apply(context, views);
        views.setOnClickPendingIntent(R.id.widget_turntable_root, AppShortcuts.open(context, AppShortcuts.MEETUNE_RESUME));
        views.setOnClickPendingIntent(R.id.widget_turntable_play, AppShortcuts.open(context, AppShortcuts.MEETUNE_RESUME));
        manager.updateAppWidget(ids, views);
    }
}
