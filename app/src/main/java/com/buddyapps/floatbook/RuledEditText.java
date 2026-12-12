package com.buddyapps.floatbook;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.util.AttributeSet;
import android.widget.EditText;

/**
 * Notebook editor whose ruled lines are drawn from the text's own layout baselines,
 * so every line of writing sits exactly on a rule no matter the font, size or wrapping.
 */
public class RuledEditText extends EditText {

    private final Paint rulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint marginPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float marginDp = 26f;
    private boolean showMargin = true;
    private boolean showHoles = true;

    public RuledEditText(Context context) {
        super(context);
        init(context);
    }

    public RuledEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public RuledEditText(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context ctx) {
        setBackgroundColor(NotebookTheme.BLACK_PAGE);
        setIncludeFontPadding(true);
        rulePaint.setColor(NotebookTheme.RULE_LINE);
        rulePaint.setStrokeWidth(Math.max(1f, NotebookTheme.dp(ctx, 0.8f)));
        marginPaint.setColor(NotebookTheme.withAlpha(NotebookTheme.getAccentColor(ctx), 200));
        marginPaint.setStrokeWidth(Math.max(1.5f, NotebookTheme.dp(ctx, 1.1f)));
        holePaint.setColor(0xFF171A20);
        holePaint.setStyle(Paint.Style.FILL);
        setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
    }

    public RuledEditText notebookStyle(float marginDp, boolean showMargin, boolean showHoles) {
        this.marginDp = marginDp;
        this.showMargin = showMargin;
        this.showHoles = showHoles;
        return this;
    }

    public void refreshInk() {
        marginPaint.setColor(NotebookTheme.withAlpha(NotebookTheme.getAccentColor(getContext()), 200));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        drawRules(canvas);
        super.onDraw(canvas);
    }

    private void drawRules(Canvas canvas) {
        Layout layout = getLayout();
        // Use the same origin TextView draws its lines from, so the rules stay glued to the ink
        // even while the editor scrolls its own content.
        final float top = getExtendedPaddingTop();
        final float left = 0f;
        final float right = getWidth();

        float pitch = getLineHeight();
        if (pitch <= 1f) pitch = Math.max(NotebookTheme.dp(getContext(), 20), getTextSize() * 1.5f);

        if (layout == null || layout.getLineCount() == 0) {
            float y = top - getPaint().getFontMetrics().ascent;
            while (y < getHeight() - 1f) {
                canvas.drawLine(left, y, right, y, rulePaint);
                y += pitch;
            }
            drawMargin(canvas, pitch);
            return;
        }

        int lines = layout.getLineCount();
        float linePitch = layout.getLineBottom(0) - layout.getLineTop(0);
        if (linePitch > 1f) pitch = linePitch;

        // One rule exactly on each line's writing baseline: the rule is where the ink sits.
        for (int i = 0; i < lines; i++) {
            float y = top + layout.getLineBaseline(i);
            if (y > getHeight()) break;
            if (y >= 0) canvas.drawLine(left, y, right, y, rulePaint);
        }

        // Keep the rest of the page ruled for the next lines to be written.
        float y = top + layout.getLineBaseline(lines - 1) + pitch;
        while (y < getHeight() - 1f) {
            canvas.drawLine(left, y, right, y, rulePaint);
            y += pitch;
        }

        drawMargin(canvas, pitch);
    }

    /** Debug: render this view offscreen and compare where glyphs end vs where rules are drawn. */
    public String alignmentReport() {
        if (getWidth() <= 0 || getHeight() <= 0) return "no size yet";
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                getWidth(), getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        draw(new Canvas(bmp));
        int w = bmp.getWidth(), h = bmp.getHeight();
        StringBuilder sb = new StringBuilder();
        sb.append("view ").append(w).append("x").append(h)
                .append(" padTop=").append(getCompoundPaddingTop())
                .append(" extTop=").append(getExtendedPaddingTop())
                .append(" lineSpacingExtra=").append(getLineSpacingExtra())
                .append(" textSizePx=").append(getTextSize());

        Layout layout = getLayout();
        if (layout != null) {
            for (int i = 0; i < Math.min(layout.getLineCount(), 8); i++) {
                sb.append(" | L").append(i)
                        .append(" top=").append(layout.getLineTop(i))
                        .append(" base=").append(layout.getLineBaseline(i))
                        .append(" bot=").append(layout.getLineBottom(i));
            }
        }

        // Rule rows: nearly full width of rule colour.
        StringBuilder rules = new StringBuilder();
        StringBuilder text = new StringBuilder();
        int runStart = -1;
        boolean inInk = false;
        int inkStart = 0;
        for (int y = 0; y < h; y++) {
            int rule = 0, ink = 0;
            for (int x = 0; x < w; x += 2) {
                int p = bmp.getPixel(x, y);
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                int mx = Math.max(r, Math.max(g, b));
                int mn = Math.min(r, Math.min(g, b));
                // Rule ink is a faint desaturated grey; glyphs are bright.
                if (mx > 10 && mx < 115 && (mx - mn) < 22) {
                    rule++;
                }
                if (r > 130 && g > 130 && b > 130) ink++;
            }
            boolean isRule = rule > w / 6;
            if (isRule && runStart < 0) runStart = y;
            if (!isRule && runStart >= 0) {
                rules.append(" ").append(runStart).append("-").append(y - 1);
                runStart = -1;
            }
            if (ink >= 2) {
                if (!inInk) {
                    inInk = true;
                    inkStart = y;
                }
            } else if (inInk) {
                text.append(" ").append(inkStart).append("-").append(y - 1);
                inInk = false;
            }
        }
        sb.append(" RULES:").append(rules);
        sb.append(" INK:").append(text);
        return sb.toString();
    }

    private void drawMargin(Canvas canvas, float pitch) {
        if (!showMargin) return;
        float right = getWidth();
        float mx = NotebookTheme.dp(getContext(), marginDp);
        if (mx < right) {
            canvas.drawLine(mx, 0f, mx, getHeight(), marginPaint);
        }
        if (showHoles) {
            float holeX = mx * 0.45f;
            float r = Math.max(2.5f, pitch * 0.13f);
            float top = getExtendedPaddingTop();
            for (float hy = top + pitch * 1.5f; hy < getHeight() - r; hy += pitch * 3f) {
                if (hy > r) canvas.drawCircle(holeX, hy, r, holePaint);
            }
        }
    }
}
