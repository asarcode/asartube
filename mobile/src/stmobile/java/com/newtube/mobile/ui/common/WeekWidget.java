package com.newtube.mobile.ui.common;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** AsarTube Your Week widget (Flow-style 7-day watching/listening stats card). */
public class WeekWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_week);
        WidgetGlass.apply(context, views);
        views.setOnClickPendingIntent(R.id.widget_week_root, AppShortcuts.open(context, AppShortcuts.HOME));
        views.setOnClickPendingIntent(R.id.widget_week_music, AppShortcuts.open(context, AppShortcuts.MEETUNE));
        manager.updateAppWidget(ids, views);
    }
}
