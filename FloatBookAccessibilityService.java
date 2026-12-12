package com.buddyapps.floatbook;

import android.accessibilityservice.AccessibilityButtonController;
import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;

public class FloatBookAccessibilityService extends AccessibilityService {
    private static volatile FloatBookAccessibilityService instance;
    private static volatile AccessibilityNodeInfo lastEditableNode;
    private AccessibilityButtonController.AccessibilityButtonCallback a11yBtnCallback;

    public static boolean isRunning() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        try {
            AccessibilityButtonController abc = getAccessibilityButtonController();
            a11yBtnCallback = new AccessibilityButtonController.AccessibilityButtonCallback() {
                @Override
                public void onClicked(AccessibilityButtonController controller) {
                    Intent i = new Intent(FloatBookAccessibilityService.this, FloatBookOverlayService.class);
                    i.setAction(FloatBookOverlayService.ACTION_TOGGLE_PANEL);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(i);
                    } else {
                        startService(i);
                    }
                }
            };
            abc.registerAccessibilityButtonCallback(a11yBtnCallback);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        CharSequence pkg = event.getPackageName();
        if (pkg != null && getPackageName().equals(pkg.toString())) {
            return;
        }
        int type = event.getEventType();
        if (type == AccessibilityEvent.TYPE_VIEW_FOCUSED
                || type == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED
                || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            AccessibilityNodeInfo src = event.getSource();
            if (src != null && src.isEditable()) {
                lastEditableNode = src;
            } else {
                AccessibilityNodeInfo focused = findFocusedEditable();
                if (focused != null) {
                    lastEditableNode = focused;
                }
            }
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        try {
            if (a11yBtnCallback != null) {
                getAccessibilityButtonController().unregisterAccessibilityButtonCallback(a11yBtnCallback);
            }
        } catch (Throwable ignored) {
        }
        instance = null;
        lastEditableNode = null;
    }

    private AccessibilityNodeInfo findFocusedEditable() {
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo w : windows) {
                    AccessibilityNodeInfo root = w.getRoot();
                    if (root == null) continue;
                    CharSequence pkg = root.getPackageName();
                    if (pkg != null && getPackageName().equals(pkg.toString())) continue;
                    AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                    if (focused != null && focused.isEditable()) {
                        return focused;
                    }
                }
            }
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                CharSequence pkg = root.getPackageName();
                if (pkg == null || !getPackageName().equals(pkg.toString())) {
                    AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                    if (focused != null && focused.isEditable()) {
                        return focused;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static boolean pasteTextIntoFocused(Context ctx, String text) {
        FloatBookAccessibilityService svc = instance;
        if (svc == null || text == null) return false;

        AccessibilityNodeInfo target = svc.findFocusedEditable();
        if (target == null && lastEditableNode != null) {
            try {
                if (lastEditableNode.refresh() && lastEditableNode.isEditable()) {
                    target = lastEditableNode;
                }
            } catch (Throwable ignored) {
            }
        }
        if (target == null) return false;

        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("FloatBook", text));
            }
        } catch (Throwable ignored) {
        }

        if (target.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
            return true;
        }

        // Fallback: insert at cursor using ACTION_SET_TEXT
        try {
            CharSequence existing = target.getText();
            String base = existing != null ? existing.toString() : "";
            int selStart = target.getTextSelectionStart();
            int selEnd = target.getTextSelectionEnd();
            String updated;
            if (selStart >= 0 && selEnd >= selStart && selEnd <= base.length()) {
                updated = base.substring(0, selStart) + text + base.substring(selEnd);
            } else {
                updated = base.isEmpty() ? text : base + text;
            }
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated);
            return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
