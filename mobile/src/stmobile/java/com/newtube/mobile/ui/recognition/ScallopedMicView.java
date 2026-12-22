package com.newtube.mobile.ui.recognition;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Draws Flow's signature red 12-petal scalloped/wavy cookie recognition badge with
 * smooth rotation and audio-reactive pulsing animation.
 */
public class ScallopedMicView extends View {
    private static final int PETALS = 12;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();

    private float mRotationDeg;
    private float mPulse = 1f;
    private float mWavePhase;
    private float mAmplitude = 0.08f;
    private boolean mAnimating;
    @Nullable private ValueAnimator mSpinner;

    public ScallopedMicView(Context context) {
        super(context);
        init();
    }

    public ScallopedMicView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(0xFFFF0033);
        mRingPaint.setStyle(Paint.Style.STROKE);
        mRingPaint.setStrokeWidth(4f);
        mRingPaint.setColor(0x44FF0033);
    }

    public void setBadgeColor(int color) {
        mPaint.setColor(color);
        mRingPaint.setColor(Color.argb(68, Color.red(color), Color.green(color), Color.blue(color)));
        invalidate();
    }

    public void setAmplitude(float amp) {
        mAmplitude = Math.max(0.05f, Math.min(1f, amp));
    }

    public void setListening(boolean active) {
        if (mAnimating == active) {
            return;
        }
        mAnimating = active;
        if (active) {
            mSpinner = ValueAnimator.ofFloat(0f, 1f);
            mSpinner.setDuration(4200);
            mSpinner.setRepeatCount(ValueAnimator.INFINITE);
            mSpinner.setInterpolator(new LinearInterpolator());
            mSpinner.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                mRotationDeg = f * 360f;
                mWavePhase = f * (float) (Math.PI * 4.0);
                mPulse = 1f + (float) Math.sin(mWavePhase) * (0.04f + 0.07f * mAmplitude);
                invalidate();
            });
            mSpinner.start();
        } else {
            if (mSpinner != null) {
                mSpinner.cancel();
                mSpinner = null;
            }
            animate().scaleX(1f).scaleY(1f).setDuration(220).start();
            mPulse = 1f;
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (mSpinner != null) {
            mSpinner.cancel();
            mSpinner = null;
        }
        mAnimating = false;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() * 0.5f;
        float cy = getHeight() * 0.5f;
        float baseR = Math.min(cx, cy) * 0.78f * mPulse;

        // Soft pulsing outer halo ring while listening
        if (mAnimating) {
            float haloR = baseR * (1.10f + 0.09f * mAmplitude);
            canvas.drawCircle(cx, cy, haloR, mRingPaint);
        }

        // Build 12-petal scalloped cookie path
        mPath.reset();
        int steps = 144;
        float depth = mAnimating ? (0.085f + 0.02f * mAmplitude) : 0.075f;
        for (int i = 0; i <= steps; i++) {
            double theta = (2.0 * Math.PI * i) / steps;
            double wobble = Math.cos(PETALS * theta);
            float r = baseR * (float) (1.0 - depth * (1.0 - wobble));
            float x = cx + (float) Math.cos(theta) * r;
            float y = cy + (float) Math.sin(theta) * r;
            if (i == 0) {
                mPath.moveTo(x, y);
            } else {
                mPath.lineTo(x, y);
            }
        }
        mPath.close();

        canvas.save();
        canvas.rotate(mRotationDeg, cx, cy);
        canvas.drawPath(mPath, mPaint);
        canvas.restore();
    }
}
