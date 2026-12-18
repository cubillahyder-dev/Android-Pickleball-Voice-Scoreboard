package com.cubilla.pickleballscoreboard;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import androidx.annotation.Nullable;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Non-interactive 60fps overlay rendering point ripple bursts, arcing perforated
 * pickleball flight across the net on Side-Out, and win confetti celebration.
 */
public class CourtEffectsOverlayView extends View {

    private int teamAColor = 0xFF0B72E7;
    private int teamBColor = 0xFFF25C3B;

    private static final class BurstRing {
        float cx;
        float cy;
        float progress;
        int color;
    }

    private static final class ConfettiParticle {
        float x;
        float y;
        float vx;
        float vy;
        float sizeW;
        float sizeH;
        float angle;
        float spin;
        int color;
    }

    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ballPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ballHolePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint confettiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();

    private final List<BurstRing> burstRings = new ArrayList<>();
    private final List<ConfettiParticle> confetti = new ArrayList<>();

    private float density;
    private boolean ballActive;
    private float ballFromX;
    private float ballFromY;
    private float ballToX;
    private float ballToY;
    private float ballProgress;
    private ValueAnimator ballAnimator;
    private ValueAnimator confettiAnimator;

    public CourtEffectsOverlayView(Context context) {
        super(context);
        init(context);
    }

    public CourtEffectsOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public CourtEffectsOverlayView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);

        ringPaint.setStyle(Paint.Style.STROKE);
        ballPaint.setStyle(Paint.Style.FILL);
        ballPaint.setColor(0xFFE6FF2B);

        ballHolePaint.setStyle(Paint.Style.FILL);
        ballHolePaint.setColor(0xFF0D2238);

        trailPaint.setStyle(Paint.Style.FILL);
        confettiPaint.setStyle(Paint.Style.FILL);
    }

    public void setTeamColors(int colorA, int colorB) {
        this.teamAColor = colorA;
        this.teamBColor = colorB;
    }

    public void triggerPointBurst(float cx, float cy, int color) {
        final BurstRing ring = new BurstRing();
        ring.cx = cx;
        ring.cy = cy;
        ring.color = color;
        ring.progress = 0f;
        burstRings.add(ring);

        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(420L);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            ring.progress = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                burstRings.remove(ring);
                invalidate();
            }
        });
        anim.start();
    }

    public void triggerSideOutFlight(float fromX, float fromY, float toX, float toY) {
        if (ballAnimator != null) {
            ballAnimator.cancel();
        }
        ballFromX = fromX;
        ballFromY = fromY;
        ballToX = toX;
        ballToY = toY;
        ballProgress = 0f;
        ballActive = true;

        ballAnimator = ValueAnimator.ofFloat(0f, 1f);
        ballAnimator.setDuration(520L);
        ballAnimator.setInterpolator(new FastOutSlowInInterpolator());
        ballAnimator.addUpdateListener(a -> {
            ballProgress = (float) a.getAnimatedValue();
            invalidate();
        });
        ballAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (ballActive) {
                    ballActive = false;
                    triggerPointBurst(ballToX, ballToY, 0xFFE6FF2B);
                }
                invalidate();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                ballActive = false;
                invalidate();
            }
        });
        ballAnimator.start();
    }

    public void triggerWinConfetti() {
        clearConfetti();
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        int[] palette = {
                0xFFE6FF2B,
                teamAColor,
                teamBColor,
                0xFFFFFFFF,
                0xFF34D399
        };
        for (int i = 0; i < 75; i++) {
            ConfettiParticle p = new ConfettiParticle();
            p.x = w * (0.1f + 0.8f * random.nextFloat());
            p.y = -20f * density - random.nextFloat() * (h * 0.25f);
            p.vx = (random.nextFloat() - 0.5f) * 4.5f * density;
            p.vy = (2.8f + random.nextFloat() * 4.2f) * density;
            p.sizeW = (6f + random.nextFloat() * 6f) * density;
            p.sizeH = (3.5f + random.nextFloat() * 4f) * density;
            p.angle = random.nextFloat() * 360f;
            p.spin = (random.nextFloat() - 0.5f) * 14f;
            p.color = palette[i % palette.length];
            confetti.add(p);
        }

        confettiAnimator = ValueAnimator.ofFloat(0f, 1f);
        confettiAnimator.setDuration(4400L);
        confettiAnimator.addUpdateListener(a -> {
            float fraction = a.getAnimatedFraction();
            int alpha = fraction > 0.78f
                    ? (int) (255f * (1f - (fraction - 0.78f) / 0.22f))
                    : 255;
            for (ConfettiParticle p : confetti) {
                p.x += p.vx;
                p.y += p.vy;
                p.vy += 0.08f * density;
                p.angle += p.spin;
                p.color = (p.color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
            }
            invalidate();
        });
        confettiAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                confetti.clear();
                invalidate();
            }
        });
        confettiAnimator.start();
    }

    public void clearEffects() {
        if (ballAnimator != null) {
            ballAnimator.cancel();
            ballAnimator = null;
        }
        ballActive = false;
        burstRings.clear();
        clearConfetti();
        invalidate();
    }

    private void clearConfetti() {
        if (confettiAnimator != null) {
            confettiAnimator.cancel();
            confettiAnimator = null;
        }
        confetti.clear();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        // 1. Burst rings
        for (BurstRing ring : burstRings) {
            float radius = (18f + 92f * ring.progress) * density;
            int alpha = (int) ((1f - ring.progress) * 210f);
            ringPaint.setStrokeWidth((5f - 3.5f * ring.progress) * density);
            ringPaint.setColor((ring.color & 0x00FFFFFF) | (Math.max(0, alpha) << 24));
            canvas.drawCircle(ring.cx, ring.cy, radius, ringPaint);
        }

        // 2. Side-out arcing pickleball
        if (ballActive) {
            for (int t = 3; t >= 1; t--) {
                float p = Math.max(0f, ballProgress - t * 0.045f);
                float tx = interpolateBallX(p);
                float ty = interpolateBallY(p);
                int trailAlpha = 80 - (t * 20);
                trailPaint.setColor((trailAlpha << 24) | 0x00E6FF2B);
                canvas.drawCircle(tx, ty, (13f - t * 2.2f) * density, trailPaint);
            }

            float bx = interpolateBallX(ballProgress);
            float by = interpolateBallY(ballProgress);
            float radius = 15f * density;
            canvas.drawCircle(bx, by, radius, ballPaint);

            // Signature pickleball perforations
            float holeR = 2.1f * density;
            float spread = 5.5f * density;
            canvas.drawCircle(bx - spread, by - spread * 0.45f, holeR, ballHolePaint);
            canvas.drawCircle(bx + spread, by - spread * 0.45f, holeR, ballHolePaint);
            canvas.drawCircle(bx, by, holeR, ballHolePaint);
            canvas.drawCircle(bx - spread * 0.6f, by + spread * 0.75f, holeR, ballHolePaint);
            canvas.drawCircle(bx + spread * 0.6f, by + spread * 0.75f, holeR, ballHolePaint);
        }

        // 3. Confetti ribbons
        for (ConfettiParticle p : confetti) {
            canvas.save();
            canvas.translate(p.x, p.y);
            canvas.rotate(p.angle);
            confettiPaint.setColor(p.color);
            canvas.drawRect(-p.sizeW * 0.5f, -p.sizeH * 0.5f,
                    p.sizeW * 0.5f, p.sizeH * 0.5f, confettiPaint);
            canvas.restore();
        }
    }

    private float interpolateBallX(float t) {
        boolean horizontalFlight = Math.abs(ballToX - ballFromX) > Math.abs(ballToY - ballFromY);
        float linear = ballFromX + (ballToX - ballFromX) * t;
        if (!horizontalFlight) {
            // Subtle side curve during vertical portrait flight
            float arcSide = (float) Math.sin(t * Math.PI) * (54f * density);
            return linear + arcSide;
        }
        return linear;
    }

    private float interpolateBallY(float t) {
        float linear = ballFromY + (ballToY - ballFromY) * t;
        // Parabolic height arc over the net
        float arcLift = (float) Math.sin(t * Math.PI) * (64f * density);
        return linear - arcLift;
    }
}
