package com.buddyapps.floatbook;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.widget.Toast;

public final class ClipboardEngine {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile String lastObservedClip = "";

    private ClipboardEngine() {}

    public static void copyToClipboard(Context ctx, String text, String sourceHint, boolean showToast) {
        if (text == null) return;
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("FloatBook", text));
            }
            lastObservedClip = text;
            FloatBookDb.getInstance(ctx).recordClip(text, sourceHint);
            if (showToast) {
                MAIN.post(() -> Toast.makeText(ctx.getApplicationContext(),
                        "Copied to clipboard ✓", Toast.LENGTH_SHORT).show());
            }
        } catch (Exception e) {
            // Fallback to Shizuku clipboard write if restricted
            if (ShizukuBridge.writeClipboardSync(text)) {
                lastObservedClip = text;
                FloatBookDb.getInstance(ctx).recordClip(text, sourceHint);
                if (showToast) {
                    MAIN.post(() -> Toast.makeText(ctx.getApplicationContext(),
                            "Copied via Shizuku ✓", Toast.LENGTH_SHORT).show());
                }
            }
        }
    }

    public static String readCurrentClipboard(Context ctx) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData cd = cm.getPrimaryClip();
                if (cd != null && cd.getItemCount() > 0) {
                    CharSequence cs = cd.getItemAt(0).getText();
                    if (cs != null && !TextUtils.isEmpty(cs)) {
                        return cs.toString();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        // Fallback via Shizuku system IClipboard
        String viaShizuku = ShizukuBridge.readClipboardSync();
        if (!TextUtils.isEmpty(viaShizuku)) {
            return viaShizuku;
        }
        return null;
    }

    public static boolean syncFromClipboard(Context ctx, String hint) {
        String text = readCurrentClipboard(ctx);
        if (TextUtils.isEmpty(text)) return false;
        if (text.equals(lastObservedClip)) return false;
        lastObservedClip = text;
        FloatBookDb.getInstance(ctx).recordClip(text, hint);
        return true;
    }

    public static void pasteIntoTargetApp(Context ctx, String text, Runnable collapseOverlay) {
        if (TextUtils.isEmpty(text)) return;
        copyToClipboard(ctx, text, "paste", false);

        if (collapseOverlay != null) {
            collapseOverlay.run();
        }

        if (FloatBookAccessibilityService.isRunning()) {
            MAIN.postDelayed(() -> {
                boolean ok = FloatBookAccessibilityService.pasteTextIntoFocused(ctx, text);
                if (!ok) {
                    Toast.makeText(ctx.getApplicationContext(),
                            "Copied ✓ (tap field to paste)", Toast.LENGTH_SHORT).show();
                }
            }, 120);
        } else if (ShizukuBridge.isReady() && Prefs.isShizukuAutoPaste(ctx)) {
            MAIN.postDelayed(ShizukuBridge::sendPasteKeyEvent, 140);
        } else {
            MAIN.post(() -> Toast.makeText(ctx.getApplicationContext(),
                    "Copied ✓ — paste in field", Toast.LENGTH_SHORT).show());
        }
    }
}
