package com.buddyapps.floatbook;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Inverted notebook page drawable: pure OLED black page, subtle ruled horizontal lines,
 * crisp vertical margin line (cyan/crimson/amber/white), and optional high-contrast border.
 */
public class RuledPaperDrawable extends Drawable {
    private final Paint bgPaint = new Paint();
    private final Paint rulePaint = new Paint();
    private final Paint marginPaint = new Paint();
    private final Paint borderPaint = new Paint();
    private final Paint punchPaint = new Paint();

    private final float lineSpacingPx;
    private final float marginX;
    private final float borderWidthPx;
    private final float cornerRadiusPx;
    private final boolean drawBorder;
    private final boolean drawPunchHoles;
    private final RectF rectF = new RectF();

    public RuledPaperDrawable(Context ctx, boolean drawBorder, boolean drawPunchHoles) {
        this(ctx, drawBorder, drawPunchHoles, 28f, 26f);
    }

    public RuledPaperDrawable(Context ctx, boolean drawBorder, boolean drawPunchHoles,
                              float lineSpacingDp, float marginDp) {
        this.drawBorder = drawBorder;
        this.drawPunchHoles = drawPunchHoles;
        this.lineSpacingPx = NotebookTheme.dp(ctx, lineSpacingDp);
        this.marginX = NotebookTheme.dp(ctx, marginDp);
        this.borderWidthPx = NotebookTheme.dp(ctx, 1.5f);
        this.cornerRadiusPx = drawBorder ? NotebookTheme.dp(ctx, 10) : 0f;

        bgPaint.setColor(NotebookTheme.BLACK_PAGE);
        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setAntiAlias(true);

        rulePaint.setColor(NotebookTheme.RULE_LINE);
        rulePaint.setStrokeWidth(Math.max(1f, NotebookTheme.dp(ctx, 0.8f)));

        int accent = NotebookTheme.getAccentColor(ctx);
        marginPaint.setColor(NotebookTheme.withAlpha(accent, 185));
        marginPaint.setStrokeWidth(Math.max(1.5f, NotebookTheme.dp(ctx, 1.2f)));

        borderPaint.setColor(NotebookTheme.INK_WHITE);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(borderWidthPx);
        borderPaint.setAntiAlias(true);

        punchPaint.setColor(0xFF1A1D24);
        punchPaint.setStyle(Paint.Style.FILL);
        punchPaint.setAntiAlias(true);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;

        rectF.set(b.left, b.top, b.right, b.bottom);
        if (cornerRadiusPx > 0f) {
            canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, bgPaint);
        } else {
            canvas.drawRect(rectF, bgPaint);
        }

        // Horizontal ruled lines
        float startY = b.top + lineSpacingPx;
        float endY = b.bottom - 4f;
        for (float y = startY; y < endY; y += lineSpacingPx) {
            canvas.drawLine(b.left + 2f, y, b.right - 2f, y, rulePaint);
        }

        // Vertical notebook margin line
        float mx = b.left + marginX;
        if (mx < b.right) {
            canvas.drawLine(mx, b.top + 2f, mx, b.bottom - 2f, marginPaint);
        }

        // Subtle notebook binder punch dots along the left margin
        if (drawPunchHoles) {
            float holeX = b.left + marginX * 0.45f;
            float r = Math.max(3f, lineSpacingPx * 0.14f);
            float step = lineSpacingPx * 3f;
            for (float hy = b.top + lineSpacingPx * 1.5f; hy < b.bottom - r; hy += step) {
                canvas.drawCircle(holeX, hy, r, punchPaint);
            }
        }

        if (drawBorder) {
            float half = borderWidthPx * 0.5f;
            rectF.inset(half, half);
            canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, borderPaint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        bgPaint.setAlpha(alpha);
        rulePaint.setAlpha(alpha);
        marginPaint.setAlpha(alpha);
        borderPaint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        bgPaint.setColorFilter(colorFilter);
        rulePaint.setColorFilter(colorFilter);
        marginPaint.setColorFilter(colorFilter);
        borderPaint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
