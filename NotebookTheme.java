package com.buddyapps.floatbook;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

public final class NotebookTheme {
    public static final int BLACK_PAGE = 0xFF000000;
    public static final int SURFACE = 0xFF0A0A0D;
    public static final int SURFACE_ELEVATED = 0xFF121318;
    public static final int BORDER_SUBTLE = 0xFF2A2E37;
    public static final int BORDER_BRIGHT = 0xFFFFFFFF;
    public static final int RULE_LINE = 0xFF2A303B;

    public static final int INK_WHITE = 0xFFFFFFFF;
    public static final int INK_SECONDARY = 0xFFD0D6E0;
    public static final int INK_MUTED = 0xFF7D8696;

    public static final int ACCENT_CYAN = 0xFF00E5FF;
    public static final int ACCENT_CRIMSON = 0xFFFF453A;
    public static final int ACCENT_AMBER = 0xFFFFD60A;
    public static final int ACCENT_GREEN = 0xFF32D74B;
    public static final int ACCENT_VIOLET = 0xFFBF5AF2;
    public static final int ACCENT_ORANGE = 0xFFFF9F0A;
    public static final int ACCENT_MINT = 0xFF66D9C8;
    public static final int ACCENT_BLUE = 0xFF0A84FF;

    private NotebookTheme() {}

    public static int dp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    public static int getAccentColor(Context ctx) {
        String key = Prefs.getAccent(ctx);
        if (Prefs.ACCENT_CRIMSON.equals(key)) return ACCENT_CRIMSON;
        if (Prefs.ACCENT_AMBER.equals(key)) return ACCENT_AMBER;
        if (Prefs.ACCENT_WHITE.equals(key)) return INK_WHITE;
        if (Prefs.ACCENT_GREEN.equals(key)) return ACCENT_GREEN;
        if (Prefs.ACCENT_VIOLET.equals(key)) return ACCENT_VIOLET;
        if (Prefs.ACCENT_ORANGE.equals(key)) return ACCENT_ORANGE;
        if (Prefs.ACCENT_MINT.equals(key)) return ACCENT_MINT;
        if (Prefs.ACCENT_BLUE.equals(key)) return ACCENT_BLUE;
        return ACCENT_CYAN;
    }

    public static Typeface getBodyTypeface(Context ctx) {
        return Fonts.typefaceFor(ctx);
    }

    /** Large handwritten face used for the notebook title in the page's top margin. */
    public static Typeface getHeadingTypeface(Context ctx) {
        return Fonts.handwriting(ctx);
    }

    public static GradientDrawable box(Context ctx, int fill, int strokeColor, int strokeDp, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (strokeDp > 0) {
            d.setStroke(dp(ctx, strokeDp), strokeColor);
        }
        if (radiusDp > 0) {
            d.setCornerRadius(dp(ctx, radiusDp));
        }
        return d;
    }

    public static TextView makeChipButton(Context ctx, String label, int textColor, int bgColor, int strokeColor) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(textColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        int hp = dp(ctx, 10);
        int vp = dp(ctx, 6);
        tv.setPadding(hp, vp, hp, vp);
        tv.setBackground(box(ctx, bgColor, strokeColor, 1, 6));
        tv.setClickable(true);
        tv.setFocusable(false);
        return tv;
    }

    public static Button makeButton(Context ctx, String label, boolean primary) {
        Button b = new Button(ctx);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        int accent = getAccentColor(ctx);
        if (primary) {
            b.setTextColor(BLACK_PAGE);
            b.setBackground(box(ctx, accent, accent, 1, 8));
        } else {
            b.setTextColor(INK_WHITE);
            b.setBackground(box(ctx, SURFACE_ELEVATED, BORDER_SUBTLE, 1, 8));
        }
        int hp = dp(ctx, 12);
        int vp = dp(ctx, 8);
        b.setPadding(hp, vp, hp, vp);
        b.setMinimumHeight(dp(ctx, 36));
        b.setMinHeight(dp(ctx, 36));
        return b;
    }

    public static View makeDivider(Context ctx, int color) {
        View v = new View(ctx);
        v.setBackgroundColor(color);
        return v;
    }

    public static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }
}
