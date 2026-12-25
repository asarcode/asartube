package com.newtube.mobile.ui.common;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import java.lang.ref.WeakReference;

/**
 * Global smooth iOS-style spring press/click animation hooked into {@link MobileActivity}.
 * Gently scales down clickable buttons, pills, and cards on touch and springs them back on release
 * without affecting scrolling or full-screen containers.
 */
public final class SpringPress {
    private static final float PRESS_SCALE = 0.95f;
    private static final float DOWN_STIFFNESS = 750f;
    private static final float DOWN_DAMPING = 0.75f;
    private static final float UP_STIFFNESS = 500f;
    private static final float UP_DAMPING = 0.58f;

    @Nullable
    private static WeakReference<View> sTarget;
    private static float sDownX;
    private static float sDownY;
    private static float sSlop;

    private SpringPress() {
    }

    public static void onTouch(@Nullable View root, @NonNull MotionEvent event) {
        if (root == null) {
            return;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                sDownX = event.getX();
                sDownY = event.getY();
                sSlop = ViewConfiguration.get(root.getContext()).getScaledTouchSlop();
                View hit = findClickable(root, (int) sDownX, (int) sDownY);
                if (hit != null && isGoodTarget(root, hit)) {
                    sTarget = new WeakReference<>(hit);
                    animateScale(hit, PRESS_SCALE, DOWN_STIFFNESS, DOWN_DAMPING);
                } else {
                    sTarget = null;
                }
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                View target = sTarget != null ? sTarget.get() : null;
                if (target != null && Math.hypot(event.getX() - sDownX, event.getY() - sDownY) > sSlop) {
                    release();
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                release();
                break;
        }
    }

    /** Standalone spring-bounce helper for any view (e.g., Dynamic Island buttons). */
    public static void attach(@NonNull View view) {
        view.setOnTouchListener((v, e) -> {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                animateScale(v, 0.92f, DOWN_STIFFNESS, DOWN_DAMPING);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                animateScale(v, 1f, UP_STIFFNESS, UP_DAMPING);
            }
            return false;
        });
    }

    private static void release() {
        View target = sTarget != null ? sTarget.get() : null;
        sTarget = null;
        if (target != null) {
            animateScale(target, 1f, UP_STIFFNESS, UP_DAMPING);
        }
    }

    private static boolean isGoodTarget(@NonNull View root, @NonNull View view) {
        if (!view.isEnabled() || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return false;
        }
        // Skip huge root/full-screen containers so background taps never scale the whole screen.
        int rw = root.getWidth();
        int rh = root.getHeight();
        if (rw > 0 && rh > 0 && view.getWidth() > rw * 0.92f && view.getHeight() > rh * 0.55f) {
            return false;
        }
        return true;
    }

    @Nullable
    private static View findClickable(@NonNull View view, int x, int y) {
        if (view.getVisibility() != View.VISIBLE || !view.isShown()) {
            return null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = group.getChildAt(i);
                int cx = x - child.getLeft() + group.getScrollX();
                int cy = y - child.getTop() + group.getScrollY();
                if (cx >= 0 && cx < child.getWidth() && cy >= 0 && cy < child.getHeight()) {
                    View found = findClickable(child, cx, cy);
                    if (found != null) {
                        return found;
                    }
                }
            }
        }
        return view.isClickable() && view.isEnabled() ? view : null;
    }

    public static void animateScale(@NonNull View view, float target, float stiffness, float damping) {
        SpringAnimation sx = new SpringAnimation(view, SpringAnimation.SCALE_X, target);
        sx.getSpring().setStiffness(stiffness).setDampingRatio(damping);
        sx.start();
        SpringAnimation sy = new SpringAnimation(view, SpringAnimation.SCALE_Y, target);
        sy.getSpring().setStiffness(stiffness).setDampingRatio(damping);
        sy.start();
    }
}
