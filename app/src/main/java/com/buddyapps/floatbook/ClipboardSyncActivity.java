package com.buddyapps.floatbook;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/**
 * Brief 1px translucent activity used solely when the user taps "Grab Clip"
 * without Shizuku active, so Android 10+ grants window focus to read ClipboardManager.
 */
public class ClipboardSyncActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        overridePendingTransition(0, 0);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                String text = ClipboardEngine.readCurrentClipboard(this);
                if (text != null && !text.trim().isEmpty()) {
                    FloatBookDb.getInstance(this).recordClip(text, "grab");
                    Toast.makeText(getApplicationContext(), "Captured clipboard ✓", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(getApplicationContext(), "Clipboard is empty", Toast.LENGTH_SHORT).show();
                }
                finish();
                overridePendingTransition(0, 0);
            }, 60);
        }
    }
}
