package com.newtube.mobile.ui.common;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** AsarTube Downloads widget (Flow-style quick access to downloaded videos & songs). */
public class DownloadsFlowWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_downloads_flow);
        WidgetGlass.apply(context, views);
        views.setOnClickPendingIntent(R.id.widget_downloads_root, AppShortcuts.open(context, AppShortcuts.HOME));
        manager.updateAppWidget(ids, views);
    }
}
