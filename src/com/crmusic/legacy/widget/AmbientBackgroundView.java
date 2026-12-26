package com.crmusic.legacy.widget;

import com.crmusic.legacy.util.Sdk;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

public class AmbientBackgroundView extends View {

    private static final int[] DEFAULT_COLORS = { 0xFFFF5B6E, 0xFF4D8BFF, 0xFFFFC857 };

    private int[] accentColors = DEFAULT_COLORS;
    private boolean gradientEnabled = false;
    private boolean blobsOn = false;
    private boolean darkMode = false;
    private boolean gradientDirty = true;

    private static final int MASK_PEAK = 200;

    private Bitmap blobMask;
    private final Rect maskSrc = new Rect();
    private final RectF blobDst = new RectF();
    private final int[] blobColors = new int[3];
    private final int[] blobFilterColor = { -1, -1, -1 };
    private final PorterDuffColorFilter[] blobFilters = new PorterDuffColorFilter[3];
    private boolean blobColorsDirty = true;

    private final Paint basePaint = new Paint();
    private final Paint blobPaint = new Paint();
    private boolean animRunning = false;

    private final Runnable anim = new Runnable() {
        @Override
        public void run() {
            if (!blobsOn || getVisibility() != VISIBLE || getWindowToken() == null) {
                animRunning = false;
                return;
            }
            invalidate();
            scheduleNextFrame();
        }
    };

    private void scheduleNextFrame() {
        if (Sdk.VER >= 16) {
            AmbientFrameV16.schedule(this, anim);
        } else {
            postDelayed(anim, 33);
        }
    }

    public AmbientBackgroundView(Context context) {
        super(context);
        init();
    }

    public AmbientBackgroundView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        basePaint.setAntiAlias(true);
        basePaint.setDither(true);
        blobPaint.setAntiAlias(true);
        blobPaint.setFilterBitmap(true);
        setWillNotDraw(false);
    }

    private static int frameDelay() {

        return Sdk.VER >= 16 ? 16 : 33;
    }

    public void setAccentColors(int[] colors) {
        if (colors == null || colors.length < 3) return;
        accentColors = colors;
        gradientDirty = true;
        blobColorsDirty = true;
        invalidate();
    }

    public void setGradientEnabled(boolean enabled) {
        if (gradientEnabled == enabled) return;
        gradientEnabled = enabled;
        gradientDirty = true;
        invalidate();
    }

    public void setBlobs(boolean on) {
        if (blobsOn == on) return;
        blobsOn = on;
        if (on) {
            scheduleFrame();
        } else {
            stopFrame();
            invalidate();
        }
    }

    public void setDarkMode(boolean dark) {
        if (darkMode == dark) return;
        darkMode = dark;
        gradientDirty = true;
        blobColorsDirty = true;
        invalidate();
    }

    public int getGradientStartColor() {
        if (!gradientEnabled) return 0;
        return variantColor(0);
    }

    public int getGradientEndColor() {
        if (!gradientEnabled) return 0;
        return variantColor(2);
    }

    public int colorAtY(float y) {
        int h = getHeight();
        if (h <= 0 || !gradientEnabled) return 0;
        float t = y / h;
        if (t < 0f) t = 0f;
        if (t > 1f) t = 1f;
        if (t <= 0.52f) return lerpColor(variantColor(0), variantColor(1), t / 0.52f);
        return lerpColor(variantColor(1), variantColor(2), (t - 0.52f) / 0.48f);
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        if (visibility == VISIBLE) scheduleFrame();
        else stopFrame();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        scheduleFrame();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopFrame();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) scheduleFrame();
        else stopFrame();
    }

    private void scheduleFrame() {
        if (animRunning || !blobsOn) return;
        if (getVisibility() != VISIBLE || getWindowToken() == null) return;
        animRunning = true;
        scheduleNextFrame();
    }

    private void stopFrame() {
        removeCallbacks(anim);
        animRunning = false;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        gradientDirty = true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (gradientEnabled) {
            if (gradientDirty) {
                rebuildGradient(w, h);
                gradientDirty = false;
            }
            canvas.drawRect(0, 0, w, h, basePaint);
        }
        if (blobsOn) {
            drawBlobs(canvas, w, h);
        }
    }

    private void rebuildGradient(int w, int h) {
        int[] c = { variantColor(0), variantColor(1), variantColor(2) };
        float[] stops = { 0f, 0.52f, 1.0f };
        basePaint.setShader(new LinearGradient(0, 0, 0, h, c, stops, Shader.TileMode.CLAMP));
    }

    private int variantColor(int i) {
        int c = accentColors[i];
        if (darkMode) return darkVariant(c);
        float k = i == 0 ? 0.62f : (i == 1 ? 0.70f : 0.76f);
        return towardWhite(c, k);
    }

    private static int lerpColor(int a, int b, float f) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = ar + Math.round((br - ar) * f);
        int g = ag + Math.round((bg - ag) * f);
        int bl = ab + Math.round((bb - ab) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private void drawBlobs(Canvas canvas, int w, int h) {
        Bitmap mask = ensureBlobMask(maskSizeFor(Math.min(w, h)));
        if (mask == null) return;

        if (blobColorsDirty) {
            for (int i = 0; i < 3; i++) {
                blobColors[i] = darkMode ? darkVariant(accentColors[i]) : accentColors[i];
                if (blobFilterColor[i] != blobColors[i]) {
                    blobFilters[i] = new PorterDuffColorFilter(blobColors[i], PorterDuff.Mode.SRC_IN);
                    blobFilterColor[i] = blobColors[i];
                }
            }
            blobColorsDirty = false;
        }

        float t = SystemClock.uptimeMillis() / 1000f;
        float min = Math.min(w, h);
        for (int i = 0; i < 4; i++) {
            float ph = i * 1.37f;

            float s = (0.55f + 0.06f * i) * t;
            float cx = w * (0.18f + 0.21f * i)
                    + (float) Math.sin(ph + s) * w * (0.11f + 0.02f * i);
            float cy = h * (0.22f + 0.18f * (i % 3))
                    + (float) Math.cos(ph + 0.82f * s) * h * (0.09f + 0.024f * (i % 2));
            float r = (0.44f + 0.028f * i) * min
                    * (0.88f + 0.12f * (float) Math.sin(1.35f * s + ph));
            float ry = (0.62f + 0.14f * (i % 2)) * r;
            float rot = (13f + 3.8f * i) * (float) Math.sin(0.45f * s + ph);
            int alpha = 68 + i * 12 + Math.round((float) Math.sin(1.1f * s + ph) * 16f);

            float hx = 0.52f * r;
            float hy = 0.52f * ry;
            canvas.save();
            canvas.rotate(rot, cx, cy);
            canvas.translate(cx, cy);
            blobPaint.setColorFilter(blobFilters[i % 3]);
            blobPaint.setAlpha(alpha);
            blobDst.set(-hx, -hy, hx, hy);
            canvas.drawBitmap(mask, maskSrc, blobDst, blobPaint);
            canvas.restore();
        }
    }

    private static int maskSizeFor(int minSide) {

        return minSide <= 600 ? 128 : 256;
    }

    private Bitmap ensureBlobMask(int n) {
        if (blobMask != null && blobMask.getWidth() == n) return blobMask;
        final int half = n / 2;
        final float inner = 0.42f;

        final float innerA = 68f / 120f;
        int[] px = new int[n * n];
        int seed = 20261212;
        for (int y = 0; y < n; y++) {
            float dy = (y + 0.5f - half) / half;
            for (int x = 0; x < n; x++) {
                float dx = (x + 0.5f - half) / half;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                int a = 0;
                if (d < 1f) {
                    float f = d <= inner
                            ? 1f - (1f - innerA) * (d / inner)
                            : innerA * (1f - (d - inner) / (1f - inner));
                    seed = seed * 1103515245 + 12345;

                    int jitter = ((seed >>> 16) & 0xF) - 7;
                    a = (int) (f * MASK_PEAK + 0.5f) + jitter;
                    if (a < 0) a = 0;
                    else if (a > MASK_PEAK) a = MASK_PEAK;
                }
                px[y * n + x] = (a << 24) | 0x00FFFFFF;
            }
        }
        try {
            blobMask = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888);
            maskSrc.set(0, 0, n, n);
        } catch (Throwable e) {
            blobMask = null;
        }
        return blobMask;
    }

    private static int towardWhite(int color, float k) {
        int r = Math.round(((color >> 16) & 0xFF) * (1 - k) + 255 * k);
        int g = Math.round(((color >> 8) & 0xFF) * (1 - k) + 255 * k);
        int b = Math.round((color & 0xFF) * (1 - k) + 255 * k);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int darkVariant(int color) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(color, hsv);
        hsv[1] = clamp(hsv[1] * 0.78f, 0.20f, 0.70f);

        hsv[2] = clamp(hsv[2] * 0.42f, 0.16f, 0.36f);
        return android.graphics.Color.HSVToColor(0xFF, hsv);
    }

    private static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
