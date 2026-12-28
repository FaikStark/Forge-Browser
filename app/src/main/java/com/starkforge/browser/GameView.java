package com.starkforge.browser;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Internet yokken oynanan mini oyun: dokun, zipla. */
final class GameView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<float[]> rocks = new ArrayList<>();
    private final int accent;
    private float y, v, score;
    private boolean over;
    private long last;

    GameView(Context c, int accent) {
        super(c);
        this.accent = accent;
        setContentDescription("Mini oyun");
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() != MotionEvent.ACTION_DOWN) return true;
        if (over) { rocks.clear(); score = 0; over = false; }
        else if (y == 0) v = 11;
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        long now = System.nanoTime();
        float k = last == 0 ? 1 : Math.min(3, (now - last) / 16_700_000f);
        last = now;
        float u = getWidth() / 400f, ground = 200;
        c.scale(u, u);
        if (!over) {
            score += k / 6;
            v -= 0.55f * k;
            y = Math.max(0, y + v * k);
            float speed = 4 + score / 150;
            for (float[] r : rocks) r[0] -= speed * k;
            rocks.removeIf(r -> r[0] < -40);
            if (rocks.isEmpty() || rocks.get(rocks.size() - 1)[0] < 220 - Math.random() * 160)
                rocks.add(new float[]{420 + (float) Math.random() * 100, 18 + (float) Math.random() * 20});
            for (float[] r : rocks) if (r[0] < 72 && r[0] + r[1] > 42 && y < r[1] - 4) over = true;
        }
        paint.setColor(0xFF34343F);
        c.drawRect(0, ground, 400, ground + 2, paint);
        paint.setColor(accent);
        c.drawRect(40, ground - 32 - y, 72, ground - y, paint);
        paint.setColor(0xFF8A3B12);
        for (float[] r : rocks) c.drawRect(r[0], ground - r[1], r[0] + r[1], ground, paint);
        paint.setColor(Ui.TEXT);
        paint.setTextSize(16);
        c.drawText("Skor " + (int) score, 310, 28, paint);
        if (over) c.drawText("Yandın! Tekrar için dokun", 105, 90, paint);
        if (isShown()) postInvalidateOnAnimation();
    }
}
