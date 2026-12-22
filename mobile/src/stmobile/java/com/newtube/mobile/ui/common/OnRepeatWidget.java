package com.newtube.mobile.ui.common;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** AsarTube On Repeat widget (Flow-style repeat songs card with shuffle shortcut). */
public class OnRepeatWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_on_repeat);
        WidgetGlass.apply(context, views);
        views.setOnClickPendingIntent(R.id.widget_on_repeat_root, AppShortcuts.open(context, AppShortcuts.MEETUNE));
        views.setOnClickPendingIntent(R.id.widget_on_repeat_shuffle, AppShortcuts.open(context, AppShortcuts.MEETUNE_RESUME));
        manager.updateAppWidget(ids, views);
    }
}
