package in.home.tvlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Two brass lines that meet at a stepped diamond, under a heading. */
final class DecoDivider extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path diamond = new Path();

    DecoDivider(Context context) {
        super(context);
        paint.setColor(Ui.BRASS);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float dp = getResources().getDisplayMetrics().density;
        float x = getWidth() / 2f;
        float y = getHeight() / 2f;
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
