package com.newtube.mobile.ui.recognition;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import com.newtube.mobile.ui.common.SpringPress;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Floating iOS-style Dynamic Island music finder service with real translucent glass,
 * crisp vector icons, smooth widget-to-top spring rise animation, direct play without
 * opening Search, and Internal Audio Capture + automatic Microphone fallback.
 */
public class DynamicIslandMusicService extends Service {
    public static final String ACTION_START = "com.newtube.mobile.island.START";
    public static final String ACTION_STOP = "com.newtube.mobile.island.STOP";
    public static final String EXTRA_PROJECTION_CODE = "projection_code";
    public static final String EXTRA_PROJECTION_DATA = "projection_data";
    public static final String EXTRA_SOURCE_BOUNDS = "source_bounds";

    private static final String CHANNEL_ID = "asartube_island_finder";
    private static final int NOTIFICATION_ID = 4721;
    private static final int SAMPLE_RATE = 16_000;
    private static final int CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO;
    private static final int AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT;
    private static final long CHUNK_MS = 4_800L;
    private static final int MAX_ATTEMPTS = 6;
    private static final int SILENT_PEAK_THRESHOLD = 45;

    private final Handler mMain = new Handler(Looper.getMainLooper());
    private final AtomicBoolean mRunning = new AtomicBoolean(false);
    @Nullable private WindowManager mWindowManager;
    @Nullable private FrameLayout mRoot;
    @Nullable private LinearLayout mPill;
    @Nullable private View[] mEqBars;
    @Nullable private LinearLayout mModeBtn;
    @Nullable private ImageView mModeIcon;
    @Nullable private TextView mModeLabel;
    @Nullable private TextView mStatusText;
    @Nullable private LinearLayout mResultContainer;
    @Nullable private LinearLayout mListenRow;
    @Nullable private ImageView mArtView;
    @Nullable private TextView mResultTitle;
    @Nullable private TextView mResultArtist;
    @Nullable private LinearLayout mPlayBtn;
    @Nullable private ImageView mPlayIcon;
    @Nullable private TextView mPlayLabel;
    @Nullable private ProgressBar mPlaySpinner;
    @Nullable private MediaProjection mProjection;
    @Nullable private Thread mWorker;
    @Nullable private ShazamClient.Result mCurrentResult;
    @Nullable private Rect mSourceBounds;
    private int mProjectionCode;
    @Nullable private Intent mProjectionData;
    private boolean mHasProjection;
    private boolean mAnimRunning;
    private boolean mLaunchingPlay;

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            dismissAndStop();
            return START_NOT_STICKY;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null) {
            mProjectionCode = intent.getIntExtra(EXTRA_PROJECTION_CODE, 0);
            mProjectionData = intent.getParcelableExtra(EXTRA_PROJECTION_DATA);
            Rect bounds = intent.getParcelableExtra(EXTRA_SOURCE_BOUNDS);
            if (bounds != null) {
                mSourceBounds = bounds;
            }
        }
        mHasProjection = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && mProjectionCode != 0 && mProjectionData != null;

        startAsForeground(mHasProjection);

        if (mHasProjection && mProjection == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                MediaProjectionManager mgr =
                        (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
                if (mgr != null) {
                    mProjection = mgr.getMediaProjection(mProjectionCode, mProjectionData);
                    if (mProjection != null) {
                        mProjection.registerCallback(new MediaProjection.Callback() {
                            @Override
                            public void onStop() {
                                mProjection = null;
                            }
                        }, mMain);
                    }
                }
            } catch (Throwable ignored) {
                mProjection = null;
            }
        }

        if (mRoot == null) {
            createOverlay();
        } else {
            showListeningState(mProjection != null ? "Internal" : "Mic", "Listening…");
        }
        startListeningLoop();
        return START_NOT_STICKY;
    }

    private void startAsForeground(boolean withProjection) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "AsarTube Music Finder", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(ch);
            }
        }
        Intent stopIntent = new Intent(this, DynamicIslandMusicService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(
                this, 0, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_music_note)
                .setContentTitle("AsarTube Dynamic Island")
                .setContentText(withProjection ? "Listening (Internal audio + Mic)" : "Listening (Microphone)")
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(0, "Stop", stopPi)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            int type = 0;
            if (withProjection) {
                type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
            }
            if (hasMicPermission()) {
                type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            }
            if (type == 0) {
                stopSelf();
                return;
            }
            startForeground(NOTIFICATION_ID, n, type);
        } else {
            startForeground(NOTIFICATION_ID, n);
        }
    }

    private boolean hasMicPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void createOverlay() {
        mWindowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (mWindowManager == null) {
            stopSelf();
            return;
        }

        int overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        int statusBar = 0;
        int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (resId > 0) {
            statusBar = getResources().getDimensionPixelSize(resId);
        }
        int targetY = Math.max(dp(8), statusBar + dp(6));

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = targetY;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lp.setBlurBehindRadius(dp(20));
            } catch (Throwable ignored) {
            }
        }

        mRoot = new FrameLayout(this);
        mRoot.setClipChildren(false);
        mRoot.setClipToPadding(false);

        mPill = new LinearLayout(this);
        mPill.setOrientation(LinearLayout.VERTICAL);
        mPill.setGravity(Gravity.CENTER_HORIZONTAL);
        mPill.setPadding(dp(14), dp(9), dp(12), dp(9));
        mPill.setElevation(dp(14));
        applyGlassBackground(false);

        // Compact listening row (iOS Dynamic Island pill)
        mListenRow = new LinearLayout(this);
        mListenRow.setOrientation(LinearLayout.HORIZONTAL);
        mListenRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout eqContainer = new LinearLayout(this);
        eqContainer.setOrientation(LinearLayout.HORIZONTAL);
        eqContainer.setGravity(Gravity.CENTER_VERTICAL);
        mEqBars = new View[3];
        for (int i = 0; i < 3; i++) {
            View bar = new View(this);
            GradientDrawable bd = new GradientDrawable();
            bd.setColor(0xFFFF3B5C);
            bd.setCornerRadius(dp(2));
            bar.setBackground(bd);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(3), dp(12 + (i == 1 ? 5 : 0)));
            blp.setMargins(dp(1.5f), 0, dp(1.5f), 0);
            eqContainer.addView(bar, blp);
            mEqBars[i] = bar;
        }
        mListenRow.addView(eqContainer);

        mStatusText = new TextView(this);
        mStatusText.setText("Listening…");
        mStatusText.setTextColor(Color.WHITE);
        mStatusText.setTextSize(13f);
        mStatusText.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.setMarginStart(dp(10));
        mListenRow.addView(mStatusText, stLp);

        // Mode chip with crisp vector SVG icon (Mic or Headphones/Internal)
        mModeBtn = new LinearLayout(this);
        mModeBtn.setOrientation(LinearLayout.HORIZONTAL);
        mModeBtn.setGravity(Gravity.CENTER_VERTICAL);
        mModeBtn.setPadding(dp(8), dp(4), dp(8), dp(4));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(0x2EFFFFFF);
        badgeBg.setCornerRadius(dp(12));
        badgeBg.setStroke(dp(0.75f), 0x44FFFFFF);
        mModeBtn.setBackground(badgeBg);

        mModeIcon = new ImageView(this);
        mModeIcon.setImageResource(mProjection != null ? R.drawable.ic_player_headphones : R.drawable.ic_mobile_mic);
        mModeIcon.setColorFilter(Color.WHITE);
        mModeBtn.addView(mModeIcon, new LinearLayout.LayoutParams(dp(12), dp(12)));

        mModeLabel = new TextView(this);
        mModeLabel.setText(mProjection != null ? "Internal" : "Mic");
        mModeLabel.setTextColor(0xFFEAEAF0);
        mModeLabel.setTextSize(10.5f);
        mModeLabel.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams mlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlLp.setMarginStart(dp(4));
        mModeBtn.addView(mModeLabel, mlLp);

        mModeBtn.setOnClickListener(v -> {
            if (mProjection == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent req = new Intent(this, DynamicIslandLaunchActivity.class)
                        .putExtra(DynamicIslandLaunchActivity.EXTRA_REQUEST_INTERNAL, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(req);
            }
        });
        SpringPress.attach(mModeBtn);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.setMarginStart(dp(9));
        mListenRow.addView(mModeBtn, badgeLp);

        View closeMini = makeIconCircle(R.drawable.ic_sheet_close, dp(24), dp(5), 0x26FFFFFF, v -> dismissAndStop());
        LinearLayout.LayoutParams closeMiniLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        closeMiniLp.setMarginStart(dp(8));
        mListenRow.addView(closeMini, closeMiniLp);

        mPill.addView(mListenRow);

        // Expanded result card (iOS Dynamic Island pop-up)
        mResultContainer = new LinearLayout(this);
        mResultContainer.setOrientation(LinearLayout.VERTICAL);
        mResultContainer.setVisibility(View.GONE);
        int cardWidth = Math.min(dp(344), getResources().getDisplayMetrics().widthPixels - dp(24));
        LinearLayout.LayoutParams rcLp = new LinearLayout.LayoutParams(cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        mPill.addView(mResultContainer, rcLp);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        mArtView = new ImageView(this);
        mArtView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable artBg = new GradientDrawable();
        artBg.setColor(0xFF23232A);
        artBg.setCornerRadius(dp(14));
        mArtView.setBackground(artBg);
        topRow.addView(mArtView, new LinearLayout.LayoutParams(dp(52), dp(52)));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.setMarginStart(dp(12));
        tcLp.setMarginEnd(dp(8));

        mResultTitle = new TextView(this);
        mResultTitle.setTextColor(Color.WHITE);
        mResultTitle.setTextSize(15f);
        mResultTitle.setTypeface(Typeface.DEFAULT_BOLD);
        mResultTitle.setSingleLine(true);
        mResultTitle.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(mResultTitle);

        mResultArtist = new TextView(this);
        mResultArtist.setTextColor(0xFFC8C8D4);
        mResultArtist.setTextSize(12.5f);
        mResultArtist.setSingleLine(true);
        mResultArtist.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(mResultArtist);
        topRow.addView(textCol, tcLp);

        View closeExpanded = makeIconCircle(R.drawable.ic_sheet_close, dp(28), dp(6), 0x2AFFFFFF, v -> dismissAndStop());
        topRow.addView(closeExpanded, new LinearLayout.LayoutParams(dp(28), dp(28)));
        mResultContainer.addView(topRow);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(12);

        // Direct Play pill button with SVG play icon + loading spinner
        mPlayBtn = new LinearLayout(this);
        mPlayBtn.setOrientation(LinearLayout.HORIZONTAL);
        mPlayBtn.setGravity(Gravity.CENTER);
        mPlayBtn.setPadding(dp(16), dp(9), dp(16), dp(9));
        GradientDrawable playBg = new GradientDrawable();
        playBg.setColor(Color.WHITE);
        playBg.setCornerRadius(dp(22));
        mPlayBtn.setBackground(playBg);

        mPlayIcon = new ImageView(this);
        mPlayIcon.setImageResource(R.drawable.ic_meetune_play);
        mPlayIcon.setColorFilter(Color.BLACK);
        mPlayBtn.addView(mPlayIcon, new LinearLayout.LayoutParams(dp(16), dp(16)));

        mPlaySpinner = new ProgressBar(this);
        mPlaySpinner.setVisibility(View.GONE);
        mPlaySpinner.getIndeterminateDrawable().setColorFilter(Color.BLACK, android.graphics.PorterDuff.Mode.SRC_IN);
        mPlayBtn.addView(mPlaySpinner, new LinearLayout.LayoutParams(dp(16), dp(16)));

        mPlayLabel = new TextView(this);
        mPlayLabel.setText("Play now");
        mPlayLabel.setTextColor(Color.BLACK);
        mPlayLabel.setTextSize(13.5f);
        mPlayLabel.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams plLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plLp.setMarginStart(dp(7));
        mPlayBtn.addView(mPlayLabel, plLp);

        mPlayBtn.setOnClickListener(v -> playFoundSongDirectly());
        SpringPress.attach(mPlayBtn);
        actions.addView(mPlayBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Crisp circular SVG Retry button
        View retryBtn = makeIconCircle(R.drawable.ic_menu_refresh, dp(38), dp(9), 0x2EFFFFFF, v -> {
            mLaunchingPlay = false;
            showListeningState(mProjection != null ? "Internal" : "Mic", "Listening…");
            startListeningLoop();
        });
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        retryLp.setMarginStart(dp(10));
        actions.addView(retryBtn, retryLp);
        mResultContainer.addView(actions, actLp);

        mRoot.addView(mPill);
        mWindowManager.addView(mRoot, lp);

        // Smooth widget-to-top Dynamic Island rise animation (no harsh flash/crash feel!)
        int screenH = getResources().getDisplayMetrics().heightPixels;
        float startY = mSourceBounds != null
                ? Math.max(0f, mSourceBounds.centerY() - targetY - dp(24))
                : Math.min(screenH * 0.45f, dp(320));
        mPill.setTranslationY(startY);
        mPill.setScaleX(0.38f);
        mPill.setScaleY(0.72f);
        mPill.setAlpha(0.25f);

        SpringAnimation riseY = new SpringAnimation(mPill, SpringAnimation.TRANSLATION_Y, 0f);
        riseY.getSpring().setStiffness(300f).setDampingRatio(0.74f);
        riseY.start();

        SpringAnimation sx = new SpringAnimation(mPill, SpringAnimation.SCALE_X, 1f);
        sx.getSpring().setStiffness(360f).setDampingRatio(0.7f);
        sx.start();

        SpringAnimation sy = new SpringAnimation(mPill, SpringAnimation.SCALE_Y, 1f);
        sy.getSpring().setStiffness(360f).setDampingRatio(0.7f);
        sy.start();

        mPill.animate().alpha(1f).setDuration(190).setInterpolator(new DecelerateInterpolator()).start();
        startEqAnimation();
    }

    private View makeIconCircle(int iconRes, int sizePx, int padPx, int bgColor, View.OnClickListener click) {
        ImageView btn = new ImageView(this);
        btn.setImageResource(iconRes);
        btn.setColorFilter(Color.WHITE);
        btn.setPadding(padPx, padPx, padPx, padPx);
        btn.setScaleType(ImageView.ScaleType.FIT_CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(dp(0.75f), 0x33FFFFFF);
        btn.setBackground(bg);
        btn.setOnClickListener(click);
        SpringPress.attach(btn);
        return btn;
    }

    /** Multi-layer translucent frosted glass pill with specular top highlight sheen. */
    private void applyGlassBackground(boolean found) {
        if (mPill == null) return;
        float radius = dp(found ? 28 : 24);
        GradientDrawable base = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0xD81A1A22, 0xCC0D0D12});
        base.setCornerRadius(radius);
        base.setStroke(dp(1), found ? 0xAAFF3B5C : 0x55FFFFFF);

        GradientDrawable sheen = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x2BFFFFFF, 0x05FFFFFF, Color.TRANSPARENT});
        sheen.setCornerRadius(radius);

        LayerDrawable glass = new LayerDrawable(new android.graphics.drawable.Drawable[] {base, sheen});
        mPill.setBackground(glass);
    }

    private void startEqAnimation() {
        if (mAnimRunning || mEqBars == null) return;
        mAnimRunning = true;
        final Runnable tick = new Runnable() {
            int step = 0;
            @Override
            public void run() {
                if (!mAnimRunning || mEqBars == null) return;
                for (int i = 0; i < mEqBars.length; i++) {
                    float scale = 0.35f + 0.75f * Math.abs((float) Math.sin((step + i * 1.4) * 0.65));
                    mEqBars[i].animate().scaleY(scale).setDuration(140).start();
                }
                step++;
                mMain.postDelayed(this, 150);
            }
        };
        mMain.post(tick);
    }

    private void showListeningState(String modeLabel, String message) {
        mMain.post(() -> {
            if (mPill == null || mListenRow == null || mResultContainer == null) return;
            applyGlassBackground(false);
            mPill.setPadding(dp(14), dp(9), dp(12), dp(9));
            mResultContainer.setVisibility(View.GONE);
            mListenRow.setVisibility(View.VISIBLE);
            boolean isInternal = "Internal".equals(modeLabel);
            if (mModeIcon != null) {
                mModeIcon.setImageResource(isInternal ? R.drawable.ic_player_headphones : R.drawable.ic_mobile_mic);
            }
            if (mModeLabel != null) {
                mModeLabel.setText(isInternal ? "Internal" : "Mic");
            }
            if (mStatusText != null) {
                mStatusText.setText(message);
            }
            startEqAnimation();
        });
    }

    private void showFoundResult(@NonNull ShazamClient.Result result) {
        mCurrentResult = result;
        mLaunchingPlay = false;
        RecognitionHistoryStore.add(this, result);
        mMain.post(() -> {
            if (mPill == null || mListenRow == null || mResultContainer == null) return;
            mAnimRunning = false;
            applyGlassBackground(true);
            mPill.setPadding(dp(13), dp(13), dp(13), dp(13));
            mListenRow.setVisibility(View.GONE);
            mResultContainer.setVisibility(View.VISIBLE);
            if (mPlayIcon != null) mPlayIcon.setVisibility(View.VISIBLE);
            if (mPlaySpinner != null) mPlaySpinner.setVisibility(View.GONE);
            if (mPlayLabel != null) mPlayLabel.setText("Play now");
            if (mResultTitle != null) mResultTitle.setText(result.title);
            if (mResultArtist != null) mResultArtist.setText(result.artist);
            if (mArtView != null && result.coverArtUrl != null) {
                Glide.with(getApplicationContext())
                        .load(result.coverArtUrl)
                        .transform(new RoundedCorners(dp(14)))
                        .into(mArtView);
            }
            mPill.setScaleX(0.86f);
            mPill.setScaleY(0.86f);
            SpringPress.animateScale(mPill, 1f, 380f, 0.64f);
        });
    }

    /** Directly search & play the matched song in AsarTube without opening the Search screen. */
    private void playFoundSongDirectly() {
        ShazamClient.Result res = mCurrentResult;
        if (res == null || mLaunchingPlay) {
            return;
        }
        mLaunchingPlay = true;
        if (mPlayIcon != null) mPlayIcon.setVisibility(View.GONE);
        if (mPlaySpinner != null) mPlaySpinner.setVisibility(View.VISIBLE);
        if (mPlayLabel != null) mPlayLabel.setText("Playing…");

        String query = res.title + (res.artist != null && !res.artist.isEmpty() ? " " + res.artist : "");
        ContentService content = YouTubeServiceManager.instance().getContentService();
        if (content == null) {
            fallbackSearch(query);
            return;
        }
        Video[] best = {null};
        RxHelper.execute(content.getSearchObserve(query),
                groups -> {
                    if (best[0] != null || groups == null) return;
                    for (MediaGroup group : groups) {
                        if (group == null) continue;
                        List<Video> videos = VideoGroup.from(group).getVideos();
                        if (videos == null) continue;
                        for (Video v : videos) {
                            if (v != null && v.hasVideo()) {
                                best[0] = v;
                                return;
                            }
                        }
                    }
                },
                error -> mMain.post(() -> fallbackSearch(query)),
                () -> mMain.post(() -> {
                    if (best[0] != null) {
                        try {
                            PlaybackPresenter.instance(getApplicationContext()).openVideo(best[0]);
                            dismissAndStop();
                            return;
                        } catch (Throwable ignored) {
                        }
                    }
                    fallbackSearch(query);
                }));
    }

    private void fallbackSearch(String query) {
        try {
            SearchPresenter.instance(getApplicationContext()).startSearch(query);
        } catch (Throwable ignored) {
            Intent fallback = new Intent(this, RecognizeMusicActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(fallback);
        }
        dismissAndStop();
    }

    private void dismissAndStop() {
        mRunning.set(false);
        mAnimRunning = false;
        if (mPill != null && mRoot != null && mWindowManager != null) {
            mPill.animate()
                    .scaleX(0.65f)
                    .scaleY(0.65f)
                    .alpha(0f)
                    .translationY(-dp(24))
                    .setDuration(170)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(this::stopSelf)
                    .start();
        } else {
            stopSelf();
        }
    }

    private void startListeningLoop() {
        if (mRunning.getAndSet(true)) {
            return;
        }
        mWorker = new Thread(() -> {
            boolean useInternal = mProjection != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
            try {
                for (int attempt = 1; attempt <= MAX_ATTEMPTS && mRunning.get(); attempt++) {
                    String mode = useInternal ? "Internal" : "Mic";
                    showListeningState(mode, attempt == 1 ? "Listening…" : "Still listening…");

                    int[] peakOut = {0};
                    byte[] pcm = useInternal ? recordInternalAudio(peakOut) : recordMicAudio(peakOut);

                    if (!mRunning.get()) break;

                    if (useInternal && (pcm == null || peakOut[0] < SILENT_PEAK_THRESHOLD) && hasMicPermission()) {
                        useInternal = false;
                        showListeningState("Mic", "Switched to Mic…");
                        pcm = recordMicAudio(peakOut);
                    }

                    if (pcm == null || pcm.length < SAMPLE_RATE * 2) {
                        continue;
                    }
                    showListeningState(useInternal ? "Internal" : "Mic", "Identifying…");
                    String sig = ShazamSignatureGenerator.fromPcm16(pcm);
                    if (sig == null || sig.isEmpty()) {
                        continue;
                    }
                    ShazamClient.Result found = ShazamClient.recognize(sig, CHUNK_MS);
                    if (found != null) {
                        mRunning.set(false);
                        showFoundResult(found);
                        return;
                    }
                }
                if (mRunning.get()) {
                    mRunning.set(false);
                    mMain.post(() -> {
                        if (mStatusText != null) {
                            mStatusText.setText("No match — tap ×");
                        }
                        mAnimRunning = false;
                    });
                }
            } catch (Throwable ignored) {
                mRunning.set(false);
                mMain.post(() -> {
                    if (mStatusText != null) {
                        mStatusText.setText("Couldn't listen");
                    }
                    mAnimRunning = false;
                });
            }
        }, "DynamicIslandMusicWorker");
        mWorker.start();
    }

    @SuppressLint("MissingPermission")
    @Nullable
    private byte[] recordInternalAudio(int[] peakOut) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || mProjection == null) {
            return null;
        }
        AudioRecord record = null;
        try {
            AudioPlaybackCaptureConfiguration config =
                    new AudioPlaybackCaptureConfiguration.Builder(mProjection)
                            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                            .addMatchingUsage(AudioAttributes.USAGE_GAME)
                            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                            .build();
            int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT);
            int bufSize = Math.max(minBuf * 2, 8192);
            record = new AudioRecord.Builder()
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AUDIO_FORMAT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(CHANNEL_CONFIG)
                            .build())
                    .setAudioPlaybackCaptureConfig(config)
                    .setBufferSizeInBytes(bufSize)
                    .build();
            return readChunk(record, bufSize, peakOut);
        } catch (Throwable ignored) {
            return null;
        } finally {
            safeRelease(record);
        }
    }

    @SuppressLint("MissingPermission")
    @Nullable
    private byte[] recordMicAudio(int[] peakOut) {
        if (!hasMicPermission()) {
            return null;
        }
        AudioRecord record = null;
        try {
            int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT);
            int bufSize = Math.max(minBuf * 2, 8192);
            record = new AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT, bufSize);
            return readChunk(record, bufSize, peakOut);
        } catch (Throwable ignored) {
            return null;
        } finally {
            safeRelease(record);
        }
    }

    @Nullable
    private byte[] readChunk(AudioRecord record, int bufSize, int[] peakOut) {
        if (record.getState() != AudioRecord.STATE_INITIALIZED) {
            return null;
        }
        record.startRecording();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[Math.min(bufSize, 4096)];
        long endAt = System.currentTimeMillis() + CHUNK_MS;
        int peak = 0;
        while (mRunning.get() && System.currentTimeMillis() < endAt) {
            int read = record.read(buffer, 0, buffer.length);
            if (read > 0) {
                out.write(buffer, 0, read);
                for (int i = 0; i + 1 < read; i += 2) {
                    int s = Math.abs((short) ((buffer[i] & 0xFF) | (buffer[i + 1] << 8)));
                    if (s > peak) peak = s;
                }
            }
        }
        peakOut[0] = peak;
        return out.toByteArray();
    }

    private static void safeRelease(@Nullable AudioRecord record) {
        if (record == null) return;
        try {
            record.stop();
        } catch (Throwable ignored) {
        }
        try {
            record.release();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onDestroy() {
        mRunning.set(false);
        mAnimRunning = false;
        mMain.removeCallbacksAndMessages(null);
        if (mWorker != null) {
            mWorker.interrupt();
            mWorker = null;
        }
        if (mProjection != null) {
            try {
                mProjection.stop();
            } catch (Throwable ignored) {
            }
            mProjection = null;
        }
        if (mRoot != null && mWindowManager != null) {
            try {
                mWindowManager.removeViewImmediate(mRoot);
            } catch (Throwable ignored) {
            }
            mRoot = null;
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
