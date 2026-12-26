package com.newtube.mobile.ui.common;

import android.content.Context;

/** Customization helper for Video card and Shorts corner radii (in dp); -1 keeps the theme default. */
public final class CardCorners {
    private static final String PREFS = "meetube_youtube_mode";

    private CardCorners() {
    }

    public static int corner(Context context, boolean shorts) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(shorts ? "short_corner" : "video_corner", -1);
    }

    public static void setCorner(Context context, boolean shorts, int dp) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(shorts ? "short_corner" : "video_corner", dp).apply();
    }

    public static float cornerPx(Context context, boolean shorts, float fallback) {
        int dp = corner(context, shorts);
        return dp < 0 ? fallback : dp * context.getResources().getDisplayMetrics().density;
    }
}
