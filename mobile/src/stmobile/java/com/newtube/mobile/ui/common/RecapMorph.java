package com.newtube.mobile.ui.common;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.PathInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.OneShotPreDrawListener;

import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.WeakHashMap;

/**
 * Shared capsule-morph open and close transition matching {@code MobileRecapActivity} (Recap 2026)
 * exactly:
 * <ul>
 *     <li>Open: expands from the tapped trigger bounds as a full capsule, squaring smoothly only
 *         in the final 28% (560ms, {@code PathInterpolator(0.2, 0, 0, 1)}).</li>
 *     <li>Close (Back): children fade out and shrink slightly first (240ms) while the container
 *         morphs smoothly back into the trigger pill and fades on landing (500ms,
 *         {@code PathInterpolator(0.4, 0, 0.2, 1)}).</li>
 *     <li>Fallback close (no trigger bounds): scale to 0.9 + fade out (260ms).</li>
 * </ul>
 */
public final class RecapMorph {
    private static final long OPEN_DURATION_MS = 560L;
    private static final long CLOSE_DURATION_MS = 500L;
    private static final long CONTENT_CLOSE_DURATION_MS = 240L;
    private static final long FALLBACK_CLOSE_DURATION_MS = 260L;

    private static final TimeInterpolator OPEN_EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final TimeInterpolator CLOSE_EASE = new PathInterpolator(0.4f, 0f, 0.2f, 1f);

    private final Activity mActivity;
    private final View mHost;
    private final Rect mFrom = new Rect();
    private final int mBgColor;
    private final int mPillColor;
    private final boolean mClearClipOnOpen;
    private final WeakHashMap<View, Float> mChildRestAlpha = new WeakHashMap<>();

    private ColorDrawable mSurface;
    private LayerDrawable mMorphBackground;
    private float mMorph = 1f;
    private boolean mHasFrom;
    private boolean mClosing;
    @Nullable
    private ValueAnimator mAnimator;
    @Nullable
    private OneShotPreDrawListener mPreDraw;

    public RecapMorph(@NonNull Activity activity, @NonNull View host, boolean clearClipOnOpen) {
        mActivity = activity;
        mHost = host;
        mClearClipOnOpen = clearClipOnOpen;
        mBgColor = ContextCompat.getColor(activity, R.color.mobile_color_background);
        mPillColor = ContextCompat.getColor(activity, R.color.mobile_color_surface);
    }

    /** Captures a visible attached view's screen bounds as {@code [left, top, right, bottom]}, or {@code null}. */
    @Nullable
    public static int[] captureBounds(@Nullable View from) {
        if (from == null || !from.isAttachedToWindow() || !from.isShown()
                || from.getWidth() <= 0 || from.getHeight() <= 0) {
            return null;
        }
        int[] at = new int[2];
        from.getLocationOnScreen(at);
        return new int[] {at[0], at[1], at[0] + from.getWidth(), at[1] + from.getHeight()};
    }

    /** Attaches the capsule outline and plays the opening morph when {@code from} is valid. */
    public void attachAndOpen(@Nullable int[] from, @Nullable Bundle savedInstanceState) {
        if (from == null || from.length != 4) {
            return;
        }
        mHasFrom = true;
        mActivity.overridePendingTransition(0, 0);
        mFrom.set(from[0], from[1], from[2], from[3]);

        ensureBackground();
        mSurface.setAlpha(0);
        mHost.setBackground(mMorphBackground);
        mHost.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int w = view.getWidth();
                int h = view.getHeight();
                if (w <= 0 || h <= 0) {
                    return;
                }
                float m = mMorph;
                int left = Math.round(mFrom.left * (1f - m));
                int top = Math.round(mFrom.top * (1f - m));
                int right = Math.round(mFrom.right + (w - mFrom.right) * m);
                int bottom = Math.round(mFrom.bottom + (h - mFrom.bottom) * m);
                // Exact Recap 2026 capsule curve: stays fully round until the final 28%.
                float square = Math.max(0f, (m - 0.72f) / 0.28f);
                square = square * square * (3f - 2f * square);
                float round = Math.min(right - left, bottom - top) / 2f;
                outline.setRoundRect(left, top, right, bottom, round * (1f - square));
            }
        });
        mHost.setClipToOutline(true);

        if (savedInstanceState == null) {
            mMorph = 0f;
            mHost.setAlpha(1f);
            captureChildrenRestAlpha();
            setChildrenState(0f, 0.96f);
            mHost.setVisibility(View.INVISIBLE);
            mPreDraw = OneShotPreDrawListener.add(mHost, () -> {
                mPreDraw = null;
                if (mClosing || mActivity.isFinishing() || mActivity.isDestroyed()) {
                    return;
                }
                if (mHost.getWidth() <= 0 || mHost.getHeight() <= 0) {
                    mMorph = 1f;
                    mHost.setVisibility(View.VISIBLE);
                    setChildrenState(1f, 1f);
                    mChildRestAlpha.clear();
                    if (mClearClipOnOpen) {
                        mHost.setClipToOutline(false);
                        mHost.setBackgroundColor(mBgColor);
                    }
                    return;
                }
                int[] at = new int[2];
                mHost.getLocationOnScreen(at);
                mFrom.set(from[0] - at[0], from[1] - at[1], from[2] - at[0], from[3] - at[1]);
                mHost.setVisibility(View.VISIBLE);
                mHost.invalidateOutline();
                animateMorph(1f, OPEN_DURATION_MS, OPEN_EASE, null);
            });
        }
    }

    /** Returns true if a close animation has already been triggered. */
    public boolean isClosing() {
        return mClosing;
    }

    /** Returns current morph progress (0 = trigger pill, 1 = full screen). */
    public float progress() {
        return mMorph;
    }

    /** Plays the exact Recap 2026 closing morph and finishes the activity with no system transition. */
    public void close() {
        if (mClosing) {
            return;
        }
        mClosing = true;
        cancelPreDraw();
        cancelAnimator();

        Runnable finishNow = () -> {
            if (!mActivity.isFinishing()) {
                mActivity.finish();
            }
            mActivity.overridePendingTransition(0, 0);
        };

        if (!mHasFrom || mFrom.isEmpty() || mHost.getWidth() <= 0 || mHost.getHeight() <= 0) {
            mHost.animate().cancel();
            mHost.animate()
                    .alpha(0f)
                    .scaleX(0.9f)
                    .scaleY(0.9f)
                    .setDuration(FALLBACK_CLOSE_DURATION_MS)
                    .setInterpolator(CLOSE_EASE)
                    .withEndAction(finishNow)
                    .start();
            return;
        }

        ensureBackground();
        mSurface.setAlpha(Math.round(255 * Math.min(1f, mMorph / 0.55f)));
        mHost.setBackground(mMorphBackground);
        mHost.setClipToOutline(true);

        // Decoupled fast exit for content, matching Recap 2026 (mWeb fades + scales to 0.94 over 240ms).
        if (mHost instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) mHost;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() == View.GONE) {
                    continue;
                }
                child.animate().cancel();
                child.animate()
                        .alpha(0f)
                        .scaleX(0.94f)
                        .scaleY(0.94f)
                        .setStartDelay(0)
                        .setDuration(CONTENT_CLOSE_DURATION_MS)
                        .setInterpolator(CLOSE_EASE)
                        .start();
            }
        }

        animateMorph(0f, CLOSE_DURATION_MS, CLOSE_EASE, finishNow);
    }

    /** Cancels any running morph animation (call from {@code onDestroy}). */
    public void cancel() {
        cancelPreDraw();
        cancelAnimator();
        mHost.animate().cancel();
        if (mHost instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) mHost;
            for (int i = 0; i < group.getChildCount(); i++) {
                group.getChildAt(i).animate().cancel();
            }
        }
        mChildRestAlpha.clear();
    }

    private void ensureBackground() {
        if (mMorphBackground == null) {
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(mPillColor);
            mSurface = new ColorDrawable(mBgColor);
            mMorphBackground = new LayerDrawable(new Drawable[] {pill, mSurface});
        }
    }

    private void animateMorph(float to, long duration, TimeInterpolator ease, @Nullable Runnable end) {
        cancelAnimator();
        ValueAnimator animator = ValueAnimator.ofFloat(mMorph, to);
        animator.setDuration(duration);
        animator.setInterpolator(ease);
        animator.addUpdateListener(v -> {
            mMorph = (float) v.getAnimatedValue();
            if (mSurface != null) {
                mSurface.setAlpha(Math.round(255 * Math.min(1f, mMorph / 0.55f)));
            }
            mHost.setAlpha(mClosing ? Math.min(1f, mMorph / 0.15f) : 1f);
            if (!mClosing) {
                float contentAlpha = Math.min(1f, Math.max(0f, (mMorph - 0.10f) / 0.55f));
                setChildrenState(contentAlpha, 0.96f + 0.04f * contentAlpha);
            }
            mHost.invalidateOutline();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean mCancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                mCancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (mAnimator == animation) {
                    mAnimator = null;
                }
                if (mCancelled) {
                    return;
                }
                if (to >= 1f && !mClosing) {
                    setChildrenState(1f, 1f);
                    mChildRestAlpha.clear();
                    if (mClearClipOnOpen) {
                        mHost.setClipToOutline(false);
                        mHost.setBackgroundColor(mBgColor);
                    }
                }
                if (end != null) {
                    end.run();
                }
            }
        });
        mAnimator = animator;
        animator.start();
    }

    private void captureChildrenRestAlpha() {
        mChildRestAlpha.clear();
        if (!(mHost instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) mHost;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            mChildRestAlpha.put(child, child.getAlpha());
        }
    }

    private void setChildrenState(float factor, float scale) {
        if (!(mHost instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) mHost;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() == View.GONE) {
                continue;
            }
            Float rest = mChildRestAlpha.get(child);
            float baseAlpha = rest != null ? rest : 1f;
            child.setAlpha(baseAlpha * factor);
            child.setScaleX(scale);
            child.setScaleY(scale);
        }
    }

    private void cancelPreDraw() {
        if (mPreDraw != null) {
            mPreDraw.removeListener();
            mPreDraw = null;
        }
    }

    private void cancelAnimator() {
        if (mAnimator != null) {
            mAnimator.cancel();
            mAnimator = null;
        }
    }
}
