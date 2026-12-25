package com.newtube.mobile.ui.common;

import android.Manifest;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.widget.RemoteViews;

import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.recognition.DynamicIslandLaunchActivity;
import com.newtube.mobile.ui.recognition.DynamicIslandMusicService;

/**
 * AsarTube compact rounded-square Find Music widget: tapping opens the floating iOS-style
 * Dynamic Island music finder directly without blurring the screen or flashing an Activity.
 */
public class FindMusicWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_find_music);
        WidgetGlass.apply(context, views);

        PendingIntent pending = buildLaunchIntent(context);
        views.setOnClickPendingIntent(R.id.widget_find_root, pending);
        views.setOnClickPendingIntent(R.id.widget_find_mic, pending);
        manager.updateAppWidget(ids, views);
    }

    private static PendingIntent buildLaunchIntent(Context context) {
        boolean hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || Settings.canDrawOverlays(context);
        if (hasMic && hasOverlay) {
            Intent svc = new Intent(context, DynamicIslandMusicService.class)
                    .setAction(DynamicIslandMusicService.ACTION_START);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                return PendingIntent.getForegroundService(context, 1, svc, flags);
            }
            return PendingIntent.getService(context, 1, svc, flags);
        }
        Intent intent = new Intent(context, DynamicIslandLaunchActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
