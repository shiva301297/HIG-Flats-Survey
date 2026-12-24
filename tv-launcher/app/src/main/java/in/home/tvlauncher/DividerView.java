package in.home.tvlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** The line under a heading, in the chosen look. */
final class DividerView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path diamond = new Path();

    DividerView(Context context) {
        super(context);
        paint.setColor(Ui.look.line);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float dp = getResources().getDisplayMetrics().density;
        float x = getWidth() / 2f;
        float y = getHeight() / 2f;
        if (Ui.look.style == Look.Style.MODERN || Ui.look.style == Look.Style.GRADIENT) {
            canvas.drawRect(8 * dp, y - dp, getWidth() - 8 * dp, y + 0.5f * dp, paint);
            return;
        }
        if (Ui.look.style != Look.Style.DECO) {
            // A row of dots, like a kolam's grid.
            int count = Math.round(getWidth() / (16 * dp));
            for (int i = 0; i <= count; i++) {
                float dot = 4 * dp + (getWidth() - 8 * dp) * i / count;
                canvas.drawCircle(dot, y, (i % 4 == 0 ? 3.5f : 2) * dp, paint);
            }
            return;
        }
        canvas.drawRect(0, y - 3 * dp, x - 44 * dp, y - 1.5f * dp, paint);
        canvas.drawRect(x + 44 * dp, y - 3 * dp, getWidth(), y - 1.5f * dp, paint);
        canvas.drawRect(0, y + 1.5f * dp, x - 26 * dp, y + 3 * dp, paint);
        canvas.drawRect(x + 26 * dp, y + 1.5f * dp, getWidth(), y + 3 * dp, paint);
        drawDiamond(canvas, x, y, 8 * dp);
        drawDiamond(canvas, x - 16 * dp, y, 4 * dp);
        drawDiamond(canvas, x + 16 * dp, y, 4 * dp);
    }

    private void drawDiamond(Canvas canvas, float x, float y, float size) {
        diamond.rewind();
        diamond.moveTo(x - size, y);
        diamond.lineTo(x, y - size);
        diamond.lineTo(x + size, y);
        diamond.lineTo(x, y + size);
        diamond.close();
        canvas.drawPath(diamond, paint);
    }
}
