package com.newtube.mobile.ui.recognition;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

/**
 * Transparent trampoline launched by the Find Music home-screen widget.
 * Ensures Microphone + Overlay permission, asks for optional Internal Audio capture consent
 * (Android 10+), and starts {@link DynamicIslandMusicService} with automatic Mic fallback.
 */
public class DynamicIslandLaunchActivity extends Activity {
    public static final String EXTRA_REQUEST_INTERNAL = "request_internal";
    private static final int REQ_MIC = 9101;
    private static final int REQ_OVERLAY = 9102;
    private static final int REQ_PROJECTION = 9103;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        continueFlow();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        continueFlow();
    }

    private void continueFlow() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[] {Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Enable Display over other apps for Dynamic Island", Toast.LENGTH_LONG).show();
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(intent, REQ_OVERLAY);
            return;
        }
        boolean wantInternal = getIntent() != null && getIntent().getBooleanExtra(EXTRA_REQUEST_INTERNAL, false);
        if (wantInternal && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaProjectionManager mgr =
                    (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            if (mgr != null) {
                try {
                    startActivityForResult(mgr.createScreenCaptureIntent(), REQ_PROJECTION);
                    return;
                } catch (Throwable ignored) {
                    // Fall back directly to microphone mode below.
                }
            }
        }
        launchService(0, null);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                continueFlow();
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                continueFlow();
            } else {
                launchService(0, null);
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                // User declined overlay: open standard in-app recognizer instead.
                startActivity(new Intent(this, RecognizeMusicActivity.class)
                        .putExtra(RecognizeMusicActivity.EXTRA_AUTO_START, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();
                overridePendingTransition(0, 0);
                return;
            }
            continueFlow();
        } else if (requestCode == REQ_PROJECTION) {
            if (resultCode == RESULT_OK && data != null) {
                launchService(resultCode, data);
            } else {
                // User skipped internal capture popup: seamlessly launch Mic mode Dynamic Island.
                launchService(0, null);
            }
        }
    }

    private void launchService(int projectionCode, @Nullable Intent projectionData) {
        overridePendingTransition(0, 0);
        Intent svc = new Intent(this, DynamicIslandMusicService.class)
                .setAction(DynamicIslandMusicService.ACTION_START);
        if (getIntent() != null && getIntent().getSourceBounds() != null) {
            svc.putExtra(DynamicIslandMusicService.EXTRA_SOURCE_BOUNDS, getIntent().getSourceBounds());
        }
        if (projectionCode != 0 && projectionData != null) {
            svc.putExtra(DynamicIslandMusicService.EXTRA_PROJECTION_CODE, projectionCode);
            svc.putExtra(DynamicIslandMusicService.EXTRA_PROJECTION_DATA, projectionData);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(this, svc);
        } else {
            startService(svc);
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
