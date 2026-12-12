package com.buddyapps.floatbook;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {
    private static final String PREF_NAME = "floatbook_prefs";

    public static final String MODE_EDGE = "edge";
    public static final String MODE_BUBBLE = "bubble";

    public static final String ACCENT_CYAN = "cyan";
    public static final String ACCENT_CRIMSON = "crimson";
    public static final String ACCENT_AMBER = "amber";
    public static final String ACCENT_WHITE = "white";
    public static final String ACCENT_GREEN = "green";
    public static final String ACCENT_VIOLET = "violet";
    public static final String ACCENT_ORANGE = "orange";
    public static final String ACCENT_MINT = "mint";
    public static final String ACCENT_BLUE = "blue";

    private Prefs() {}

    public static SharedPreferences get(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static String getTriggerMode(Context ctx) {
        return get(ctx).getString("trigger_mode", MODE_EDGE);
    }

    public static void setTriggerMode(Context ctx, String mode) {
        get(ctx).edit().putString("trigger_mode", mode).apply();
    }

    public static String getAccent(Context ctx) {
        return get(ctx).getString("margin_accent", ACCENT_CYAN);
    }

    public static void setAccent(Context ctx, String accent) {
        get(ctx).edit().putString("margin_accent", accent).apply();
    }

    public static boolean isMonoFont(Context ctx) {
        return get(ctx).getBoolean("mono_font", false);
    }

    public static void setMonoFont(Context ctx, boolean mono) {
        get(ctx).edit().putBoolean("mono_font", mono).apply();
    }

    public static String getFontKey(Context ctx) {
        String key = get(ctx).getString("font_key", null);
        if (key == null || key.isEmpty()) {
            return isMonoFont(ctx) ? "mono" : "sans";
        }
        return key;
    }

    public static void setFontKey(Context ctx, String key) {
        get(ctx).edit().putString("font_key", key)
                .putBoolean("mono_font", "mono".equals(key)).apply();
    }

    public static boolean isOnboardingDone(Context ctx) {
        return get(ctx).getBoolean("onboarding_done", false);
    }

    public static void setOnboardingDone(Context ctx, boolean done) {
        get(ctx).edit().putBoolean("onboarding_done", done).apply();
    }

    public static int getBodyTextSize(Context ctx) {
        return get(ctx).getInt("body_text_size", 15);
    }

    public static void setBodyTextSize(Context ctx, int sp) {
        get(ctx).edit().putInt("body_text_size", Math.max(12, Math.min(22, sp))).apply();
    }

    public static boolean isAutoCollapseOnPaste(Context ctx) {
        return get(ctx).getBoolean("auto_collapse_on_paste", true);
    }

    public static void setAutoCollapseOnPaste(Context ctx, boolean v) {
        get(ctx).edit().putBoolean("auto_collapse_on_paste", v).apply();
    }

    public static boolean isAutoSyncSaf(Context ctx) {
        return get(ctx).getBoolean("auto_sync_saf", true);
    }

    public static void setAutoSyncSaf(Context ctx, boolean v) {
        get(ctx).edit().putBoolean("auto_sync_saf", v).apply();
    }

    public static String getSafTreeUri(Context ctx) {
        return get(ctx).getString("saf_tree_uri", null);
    }

    public static void setSafTreeUri(Context ctx, String uri) {
        get(ctx).edit().putString("saf_tree_uri", uri).apply();
    }

    public static boolean isOverlayWanted(Context ctx) {
        return get(ctx).getBoolean("overlay_wanted", false);
    }

    public static void setOverlayWanted(Context ctx, boolean v) {
        get(ctx).edit().putBoolean("overlay_wanted", v).apply();
    }

    public static boolean isStartOnBoot(Context ctx) {
        return get(ctx).getBoolean("start_on_boot", false);
    }

    public static void setStartOnBoot(Context ctx, boolean v) {
        get(ctx).edit().putBoolean("start_on_boot", v).apply();
    }

    public static boolean isShizukuAutoPaste(Context ctx) {
        return get(ctx).getBoolean("shizuku_auto_paste", true);
    }

    public static void setShizukuAutoPaste(Context ctx, boolean v) {
        get(ctx).edit().putBoolean("shizuku_auto_paste", v).apply();
    }

    public static boolean isShizukuBgWatch(Context ctx) {
        return get(ctx).getBoolean("shizuku_bg_watch", true);
    }

    public static void setShizukuBgWatch(Context ctx, boolean v) {
        get(ctx).edit().putBoolean("shizuku_bg_watch", v).apply();
    }

    public static String getEdgeSide(Context ctx) {
        return get(ctx).getString("edge_side", "right");
    }

    public static void setEdgeSide(Context ctx, String side) {
        get(ctx).edit().putString("edge_side", side).apply();
    }

    public static int getTriggerY(Context ctx, int defY) {
        return get(ctx).getInt("trigger_y", defY);
    }

    public static void setTriggerY(Context ctx, int y) {
        get(ctx).edit().putInt("trigger_y", y).apply();
    }

    public static int getBubbleX(Context ctx, int defX) {
        return get(ctx).getInt("bubble_x", defX);
    }

    public static void setBubbleX(Context ctx, int x) {
        get(ctx).edit().putInt("bubble_x", x).apply();
    }

    public static int getPanelX(Context ctx, int defX) {
        return get(ctx).getInt("panel_x", defX);
    }

    public static int getPanelY(Context ctx, int defY) {
        return get(ctx).getInt("panel_y", defY);
    }

    public static void setPanelPos(Context ctx, int x, int y) {
        get(ctx).edit().putInt("panel_x", x).putInt("panel_y", y).apply();
    }

    public static long getActiveTabId(Context ctx) {
        return get(ctx).getLong("active_tab_id", -1L);
    }

    public static void setActiveTabId(Context ctx, long tabId) {
        get(ctx).edit().putLong("active_tab_id", tabId).apply();
    }
}
