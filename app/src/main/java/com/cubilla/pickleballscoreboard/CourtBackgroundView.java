package com.cubilla.pickleballscoreboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * Draws crisp pickleball court lines (sidelines, baselines, non-volley kitchen lines,
 * service centerlines, and net line) behind the split-court scoreboard cards.
 * Adapts automatically between Portrait (horizontal net) and Landscape (vertical net).
 */
public class CourtBackgroundView extends View {

    private final Paint surfacePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint kitchenFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint netPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF courtRect = new RectF();
    private float density;

    public CourtBackgroundView(Context context) {
        super(context);
        init(context);
    }

    public CourtBackgroundView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public CourtBackgroundView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;

        surfacePaint.setStyle(Paint.Style.FILL);
        surfacePaint.setColor(0xFF13314F);

        kitchenFillPaint.setStyle(Paint.Style.FILL);
        kitchenFillPaint.setColor(0x16FFFFFF);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setColor(0x36FFFFFF);
        linePaint.setStrokeWidth(1.5f * density);

        netPaint.setStyle(Paint.Style.STROKE);
        netPaint.setColor(0x88E6FF2B);
        netPaint.setStrokeWidth(2.5f * density);
        netPaint.setPathEffect(new DashPathEffect(new float[]{8f * density, 5f * density}, 0f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        float pad = 8f * density;
        float corner = 24f * density;
        courtRect.set(pad, pad, w - pad, h - pad);

        canvas.drawRoundRect(courtRect, corner, corner, surfacePaint);
        canvas.drawRoundRect(courtRect, corner, corner, linePaint);

        boolean landscape = w > h;
        if (!landscape) {
            // Portrait: horizontal net across the middle
            float midY = h * 0.5f;
            float midX = w * 0.5f;
            float kitchenOffset = (h - 2f * pad) * 0.14f;

            // Non-volley kitchen zone subtle shading
            canvas.drawRect(courtRect.left, midY - kitchenOffset,
                    courtRect.right, midY + kitchenOffset, kitchenFillPaint);

            // Kitchen lines
            canvas.drawLine(courtRect.left, midY - kitchenOffset,
                    courtRect.right, midY - kitchenOffset, linePaint);
            canvas.drawLine(courtRect.left, midY + kitchenOffset,
                    courtRect.right, midY + kitchenOffset, linePaint);

            // Service court centerlines (outside kitchen)
            canvas.drawLine(midX, courtRect.top, midX, midY - kitchenOffset, linePaint);
            canvas.drawLine(midX, midY + kitchenOffset, midX, courtRect.bottom, linePaint);

            // Net line
            canvas.drawLine(courtRect.left, midY, courtRect.right, midY, netPaint);
        } else {
            // Landscape: vertical net across the middle
            float midX = w * 0.5f;
            float midY = h * 0.5f;
            float kitchenOffset = (w - 2f * pad) * 0.14f;

            canvas.drawRect(midX - kitchenOffset, courtRect.top,
                    midX + kitchenOffset, courtRect.bottom, kitchenFillPaint);

            canvas.drawLine(midX - kitchenOffset, courtRect.top,
                    midX - kitchenOffset, courtRect.bottom, linePaint);
            canvas.drawLine(midX + kitchenOffset, courtRect.top,
                    midX + kitchenOffset, courtRect.bottom, linePaint);

            canvas.drawLine(courtRect.left, midY, midX - kitchenOffset, midY, linePaint);
            canvas.drawLine(midX + kitchenOffset, midY, courtRect.right, midY, linePaint);

            canvas.drawLine(midX, courtRect.top, midX, courtRect.bottom, netPaint);
        }
    }
}
