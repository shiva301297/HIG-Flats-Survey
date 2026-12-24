package in.home.tvlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * An Art Deco panel with stepped corners. At rest it is a dark panel with a fine brass line. The
 * selected one turns turmeric inside a heavy maroon picture frame, edged in ivory so that it stands
 * out from the dark background.
 */
final class DecoDrawable extends Drawable {
    private static final int RAYS = 7;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int color;
    private final boolean large;
    private final boolean rays;
    private final float dp;
    private boolean focused;

    /** @param large for the big buttons, which get a heavier frame; rays adds a rising sun */
    DecoDrawable(Context context, int color, boolean large, boolean rays) {
        this.color = color;
        this.large = large;
        this.rays = rays;
        dp = context.getResources().getDisplayMetrics().density;
    }

    @Override
    public void draw(Canvas canvas) {
        float step = (large ? 7 : 3) * dp;
        if (focused) {
            float edge = (large ? 3 : 2) * dp;
            float frame = edge + (large ? 10 : 5) * dp;
            fill(canvas, 0, step, Ui.JASMINE);
            fill(canvas, edge, step, Ui.MAROON);
            fill(canvas, frame, step, Ui.TURMERIC);
            if (large) line(canvas, frame + 4 * dp, step, 2 * dp, Ui.MAROON);
        } else {
            fill(canvas, 0, step, color);
            if (large) line(canvas, 7 * dp, step, 1.5f * dp, Ui.BRASS);
        }
        if (rays) drawRays(canvas);
    }

    /** A quarter sun in the top right corner, inside the frame. */
    private void drawRays(Canvas canvas) {
        Rect b = getBounds();
        float inset = 24 * dp;
        float x = b.right - inset;
        float y = b.top + inset;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.5f * dp);
        paint.setColor(focused ? Ui.MAROON : Ui.BRASS);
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

    private void fill(Canvas canvas, float inset, float step, int fillColor) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fillColor);
        canvas.drawPath(outline(inset, step), paint);
    }

    private void line(Canvas canvas, float inset, float step, float width, int lineColor) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(lineColor);
        canvas.drawPath(outline(inset, step), paint);
    }

    /** A rectangle whose corners go in by two steps. */
    private Path outline(float inset, float s) {
        Rect b = getBounds();
        float l = b.left + inset;
        float t = b.top + inset;
        float r = b.right - inset;
        float m = b.bottom - inset;
        float[] points = {
            l, t + 2 * s, l + s, t + 2 * s, l + s, t + s, l + 2 * s, t + s, l + 2 * s, t,
            r - 2 * s, t, r - 2 * s, t + s, r - s, t + s, r - s, t + 2 * s, r, t + 2 * s,
            r, m - 2 * s, r - s, m - 2 * s, r - s, m - s, r - 2 * s, m - s, r - 2 * s, m,
            l + 2 * s, m, l + 2 * s, m - s, l + s, m - s, l + s, m - 2 * s, l, m - 2 * s,
        };
        path.rewind();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        path.close();
        return path;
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
