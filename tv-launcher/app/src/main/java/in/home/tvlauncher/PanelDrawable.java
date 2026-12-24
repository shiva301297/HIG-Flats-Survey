package in.home.tvlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * The background of every button, row and pop-up, in the shapes of the chosen look. The selected
 * one gets the selected colour inside a heavy frame, with a contrasting edge around it.
 */
final class PanelDrawable extends Drawable {
    static final int[] SKY = {0xFF241A63, 0xFF6E1F70, 0xFFB5403F};
    private static final int[] SUN = {0xFFFFE27A, 0xFFFFA63D};
    private static final int RAYS = 7;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Look look = Ui.look;
    private final int color;
    private final boolean large;
    private final boolean ornament;
    private final float dp;
    private boolean focused;

    /** @param large for the big buttons, which get a heavier frame and a fine line inside */
    PanelDrawable(Context context, int color, boolean large, boolean ornament) {
        this.color = color;
        this.large = large;
        this.ornament = ornament;
        dp = context.getResources().getDisplayMetrics().density;
    }

    @Override
    public void draw(Canvas canvas) {
        if (focused) {
            float edge = (large ? 3 : 2) * dp;
            float frame = edge + (large ? 10 : 5) * dp;
            fill(canvas, 0, look.edge);
            fill(canvas, edge, look.frame);
            fill(canvas, frame, look.selected);
            if (large && look.style == Look.Style.KOLAM) {
                dots(canvas, frame + 6 * dp, 3, 9, look.frame);
            } else if (large && look.style == Look.Style.DECO) {
                line(canvas, frame + 4 * dp, 2, look.frame);
            }
        } else {
            fill(canvas, 0, color);
            if (large && look.style == Look.Style.KOLAM) {
                dots(canvas, 9 * dp, 3, 9, look.line);
            } else if (large && look.style == Look.Style.DECO) {
                line(canvas, 7 * dp, 1.5f, look.line);
            } else if (large && look.style == Look.Style.GRADIENT) {
                line(canvas, dp, 1.5f, look.line);
            }
        }
        if (!ornament) return;
        if (look.style == Look.Style.DECO) drawSun(canvas);
        if (look.style == Look.Style.KOLAM) drawKolam(canvas);
        if (look.style == Look.Style.MODERN) drawBar(canvas);
    }

    /** A short accent bar in the top left corner. */
    private void drawBar(Canvas canvas) {
        Rect b = getBounds();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(focused ? look.selectedText : look.line);
        canvas.drawRoundRect(b.left + 34 * dp, b.top + 28 * dp, b.left + 70 * dp, b.top + 34 * dp,
                3 * dp, 3 * dp, paint);
    }

    /** A quarter sun in the top right corner, inside the frame. */
    private void drawSun(Canvas canvas) {
        Rect b = getBounds();
        float x = b.right - 24 * dp;
        float y = b.top + 24 * dp;
        stroke(2.5f, focused ? look.frame : look.line);
        for (int i = 0; i < RAYS; i++) {
            double angle = Math.PI / 2 * (1 + (double) i / (RAYS - 1));
            float length = (i % 2 == 0 ? 40 : 30) * dp;
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            canvas.drawLine(x + cos * 16 * dp, y + sin * 16 * dp,
                    x + cos * length, y + sin * length, paint);
        }
        canvas.drawArc(x - 10 * dp, y - 10 * dp, x + 10 * dp, y + 10 * dp, 90, 90, false, paint);
    }

    /** Four loops around a grid of dots, as drawn in rice flour at the front door. */
    private void drawKolam(Canvas canvas) {
        Rect b = getBounds();
        float x = b.right - 40 * dp;
        float y = b.top + 38 * dp;
        float loop = 6.5f * dp;
        stroke(2, focused ? look.frame : look.line);
        canvas.save();
        canvas.rotate(45, x, y);
        for (int i = 0; i < 4; i++) {
            float cx = x + (i % 2 == 0 ? -loop : loop);
            float cy = y + (i < 2 ? -loop : loop);
            float r = loop + 2 * dp;
            canvas.drawRoundRect(cx - r, cy - r, cx + r, cy + r, 6 * dp, 6 * dp, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 4; i++) {
            canvas.drawCircle(x + (i % 2 == 0 ? -loop : loop), y + (i < 2 ? -loop : loop),
                    1.8f * dp, paint);
        }
        canvas.restore();
    }

    private void fill(Canvas canvas, float inset, int fillColor) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fillColor);
        paint.setShader(gradient(fillColor));
        canvas.drawPath(outline(inset), paint);
        paint.setShader(null);
    }

    private Shader gradient(int fillColor) {
        if (look.style != Look.Style.GRADIENT) return null;
        int[] colors;
        if (fillColor == look.background) {
            colors = SKY;
        } else if (fillColor == look.selected) {
            colors = SUN;
        } else {
            return null;
        }
        Rect b = getBounds();
        return new LinearGradient(b.left, b.top, b.right, b.bottom, colors, null,
                Shader.TileMode.CLAMP);
    }

    private void stroke(float width, int strokeColor) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width * dp);
        paint.setColor(strokeColor);
    }

    private void line(Canvas canvas, float inset, float width, int lineColor) {
        stroke(width, lineColor);
        canvas.drawPath(outline(inset), paint);
    }

    private void dots(Canvas canvas, float inset, float size, float spacing, int dotColor) {
        stroke(size, dotColor);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setPathEffect(new DashPathEffect(new float[] {0.01f, spacing * dp}, 0));
        canvas.drawPath(outline(inset), paint);
        paint.setPathEffect(null);
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    private Path outline(float inset) {
        Rect b = getBounds();
        float l = b.left + inset;
        float t = b.top + inset;
        float r = b.right - inset;
        float m = b.bottom - inset;
        path.rewind();
        switch (look.style) {
            case DECO:
                stepped(l, t, r, m, (large ? 7 : 3) * dp);
                break;
            default:
                float full = look.style == Look.Style.MODERN ? (large ? 18 : 12) : (large ? 30 : 22);
                float radius = Math.max(full * dp - inset, 3 * dp);
                path.addRoundRect(l, t, r, m, radius, radius, Path.Direction.CW);
                break;
        }
        return path;
    }

    /** A rectangle whose corners go in by two steps. */
    private void stepped(float l, float t, float r, float m, float s) {
        float[] points = {
            l, t + 2 * s, l + s, t + 2 * s, l + s, t + s, l + 2 * s, t + s, l + 2 * s, t,
            r - 2 * s, t, r - 2 * s, t + s, r - s, t + s, r - s, t + 2 * s, r, t + 2 * s,
            r, m - 2 * s, r - s, m - 2 * s, r - s, m - s, r - 2 * s, m - s, r - 2 * s, m,
            l + 2 * s, m, l + 2 * s, m - s, l + s, m - s, l + s, m - 2 * s, l, m - 2 * s,
        };
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        path.close();
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] states) {
        boolean now = false;
        for (int state : states) now |= state == android.R.attr.state_focused;
        if (now == focused) return false;
        focused = now;
        invalidateSelf();
        return true;
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(ColorFilter filter) {}

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
