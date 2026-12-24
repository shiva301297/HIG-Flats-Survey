package in.home.tvlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** A gopuram, the stepped tower over a South Indian temple's gate. */
final class TempleView extends View {
    private static final int TIERS = 5;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    TempleView(Context context) {
        super(context);
        setDuplicateParentStateEnabled(true);
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        boolean focused = false;
        for (int state : getDrawableState()) focused |= state == android.R.attr.state_focused;
        int stone = focused ? Ui.look.selectedText : Ui.look.text;
        int gap = focused ? Ui.look.selected
                : Color.alpha(Ui.look.panel) == 255 ? Ui.look.panel : Ui.look.background;
        // Drawn on a grid 100 wide and 120 high, scaled to fit and standing on the bottom edge.
        float unit = Math.min(getWidth() / 100f, getHeight() / 120f);
        canvas.translate((getWidth() - 100 * unit) / 2, getHeight() - 120 * unit);
        canvas.scale(unit, unit);

        paint.setColor(stone);
        canvas.drawRect(12, 92, 88, 120, paint);
        for (int i = 0; i < TIERS; i++) {
            float bottom = 90 - i * 13;
            float half = 34 - i * 4.6f;
            path.rewind();
            path.moveTo(50 - half, bottom);
            path.lineTo(50 + half, bottom);
            path.lineTo(50 + half - 3.4f, bottom - 11);
            path.lineTo(50 - half + 3.4f, bottom - 11);
            path.close();
            canvas.drawPath(path, paint);
        }
        // The barrel roof and its row of kalasams.
        canvas.drawArc(new RectF(35, 13, 65, 37), 180, 180, true, paint);
        for (int i = -1; i <= 1; i++) {
            float x = 50 + i * 8;
            float base = i == 0 ? 13 : 15;
            canvas.drawCircle(x, base - 3, 2.4f, paint);
            canvas.drawRect(x - 0.6f, base - 10, x + 0.6f, base, paint);
        }

        paint.setColor(gap);
        for (int i = 0; i < TIERS; i++) {
            float bottom = 88 - i * 13;
            canvas.drawRoundRect(47, bottom - 7, 53, bottom, 3, 3, paint);
            for (int side = -1; side <= 1; side += 2) {
                float x = 50 + side * (18 - i * 2.4f);
                canvas.drawRoundRect(x - 2, bottom - 5, x + 2, bottom, 2, 2, paint);
            }
        }
        path.rewind();
        path.moveTo(41, 120);
        path.lineTo(41, 106);
        path.arcTo(new RectF(41, 97, 59, 115), 180, 180);
        path.lineTo(59, 120);
        path.close();
        canvas.drawPath(path, paint);
    }
}
