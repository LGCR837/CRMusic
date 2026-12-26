package com.crmusic.legacy.util;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.animation.Animation;
import android.view.animation.Transformation;
import android.widget.ProgressBar;

import com.crmusic.legacy.R;

public final class LoadingSpinner {

    private static final int SIZE_DP = 70;
    private static final float STROKE_DP = 4f;
    private static final long ROTATE_MS = 1100;
    private static final float SWEEP_BASE = 180f;
    private static final float SWEEP_AMP = 90f;
    private static final float SWEEP_PERIOD_S = 1.6f;

    private LoadingSpinner() { }

    public static void apply(ProgressBar bar) {
        if (bar == null) return;
        try {
            float density = bar.getResources().getDisplayMetrics().density;
            ArcRingDrawable d = newRing(bar.getContext(),
                    SIZE_DP * density, STROKE_DP * density);
            bar.setIndeterminateDrawable(d);
        } catch (Throwable t) {

        }
    }

    public static void startOn(android.view.View v) {
        if (v == null) return;
        try {
            if (v.getAnimation() != null) return;
            ArcRingDrawable d = findRing(v);
            if (d == null) return;
            v.startAnimation(newDrive(d));
        } catch (Throwable t) {
        }
    }

    public static void stopOn(android.view.View v) {
        if (v == null) return;
        try {
            v.clearAnimation();
        } catch (Throwable t) {
        }
    }

    public static void showOn(android.widget.ImageView iv, float sizeDp, float strokeDp) {
        if (iv == null) return;
        try {
            if (!(iv.getDrawable() instanceof ArcRingDrawable)) {
                iv.setImageDrawable(newRing(iv.getContext(),
                        sizeDp * density(iv), strokeDp * density(iv)));
            }
            startOn(iv);
        } catch (Throwable t) {
        }
    }

    private static ArcRingDrawable findRing(android.view.View v) {
        android.graphics.drawable.Drawable d = null;
        if (v instanceof ProgressBar) d = ((ProgressBar) v).getIndeterminateDrawable();
        else if (v instanceof android.widget.ImageView) d = ((android.widget.ImageView) v).getDrawable();
        return (d instanceof ArcRingDrawable) ? (ArcRingDrawable) d : null;
    }

    private static float density(android.view.View v) {
        return v.getResources().getDisplayMetrics().density;
    }

    private static ArcRingDrawable newRing(android.content.Context c, float sizePx, float strokePx) {
        return new ArcRingDrawable(ThemeColors.get(c, R.attr.accent), strokePx, Math.round(sizePx));
    }

    private static Animation newDrive(final ArcRingDrawable d) {
        Animation drive = new Animation() {
            private long t0;

            @Override
            protected void applyTransformation(float interpolatedTime, Transformation t) {
                long now = SystemClock.uptimeMillis();
                if (t0 == 0) t0 = now;
                float el = (now - t0) / 1000f;
                float rotation = (el * 360f / (ROTATE_MS / 1000f)) % 360f;
                float sweep = SWEEP_BASE + SWEEP_AMP
                        * (float) Math.sin(el * 2 * Math.PI / SWEEP_PERIOD_S);
                d.setPhase(rotation, sweep);
            }
        };
        drive.setDuration(1000);
        drive.setRepeatCount(Animation.INFINITE);
        return drive;
    }

    private static final class ArcRingDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private final float stroke;
        private final int size;
        private float rotation;
        private float sweep = SWEEP_BASE;

        ArcRingDrawable(int color, float stroke, int size) {
            this.stroke = stroke;
            this.size = size;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(stroke);
            paint.setColor(color);
        }

        void setPhase(float rotation, float sweep) {
            this.rotation = rotation;
            this.sweep = sweep;
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            float d = (size > 0) ? Math.min(size, Math.min(w, h)) : Math.min(w, h);
            float r = (d - stroke) / 2f;
            if (r <= 0) return;
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            oval.set(cx - r, cy - r, cx + r, cy + r);

            float mid = -90f + rotation;
            canvas.drawArc(oval, mid - sweep / 2f, sweep, false, paint);
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
