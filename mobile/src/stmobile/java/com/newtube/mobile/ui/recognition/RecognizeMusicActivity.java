package com.newtube.mobile.ui.recognition;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.search.MobileSearchActivity;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Flow-style Recognize Music screen powered by the pure-Java Shazam fingerprinting engine.
 * Always displays the dynamic album-art colored Result Card first; only navigates to AsarTube
 * search when the user explicitly taps "Search in AsarTube".
 */
public class RecognizeMusicActivity extends AppCompatActivity {
    public static final String EXTRA_AUTO_START = "auto_start";

    private static final int SAMPLE_RATE = 16_000;
    private static final int CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO;
    private static final int AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT;
    private static final int REQUEST_MIC = 801;
    private static final int DEFAULT_CARD_COLOR = 0xFF1E1E22;

    private final Handler mMain = new Handler(Looper.getMainLooper());
    private final AtomicBoolean mRecording = new AtomicBoolean(false);
    @Nullable private Thread mWorker;
    @Nullable private ShazamClient.Result mCurrentResult;

    private View mListenContainer;
    private ScallopedMicView mScallop;
    private TextView mStatusTitle;
    private TextView mStatusSubtitle;

    private MaterialCardView mResultCard;
    private ImageView mResultArt;
    private TextView mResultTitle;
    private TextView mResultArtist;
    private TextView mResultAlbum;
    private MaterialButton mSearchBtn;
    private MaterialButton mRetryBtn;
    private MaterialButton mCloseBtn;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recognize_music);

        ImageButton back = findViewById(R.id.recognize_back);
        ImageButton history = findViewById(R.id.recognize_history);
        View micBtn = findViewById(R.id.recognize_mic_button);

        mListenContainer = findViewById(R.id.recognize_listen_container);
        mScallop = findViewById(R.id.recognize_scallop);
        mStatusTitle = findViewById(R.id.recognize_status_title);
        mStatusSubtitle = findViewById(R.id.recognize_status_subtitle);

        mResultCard = findViewById(R.id.recognize_result_card);
        mResultArt = findViewById(R.id.recognize_result_art);
        mResultTitle = findViewById(R.id.recognize_result_title);
        mResultArtist = findViewById(R.id.recognize_result_artist);
        mResultAlbum = findViewById(R.id.recognize_result_album);
        mSearchBtn = findViewById(R.id.recognize_btn_search);
        mRetryBtn = findViewById(R.id.recognize_btn_retry);
        mCloseBtn = findViewById(R.id.recognize_btn_close);

        back.setOnClickListener(v -> finish());
        mCloseBtn.setOnClickListener(v -> finish());
        history.setOnClickListener(v -> showHistoryDialog());

        micBtn.setOnClickListener(v -> {
            if (mRecording.get()) {
                stopListening();
                showIdleState();
            } else {
                ensureMicAndStart();
            }
        });

        mRetryBtn.setOnClickListener(v -> {
            hideResultCard();
            ensureMicAndStart();
        });

        mSearchBtn.setOnClickListener(v -> {
            if (mCurrentResult != null) {
                openSearch(mCurrentResult.title + " " + mCurrentResult.artist);
            }
        });

        micBtn.setScaleX(0.72f);
        micBtn.setScaleY(0.72f);
        micBtn.setAlpha(0f);
        micBtn.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(420)
                .setInterpolator(new OvershootInterpolator(1.45f))
                .start();

        if (getIntent().getBooleanExtra(EXTRA_AUTO_START, false)) {
            mMain.post(this::ensureMicAndStart);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent.getBooleanExtra(EXTRA_AUTO_START, false)) {
            hideResultCard();
            ensureMicAndStart();
        }
    }

    private void ensureMicAndStart() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening();
        } else {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MIC);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_MIC) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startListening();
            } else {
                Toast.makeText(this, R.string.mobile_search_hum_mic, Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showIdleState() {
        mScallop.setListening(false);
        mStatusTitle.setText(R.string.tap_to_recognize);
        mStatusSubtitle.setText(R.string.recognition_hold_near);
    }

    private void hideResultCard() {
        mResultCard.setVisibility(View.GONE);
        mListenContainer.setVisibility(View.VISIBLE);
        mListenContainer.setAlpha(1f);
        mListenContainer.setScaleX(1f);
        mListenContainer.setScaleY(1f);
        mCurrentResult = null;
    }

    private void stopListening() {
        mRecording.set(false);
        if (mWorker != null) {
            mWorker.interrupt();
            mWorker = null;
        }
    }

    @SuppressLint("MissingPermission")
    private void startListening() {
        stopListening();
        hideResultCard();
        mRecording.set(true);
        mScallop.setListening(true);
        mStatusTitle.setText(R.string.listening);
        mStatusSubtitle.setText(R.string.recognition_keep_playing);

        mWorker = new Thread(() -> {
            int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT);
            if (minBuf <= 0) {
                minBuf = SAMPLE_RATE;
            }
            int bufferSize = Math.max(minBuf, SAMPLE_RATE / 2);
            AudioRecord recorder = null;
            ByteArrayOutputStream pcmOut = new ByteArrayOutputStream();
            try {
                recorder = new AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        SAMPLE_RATE,
                        CHANNEL_CONFIG,
                        AUDIO_FORMAT,
                        bufferSize);
                if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                    postError(getString(R.string.recognition_error));
                    return;
                }
                recorder.startRecording();
                byte[] chunk = new byte[2048];
                long startMs = System.currentTimeMillis();
                long[] checkpointsMs = {3500L, 6500L, 9500L};
                int nextCheckpoint = 0;

                while (mRecording.get() && !Thread.currentThread().isInterrupted()) {
                    int read = recorder.read(chunk, 0, chunk.length);
                    if (read > 0) {
                        pcmOut.write(chunk, 0, read);
                        float amp = computeNormalizedAmplitude(chunk, read);
                        mMain.post(() -> mScallop.setAmplitude(amp));
                    }
                    long elapsed = System.currentTimeMillis() - startMs;
                    if (nextCheckpoint < checkpointsMs.length && elapsed >= checkpointsMs[nextCheckpoint]) {
                        nextCheckpoint++;
                        byte[] snapshot = pcmOut.toByteArray();
                        long snapDurMs = Math.max(1000L, (snapshot.length / 2L) * 1000L / SAMPLE_RATE);
                        ShazamClient.Result earlyMatch = tryIdentify(snapshot, snapDurMs);
                        if (earlyMatch != null) {
                            postMatch(earlyMatch);
                            return;
                        }
                    }
                    if (elapsed >= 12_000L) {
                        break;
                    }
                }

                if (!mRecording.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }
                mMain.post(() -> {
                    mStatusTitle.setText(R.string.processing);
                    mStatusSubtitle.setText(R.string.recognition_keep_playing);
                });

                byte[] finalPcm = pcmOut.toByteArray();
                long durationMs = Math.max(1000L, (finalPcm.length / 2L) * 1000L / SAMPLE_RATE);
                ShazamClient.Result match = tryIdentify(finalPcm, durationMs);
                if (match != null) {
                    postMatch(match);
                } else {
                    postNoMatch();
                }
            } catch (Exception e) {
                if (mRecording.get()) {
                    postError(getString(R.string.recognition_error));
                }
            } finally {
                mRecording.set(false);
                if (recorder != null) {
                    try {
                        if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                            recorder.stop();
                        }
                    } catch (Exception ignored) {
                    }
                    try {
                        recorder.release();
                    } catch (Exception ignored) {
                    }
                }
            }
        }, "asartube-recognize-music");
        mWorker.start();
    }

    @Nullable
    private ShazamClient.Result tryIdentify(byte[] pcm, long durationMs) {
        if (pcm == null || pcm.length < SAMPLE_RATE * 2) {
            return null;
        }
        try {
            byte[] normalized = normalizeIfQuiet(pcm);
            String sig = ShazamSignatureGenerator.fromPcm16(normalized);
            return ShazamClient.recognize(sig, durationMs);
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Gently boosts quiet PCM16 audio (distant speakers, soft naats/vocals) while leaving
     * normal/loud music untouched so fingerprint peaks reliably clear Shazam's threshold.
     */
    private static byte[] normalizeIfQuiet(byte[] pcm16) {
        int peak = 0;
        for (int i = 0; i + 1 < pcm16.length; i += 2) {
            short s = (short) ((pcm16[i] & 0xFF) | (pcm16[i + 1] << 8));
            int abs = Math.abs(s);
            if (abs > peak) peak = abs;
        }
        if (peak < 250 || peak >= 14000) {
            return pcm16;
        }
        float gain = Math.min(8.0f, 18000f / peak);
        byte[] out = new byte[pcm16.length];
        for (int i = 0; i + 1 < pcm16.length; i += 2) {
            short s = (short) ((pcm16[i] & 0xFF) | (pcm16[i + 1] << 8));
            int boosted = Math.round(s * gain);
            if (boosted > Short.MAX_VALUE) boosted = Short.MAX_VALUE;
            else if (boosted < Short.MIN_VALUE) boosted = Short.MIN_VALUE;
            out[i] = (byte) (boosted & 0xFF);
            out[i + 1] = (byte) ((boosted >>> 8) & 0xFF);
        }
        return out;
    }

    private void postMatch(@NonNull ShazamClient.Result result) {
        RecognitionHistoryStore.add(getApplicationContext(), result);
        mMain.post(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            mScallop.setListening(false);
            showResultCard(result);
        });
    }

    private void postNoMatch() {
        mMain.post(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            mScallop.setListening(false);
            mStatusTitle.setText(R.string.no_match_found);
            mStatusSubtitle.setText(R.string.recognition_no_match_hint);
        });
    }

    private void postError(@NonNull String message) {
        mMain.post(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            mScallop.setListening(false);
            mStatusTitle.setText(message);
            mStatusSubtitle.setText(R.string.tap_to_recognize);
        });
    }

    private void showResultCard(@NonNull ShazamClient.Result result) {
        mCurrentResult = result;
        mResultTitle.setText(result.title);
        mResultArtist.setText(result.artist);
        if (result.album != null && !result.album.trim().isEmpty()) {
            mResultAlbum.setText(result.album.trim());
            mResultAlbum.setVisibility(View.VISIBLE);
        } else {
            mResultAlbum.setVisibility(View.GONE);
        }

        // Reset tint first, then extract vibrant dominant color once cover art loads
        applyCardPalette(DEFAULT_CARD_COLOR);
        mResultArt.setImageResource(R.drawable.ic_flow_logo_black);

        if (result.coverArtUrl != null && !result.coverArtUrl.isEmpty()) {
            Glide.with(this)
                    .asBitmap()
                    .load(result.coverArtUrl)
                    .into(new CustomTarget<Bitmap>() {
                        @Override
                        public void onResourceReady(@NonNull Bitmap bmp, @Nullable Transition<? super Bitmap> t) {
                            if (isFinishing() || isDestroyed()) return;
                            mResultArt.setImageBitmap(bmp);
                            applyCardPalette(extractDominantColor(bmp));
                        }

                        @Override
                        public void onLoadCleared(@Nullable Drawable placeholder) {
                        }
                    });
        }

        // Smooth scale+fade reveal of the Result Card
        mListenContainer.setVisibility(View.GONE);
        mResultCard.setAlpha(0f);
        mResultCard.setScaleX(0.90f);
        mResultCard.setScaleY(0.90f);
        mResultCard.setVisibility(View.VISIBLE);
        mResultCard.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(320)
                .setInterpolator(new DecelerateInterpolator(2f))
                .start();
    }

    private void applyCardPalette(int bgColor) {
        // Darken overly bright colors slightly so card stays rich and AMOLED-friendly
        float[] hsv = new float[3];
        Color.colorToHSV(bgColor, hsv);
        hsv[2] = Math.min(hsv[2], 0.52f);
        int cardBg = Color.HSVToColor(hsv);

        mResultCard.setCardBackgroundColor(cardBg);
        double lum = (0.299 * Color.red(cardBg) + 0.587 * Color.green(cardBg) + 0.114 * Color.blue(cardBg)) / 255.0;
        boolean lightText = lum < 0.62;
        int primaryText = lightText ? 0xFFFFFFFF : 0xFF111111;
        int secondaryText = lightText ? 0xD9FFFFFF : 0xCC111111;
        int tertiaryText = lightText ? 0xA6FFFFFF : 0x99111111;
        int btnBg = lightText ? 0xFFFFFFFF : 0xFF111111;
        int btnFg = lightText ? 0xFF111111 : 0xFFFFFFFF;

        mResultTitle.setTextColor(primaryText);
        mResultArtist.setTextColor(secondaryText);
        mResultAlbum.setTextColor(tertiaryText);
        mSearchBtn.setBackgroundTintList(ColorStateList.valueOf(btnBg));
        mSearchBtn.setTextColor(btnFg);
        mSearchBtn.setIconTint(ColorStateList.valueOf(btnFg));
        mRetryBtn.setTextColor(primaryText);
        mCloseBtn.setTextColor(secondaryText);
    }

    private static int extractDominantColor(@NonNull Bitmap source) {
        Bitmap scaled = Bitmap.createScaledBitmap(source, 24, 24, true);
        int rSum = 0, gSum = 0, bSum = 0, count = 0;
        int rAll = 0, gAll = 0, bAll = 0, allCount = 0;
        float[] hsv = new float[3];
        for (int y = 0; y < scaled.getHeight(); y++) {
            for (int x = 0; x < scaled.getWidth(); x++) {
                int p = scaled.getPixel(x, y);
                int r = Color.red(p), g = Color.green(p), b = Color.blue(p);
                rAll += r; gAll += g; bAll += b; allCount++;
                Color.RGBToHSV(r, g, b, hsv);
                if (hsv[1] > 0.25f && hsv[2] > 0.18f && hsv[2] < 0.92f) {
                    rSum += r; gSum += g; bSum += b; count++;
                }
            }
        }
        if (scaled != source) {
            scaled.recycle();
        }
        if (count > 8) {
            return Color.rgb(rSum / count, gSum / count, bSum / count);
        }
        if (allCount > 0) {
            return Color.rgb(rAll / allCount, gAll / allCount, bAll / allCount);
        }
        return DEFAULT_CARD_COLOR;
    }

    private static float computeNormalizedAmplitude(byte[] pcm16, int len) {
        long sum = 0;
        int samples = len / 2;
        for (int i = 0; i + 1 < len; i += 2) {
            short s = (short) ((pcm16[i] & 0xFF) | (pcm16[i + 1] << 8));
            sum += Math.abs(s);
        }
        if (samples == 0) return 0.06f;
        float avg = (float) sum / samples;
        return Math.min(1f, Math.max(0.06f, avg / 6500f));
    }

    private void showHistoryDialog() {
        List<RecognitionHistoryStore.Entry> entries = RecognitionHistoryStore.list(this);
        if (entries.isEmpty()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.recognition_history)
                    .setMessage(R.string.recognition_history_empty)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }
        CharSequence[] items = new CharSequence[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            RecognitionHistoryStore.Entry e = entries.get(i);
            items[i] = e.artist.isEmpty() ? e.title : e.title + " — " + e.artist;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.recognition_history)
                .setItems(items, (d, which) -> {
                    RecognitionHistoryStore.Entry e = entries.get(which);
                    openSearch(e.title + " " + e.artist);
                })
                .setNeutralButton(R.string.recognition_clear_history, (d, w) ->
                        new MaterialAlertDialogBuilder(this)
                                .setTitle(R.string.recognition_clear_history)
                                .setMessage(R.string.recognition_clear_history_body)
                                .setPositiveButton(android.R.string.ok, (d2, w2) -> RecognitionHistoryStore.clear(this))
                                .setNegativeButton(android.R.string.cancel, null)
                                .show())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void openSearch(@NonNull String query) {
        Intent openSearch = new Intent(this, MobileSearchActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(openSearch);
        SearchPresenter.instance(this).startSearch(query.trim());
        finish();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, R.anim.recognize_close_exit);
    }

    @Override
    protected void onDestroy() {
        stopListening();
        mMain.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
