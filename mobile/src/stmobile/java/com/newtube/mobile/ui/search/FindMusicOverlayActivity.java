package com.newtube.mobile.ui.search;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.newtube.mobile.ui.recognition.RecognizeMusicActivity;

/**
 * Forwarding wrapper kept for existing shortcuts/widgets: redirects immediately to
 * Flow-style {@link RecognizeMusicActivity} with auto-start enabled.
 */
public class FindMusicOverlayActivity extends AppCompatActivity {
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startActivity(new Intent(this, RecognizeMusicActivity.class)
                .putExtra(RecognizeMusicActivity.EXTRA_AUTO_START, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
        overridePendingTransition(0, 0);
    }
}
