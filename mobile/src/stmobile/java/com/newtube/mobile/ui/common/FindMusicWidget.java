package com.newtube.mobile.ui.common;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.recognition.RecognizeMusicActivity;

/**
 * AsarTube compact rounded-square Find Music widget (Flow-style): tapping opens the
 * Recognize Music screen directly and starts listening immediately.
 */
public class FindMusicWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_find_music);
        WidgetGlass.apply(context, views);

        Intent intent = new Intent(context, RecognizeMusicActivity.class)
                .putExtra(RecognizeMusicActivity.EXTRA_AUTO_START, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        views.setOnClickPendingIntent(R.id.widget_find_root, pending);
        views.setOnClickPendingIntent(R.id.widget_find_mic, pending);
        manager.updateAppWidget(ids, views);
    }
}
