package com.cubilla.pickleballscoreboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * Lightweight 11-segment progress meter displayed inside each team's score indicator pill.
 * Shows point progress toward the 11-point match target without intercepting card taps.
 */
public class TeamScoreMeterView extends View {

    private static final int TOTAL_SEGMENTS = PickleballGame.WINNING_SCORE;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF segmentRect = new RectF();
    private float density;
    private int score;
    private boolean highlightYellow;

    public TeamScoreMeterView(Context context) {
        super(context);
        init(context);
    }

    public TeamScoreMeterView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public TeamScoreMeterView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
        paint.setStyle(Paint.Style.FILL);
    }

    public void setScoreState(int score, boolean highlightYellow) {
        this.score = Math.max(0, score);
        this.highlightYellow = highlightYellow;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        float gap = 3f * density;
        float segWidth = (w - gap * (TOTAL_SEGMENTS - 1)) / TOTAL_SEGMENTS;
        float radius = h * 0.5f;
        int filledCount = Math.min(score, TOTAL_SEGMENTS);
        int activeColor = (highlightYellow || score >= TOTAL_SEGMENTS - 1) ? 0xFFE6FF2B : 0xFFFFFFFF;
        int emptyColor = 0x38FFFFFF;

        for (int i = 0; i < TOTAL_SEGMENTS; i++) {
            float left = i * (segWidth + gap);
            segmentRect.set(left, 0f, left + segWidth, h);
            paint.setColor(i < filledCount ? activeColor : emptyColor);
            canvas.drawRoundRect(segmentRect, radius, radius, paint);
        }
    }
}
