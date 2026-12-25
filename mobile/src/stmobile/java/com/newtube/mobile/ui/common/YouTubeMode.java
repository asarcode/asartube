package com.newtube.mobile.ui.common;

import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * MEETUBE(youtube mode): Settings > Customization > YouTube mode. Video cards lose their rounded
 * corners and the bottom bar docks to the screen's bottom edge, full width and flat, its frosted
 * glass running under the gesture area like YouTube's bar. The shapes are theme attributes
 * (ThemeOverlay.MeeTube.YouTubeMode); the screens with the bar let their content reach the bottom
 * edge ({@link MobileActivity#shouldInsetContentForNavigationBar}) and call {@link #dockBar}.
 */
public final class YouTubeMode {
    private static final String PREFS = "meetube_youtube_mode";

    private YouTubeMode() {
    }

    public static boolean isOn(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean("on", false);
    }

    public static void setOn(Context context, boolean on) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean("on", on).apply();
    }

    /** MEETUBE(issue #477): Customization > Video / Shorts corners, in dp; -1 keeps the theme's own. */
    public static int corner(Context context, boolean shorts) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(shorts ? "short_corner" : "video_corner", -1);
    }

    public static void setCorner(Context context, boolean shorts, int dp) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(shorts ? "short_corner" : "video_corner", dp).apply();
    }

    /** The picked corner in pixels, or {@code fallback} (the layout's own) when none is picked. */
    public static float cornerPx(Context context, boolean shorts, float fallback) {
        int dp = corner(context, shorts);
        return dp < 0 ? fallback : dp * context.getResources().getDisplayMetrics().density;
    }

    static void applyTo(Context context, Resources.Theme theme) {
        if (isOn(context)) {
            theme.applyStyle(R.style.ThemeOverlay_MeeTube_YouTubeMode, true);
        }
    }

    /**
     * The docked bar pads its tabs above the gesture area; {@code clearance} (may be null) gets the
     * bar's full height, for the lists and cards that must end above it.
     */
    public static void dockBar(View bar, @androidx.annotation.Nullable java.util.function.IntConsumer clearance) {
        int padBottom = bar.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(bar, (v, insets) -> {
            Insets nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), padBottom + nav.bottom);
            return insets;
        });
        if (clearance != null) {
            bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (b - t != ob - ot) {
                    clearance.accept(b - t);
                }
            });
        }
        ViewCompat.requestApplyInsets(bar);
    }

    /** Sets a list's bottom padding (or a view's bottom margin) to the docked bar's height. */
    public static void padBottom(@androidx.annotation.Nullable View view, int px) {
        if (view == null) {
            return;
        }
        view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), px);
    }

    public static void marginBottom(@androidx.annotation.Nullable View view, int px) {
        if (view != null && view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) view.getLayoutParams()).bottomMargin = px;
            view.requestLayout();
        }
    }

    /** Crisp YouTube surface color (#0F0F0F dark, #FFFFFF light). */
    public static int surfaceColor(Context context) {
        return ThemeMode.isLight(context) ? 0xFFFFFFFF : 0xFF0F0F0F;
    }

    /** Crisp YouTube secondary pill / button color (#272727 dark, #F2F2F2 light). */
    public static int pillColor(Context context) {
        return ThemeMode.isLight(context) ? 0xFFF2F2F2 : 0xFF272727;
    }

    /** Subtle YouTube divider hairline (#E5E5E5 light, #262626 dark). */
    public static int dividerColor(Context context) {
        return ThemeMode.isLight(context) ? 0xFFE5E5E5 : 0xFF262626;
    }

    /** Primary text/icon ink (#0F0F0F light, #F1F1F1 dark). */
    public static int onSurfaceColor(Context context) {
        return ThemeMode.isLight(context) ? 0xFF0F0F0F : 0xFFF1F1F1;
    }

    /** Recursively remove glass tint, rim, and elevation so floating pills become flat YouTube chrome. */
    public static void flattenGlass(@androidx.annotation.Nullable View view) {
        if (view == null) {
            return;
        }
        if (view instanceof GlassView) {
            GlassView gv = (GlassView) view;
            gv.setTint(0x00000000);
            gv.setRim(false);
            gv.setElevation(0f);
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                flattenGlass(vg.getChildAt(i));
            }
        }
    }

    /** Apply solid YouTube surface color to an Activity root/content background. */
    public static void styleScreenRoot(@androidx.annotation.Nullable android.app.Activity activity) {
        if (activity == null || !isOn(activity)) {
            return;
        }
        int bg = surfaceColor(activity);
        if (activity.getWindow() != null) {
            activity.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bg));
        }
        View content = activity.findViewById(android.R.id.content);
        if (content != null) {
            content.setBackgroundColor(bg);
        }
    }

    /** Give any bar a solid YouTube surface background with an optional top or bottom hairline divider. */
    public static void styleHairlineBar(@androidx.annotation.Nullable View bar, boolean bottomHairline) {
        if (bar == null || !isOn(bar.getContext())) {
            return;
        }
        Context context = bar.getContext();
        int surface = surfaceColor(context);
        if (bar instanceof GlassView) {
            GlassView gv = (GlassView) bar;
            gv.setTint(surface);
            gv.setRim(false);
            gv.setElevation(0f);
        } else {
            bar.setElevation(0f);
        }
        int h = Math.max(1, Math.round(context.getResources().getDisplayMetrics().density * 0.75f));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(surface);
        android.graphics.drawable.GradientDrawable hairline = new android.graphics.drawable.GradientDrawable();
        hairline.setColor(dividerColor(context));
        hairline.setSize(-1, h);
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[] {bg, hairline});
        ld.setLayerGravity(1, (bottomHairline ? android.view.Gravity.BOTTOM : android.view.Gravity.TOP)
                | android.view.Gravity.FILL_HORIZONTAL);
        ld.setLayerHeight(1, h);
        bar.setBackground(ld);
    }

    /** Style a button/tile/card as a flat YouTube rounded pill (#272727 dark, #F2F2F2 light). */
    public static void stylePill(@androidx.annotation.Nullable View view, float cornerDp) {
        if (view == null || !isOn(view.getContext())) {
            return;
        }
        float dp = view.getResources().getDisplayMetrics().density;
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(pillColor(view.getContext()));
        d.setCornerRadius(cornerDp * dp);
        view.setBackground(d);
        view.setElevation(0f);
    }

    /** Style the top header bar and all glass pills inside it as a solid flat YouTube-style header. */
    public static void styleHeader(@androidx.annotation.Nullable View topBar, @androidx.annotation.Nullable View brandGlass) {
        if (topBar == null || !isOn(topBar.getContext())) {
            return;
        }
        styleHairlineBar(topBar, true);
        flattenGlass(topBar);
        if (brandGlass instanceof GlassView) {
            GlassView gv = (GlassView) brandGlass;
            gv.setTint(0x00000000);
            gv.setRim(false);
            gv.setElevation(0f);
        } else if (brandGlass != null) {
            brandGlass.setBackground(null);
            brandGlass.setElevation(0f);
        }
    }

    /** Style the docked bottom nav bar as a solid flat YouTube bottom bar with top hairline. */
    public static void styleNavBar(@androidx.annotation.Nullable GlassView bar) {
        if (bar == null || !isOn(bar.getContext())) {
            return;
        }
        styleHairlineBar(bar, false);
    }
}
