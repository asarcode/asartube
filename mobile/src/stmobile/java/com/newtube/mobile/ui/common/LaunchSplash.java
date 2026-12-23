package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * AsarTube launch animation: displays the exact same Flow logo used on the app icon
 * with a smooth scale-pop and fade over Home's first frame once per process.
 */
public final class LaunchSplash {
    public static final int OFF = 0;
    public static final int GLASS_TILE = 1;
    public static final int GLASS_SHADOW = 2;
    public static final int TRACE = 3;
    public static final int PILL = 4;
    public static final int RIPPLE = 5;
    private static final String PREFS = "launch_splash";
    private static final String STYLE = "style";
    private static final long POP_MS = 220;
    private static final long HOLD_MS = 240;
    private static final long FADE_MS = 180;
    private static boolean sPlayed;

    private LaunchSplash() {
    }

    public static int style(Context context) {
        return prefs(context).getInt(STYLE, GLASS_TILE);
    }

    public static void setStyle(Context context, int style) {
        prefs(context).edit().putInt(STYLE, style).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void play(Activity activity) {
        if (sPlayed) {
            return;
        }
        sPlayed = true;
        if (style(activity) == OFF) {
            return;
        }
        float dp = activity.getResources().getDisplayMetrics().density;
        FrameLayout backdrop = new FrameLayout(activity);
        backdrop.setBackgroundColor(ContextCompat.getColor(activity, R.color.mobile_color_background));
        backdrop.setClickable(true);

        ImageView logo = new ImageView(activity);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setImageResource(R.drawable.ic_flow_launcher_fg);
        // Match Android 12+ system splash icon canvas (288dp, no background) so the A logo stays the
        // exact same pixel size across the handoff instead of shrinking at the end.
        int size = Math.round(288 * dp);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size, Gravity.CENTER);
        backdrop.addView(logo, lp);

        // Start visible at full opacity so the handoff from the system splash is seamless (no black flash or sudden pop).
        logo.setScaleX(1f);
        logo.setScaleY(1f);
        logo.setAlpha(1f);

        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        decor.addView(backdrop, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        logo.animate()
                .scaleX(1.06f)
                .scaleY(1.06f)
                .setDuration(POP_MS)
                .setInterpolator(Motion.EMPHASIZED_DECELERATE)
                .start();

        backdrop.animate()
                .alpha(0f)
                .setStartDelay(HOLD_MS)
                .setDuration(FADE_MS)
                .setInterpolator(Motion.STANDARD)
                .withEndAction(() -> {
                    if (backdrop.getParent() instanceof ViewGroup) {
                        ((ViewGroup) backdrop.getParent()).removeView(backdrop);
                    }
                })
                .start();
    }
}
