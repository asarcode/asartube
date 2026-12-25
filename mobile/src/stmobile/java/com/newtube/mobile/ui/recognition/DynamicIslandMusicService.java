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
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.io.ByteArrayOutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Floating iOS-style Dynamic Island music finder service.
 * Captures internal app audio via MediaProjection + AudioPlaybackCapture (Android 10+)
 * and automatically falls back to Microphone if internal capture is unavailable, blocked, or silent.
 */
public class DynamicIslandMusicService extends Service {
    public static final String ACTION_START = "com.newtube.mobile.island.START";
    public static final String ACTION_STOP = "com.newtube.mobile.island.STOP";
    public static final String EXTRA_PROJECTION_CODE = "projection_code";
    public static final String EXTRA_PROJECTION_DATA = "projection_data";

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
    @Nullable private TextView mModeBadge;
    @Nullable private TextView mStatusText;
    @Nullable private LinearLayout mResultContainer;
    @Nullable private LinearLayout mListenRow;
    @Nullable private ImageView mArtView;
    @Nullable private TextView mResultTitle;
    @Nullable private TextView mResultArtist;
    @Nullable private TextView mPlayBtn;
    @Nullable private MediaProjection mProjection;
    @Nullable private Thread mWorker;
    @Nullable private ShazamClient.Result mCurrentResult;
    private int mProjectionCode;
    @Nullable private Intent mProjectionData;
    private boolean mHasProjection;
    private boolean mAnimRunning;

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null) {
            mProjectionCode = intent.getIntExtra(EXTRA_PROJECTION_CODE, 0);
            mProjectionData = intent.getParcelableExtra(EXTRA_PROJECTION_DATA);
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

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = Math.max(dp(8), statusBar + dp(4));

        mRoot = new FrameLayout(this);
        mPill = new LinearLayout(this);
        mPill.setOrientation(LinearLayout.VERTICAL);
        mPill.setGravity(Gravity.CENTER_HORIZONTAL);
        mPill.setPadding(dp(14), dp(9), dp(14), dp(9));
        mPill.setElevation(dp(12));
        applyPillBackground(false);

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
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(3), dp(12 + (i == 1 ? 4 : 0)));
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
        stLp.setMarginStart(dp(9));
        mListenRow.addView(mStatusText, stLp);

        mModeBadge = new TextView(this);
        mModeBadge.setText(mProjection != null ? "Internal" : "Mic · 🎧");
        mModeBadge.setTextColor(0xFFD0D0D8);
        mModeBadge.setTextSize(10f);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(0x28FFFFFF);
        badgeBg.setCornerRadius(dp(8));
        mModeBadge.setBackground(badgeBg);
        mModeBadge.setPadding(dp(7), dp(3), dp(7), dp(3));
        mModeBadge.setOnClickListener(v -> {
            if (mProjection == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent req = new Intent(this, DynamicIslandLaunchActivity.class)
                        .putExtra(DynamicIslandLaunchActivity.EXTRA_REQUEST_INTERNAL, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(req);
            }
        });
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.setMarginStart(dp(8));
        mListenRow.addView(mModeBadge, badgeLp);

        TextView closeMini = makeCloseButton();
        LinearLayout.LayoutParams closeMiniLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        closeMiniLp.setMarginStart(dp(10));
        mListenRow.addView(closeMini, closeMiniLp);

        mPill.addView(mListenRow);

        // Expanded result card (iOS Dynamic Island pop-up)
        mResultContainer = new LinearLayout(this);
        mResultContainer.setOrientation(LinearLayout.VERTICAL);
        mResultContainer.setVisibility(View.GONE);
        int cardWidth = Math.min(dp(340), getResources().getDisplayMetrics().widthPixels - dp(24));
        LinearLayout.LayoutParams rcLp = new LinearLayout.LayoutParams(cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        mPill.addView(mResultContainer, rcLp);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        mArtView = new ImageView(this);
        mArtView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable artBg = new GradientDrawable();
        artBg.setColor(0xFF23232A);
        artBg.setCornerRadius(dp(12));
        mArtView.setBackground(artBg);
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(dp(50), dp(50));
        topRow.addView(mArtView, artLp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.setMarginStart(dp(11));
        tcLp.setMarginEnd(dp(8));

        mResultTitle = new TextView(this);
        mResultTitle.setTextColor(Color.WHITE);
        mResultTitle.setTextSize(15f);
        mResultTitle.setTypeface(Typeface.DEFAULT_BOLD);
        mResultTitle.setSingleLine(true);
        mResultTitle.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(mResultTitle);

        mResultArtist = new TextView(this);
        mResultArtist.setTextColor(0xFFB8B8C2);
        mResultArtist.setTextSize(12.5f);
        mResultArtist.setSingleLine(true);
        mResultArtist.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(mResultArtist);
        topRow.addView(textCol, tcLp);

        TextView closeExpanded = makeCloseButton();
        LinearLayout.LayoutParams ceLp = new LinearLayout.LayoutParams(dp(26), dp(26));
        topRow.addView(closeExpanded, ceLp);
        mResultContainer.addView(topRow);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(10);

        mPlayBtn = new TextView(this);
        mPlayBtn.setText("▶  Play in AsarTube");
        mPlayBtn.setTextColor(Color.BLACK);
        mPlayBtn.setTextSize(13f);
        mPlayBtn.setTypeface(Typeface.DEFAULT_BOLD);
        mPlayBtn.setGravity(Gravity.CENTER);
        mPlayBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable playBg = new GradientDrawable();
        playBg.setColor(Color.WHITE);
        playBg.setCornerRadius(dp(20));
        mPlayBtn.setBackground(playBg);
        mPlayBtn.setOnClickListener(v -> playFoundSong());
        actions.addView(mPlayBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView retryBtn = new TextView(this);
        retryBtn.setText("Listen again");
        retryBtn.setTextColor(Color.WHITE);
        retryBtn.setTextSize(12f);
        retryBtn.setGravity(Gravity.CENTER);
        retryBtn.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable retryBg = new GradientDrawable();
        retryBg.setColor(0x2AFFFFFF);
        retryBg.setCornerRadius(dp(20));
        retryBtn.setBackground(retryBg);
        retryBtn.setOnClickListener(v -> {
            showListeningState(mProjection != null ? "Internal" : "Mic", "Listening…");
            startListeningLoop();
        });
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        retryLp.setMarginStart(dp(8));
        actions.addView(retryBtn, retryLp);
        mResultContainer.addView(actions, actLp);

        mRoot.addView(mPill);
        mPill.setScaleX(0.6f);
        mPill.setScaleY(0.6f);
        mPill.setAlpha(0f);
        mWindowManager.addView(mRoot, lp);
        mPill.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(260)
                .setInterpolator(new OvershootInterpolator(1.3f))
                .start();
        startEqAnimation();
    }

    private TextView makeCloseButton() {
        TextView btn = new TextView(this);
        btn.setText("×");
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(15f);
        btn.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x26FFFFFF);
        bg.setShape(GradientDrawable.OVAL);
        btn.setBackground(bg);
        btn.setOnClickListener(v -> stopSelf());
        return btn;
    }

    private void applyPillBackground(boolean found) {
        if (mPill == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF50B0B10);
        bg.setCornerRadius(dp(found ? 24 : 22));
        bg.setStroke(dp(1), found ? 0x99FF3B5C : 0x38FFFFFF);
        mPill.setBackground(bg);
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
            applyPillBackground(false);
            mPill.setPadding(dp(14), dp(9), dp(14), dp(9));
            mResultContainer.setVisibility(View.GONE);
            mListenRow.setVisibility(View.VISIBLE);
            if (mModeBadge != null) mModeBadge.setText("Internal".equals(modeLabel) ? "Internal" : "Mic · 🎧");
            if (mStatusText != null) mStatusText.setText(message);
            startEqAnimation();
        });
    }

    private void showFoundResult(@NonNull ShazamClient.Result result) {
        mCurrentResult = result;
        RecognitionHistoryStore.add(this, result);
        mMain.post(() -> {
            if (mPill == null || mListenRow == null || mResultContainer == null) return;
            mAnimRunning = false;
            applyPillBackground(true);
            mPill.setPadding(dp(12), dp(12), dp(12), dp(12));
            mListenRow.setVisibility(View.GONE);
            mResultContainer.setVisibility(View.VISIBLE);
            if (mResultTitle != null) mResultTitle.setText(result.title);
            if (mResultArtist != null) mResultArtist.setText(result.artist);
            if (mArtView != null && result.coverArtUrl != null) {
                Glide.with(getApplicationContext())
                        .load(result.coverArtUrl)
                        .transform(new RoundedCorners(dp(12)))
                        .into(mArtView);
            }
            mPill.setScaleX(0.92f);
            mPill.setScaleY(0.92f);
            mPill.animate().scaleX(1f).scaleY(1f)
                    .setDuration(240)
                    .setInterpolator(new OvershootInterpolator(1.2f))
                    .start();
        });
    }

    private void playFoundSong() {
        ShazamClient.Result res = mCurrentResult;
        if (res != null) {
            String query = res.title + (res.artist != null && !res.artist.isEmpty() ? " " + res.artist : "");
            try {
                SearchPresenter.instance(getApplicationContext()).startSearch(query);
            } catch (Throwable ignored) {
                Intent fallback = new Intent(this, RecognizeMusicActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(fallback);
            }
        }
        stopSelf();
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

                    // If internal capture returned silence/blocked and mic permission exists, auto-fallback to Mic.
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
                mRoot.animate().alpha(0f).setDuration(140)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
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
