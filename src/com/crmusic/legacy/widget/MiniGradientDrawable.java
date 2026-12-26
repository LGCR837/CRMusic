package com.crmusic.legacy.widget;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

public class MiniGradientDrawable extends Drawable {

    private static final long GLOW_PERIOD_MS = 7000L;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint coverPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Matrix matrix = new Matrix();

    private int bgColor = 0xFFFFFFFF;
    private int strokeColor = 0x22000000;
    private int[] palette;
    private boolean darkMode;
    private int g1, g2, g3;

    private Bitmap srcCover;
    private Bitmap cover;
    private boolean coverDirty;

    private boolean glowOn;
    private float glowPhase;
    private float bandWidth;
    private Shader glowShader;

    private boolean hasGradient;
    private boolean rounded = true;
    private boolean pressed;

    private boolean pressFeedback = true;
    private int pressColor = 0x12000000;

    public MiniGradientDrawable(int bgColor, int strokeColor) {
        this.bgColor = bgColor;
        this.strokeColor = strokeColor;
        bgPaint.setColor(bgColor);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(1f);
        strokePaint.setColor(strokeColor);
    }

    public void setThemeColors(int bgColor, int strokeColor, boolean darkMode) {
        this.bgColor = bgColor;
        this.strokeColor = strokeColor;
        this.darkMode = darkMode;
        strokePaint.setColor(strokeColor);

        pressColor = darkMode ? 0x24FFFFFF : 0x10000000;
        buildGradient();
        invalidateSelf();
    }

    public void setPalette(int[] colors) {
        this.palette = colors;
        buildGradient();
        invalidateSelf();
    }

    public void setCover(Bitmap bitmap) {
        this.srcCover = bitmap;
        this.coverDirty = true;
        invalidateSelf();
    }

    public void setGlowEnabled(boolean on) {
        if (glowOn == on) return;
        glowOn = on;
        invalidateSelf();
    }

    public boolean isGlowEnabled() {
        return glowOn;
    }

    public void setPressFeedbackEnabled(boolean on) {
        if (pressFeedback == on) return;
        pressFeedback = on;
        invalidateSelf();
    }

    public void setRounded(boolean on) {
        if (rounded == on) return;
        rounded = on;
        coverDirty = true;
        invalidateSelf();
    }

    public void setGlowPhase(float phase) {
        glowPhase = phase - (float) Math.floor(phase);
        invalidateSelf();
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        rect.set(bounds);
        coverDirty = true;
        buildGradient();
        buildGlow();
    }

    private void buildGradient() {
        int w = (int) rect.width();
        int h = (int) rect.height();
        if (w <= 0 || h <= 0) {
            hasGradient = false;
            bgPaint.setShader(null);
            bgPaint.setColor(bgColor);
            return;
        }
        if (palette == null || palette.length == 0) {
            hasGradient = false;
            bgPaint.setShader(null);
            bgPaint.setColor(bgColor);
            return;
        }
        g1 = tone(palette[0]);
        g2 = tone(palette.length > 1 ? palette[1] : palette[0]);
        g3 = tone(palette.length > 2 ? palette[2] : palette[0]);
        LinearGradient lg = new LinearGradient(rect.left, rect.top, rect.right, rect.top,
                new int[] { g1, g2, g3 }, new float[] { 0f, 0.55f, 1f }, Shader.TileMode.CLAMP);
        bgPaint.setShader(lg);
        hasGradient = true;
    }

    private void buildGlow() {
        int w = (int) rect.width();
        int h = (int) rect.height();
        if (w <= 0 || h <= 0) {
            glowShader = null;
            bandWidth = 0;
            return;
        }

        bandWidth = w * 0.42f;
        glowShader = new LinearGradient(0, 0, bandWidth, 0,
                new int[] { 0x00FFFFFF, 0x38FFFFFF, 0x00FFFFFF },
                new float[] { 0f, 0.5f, 1f }, Shader.TileMode.CLAMP);
        glowPaint.setShader(glowShader);
    }

    @Override
    public void draw(Canvas canvas) {
        if (rect.width() <= 0 || rect.height() <= 0) return;

        drawShape(canvas, bgPaint);

        if (srcCover != null) {
            if (coverDirty) renderCover();
            if (cover != null) canvas.drawBitmap(cover, rect.left, rect.top, coverPaint);
        }

        if (glowOn && glowShader != null && bandWidth > 0) {
            float travel = rect.width() + bandWidth;
            matrix.setTranslate(rect.left - bandWidth + glowPhase * travel, 0);
            glowShader.setLocalMatrix(matrix);
            drawShape(canvas, glowPaint);
        }

        if (pressed && pressFeedback) {
            pressPaint.setColor(pressColor);
            drawShape(canvas, pressPaint);
        }
    }

    private void drawShape(Canvas canvas, Paint paint) {
        if (rounded) {
            canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint);
        } else {
            canvas.drawRect(rect, paint);
        }
    }

    private void renderCover() {
        coverDirty = false;
        if (cover != null) {
            cover.recycle();
            cover = null;
        }
        Bitmap src = srcCover;
        int size = (int) rect.height();
        if (src == null || src.isRecycled() || size <= 0) return;

        Bitmap out = null;
        try {
            out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);

            if (rounded) {
                float r = size / 2f;
                Path clip = new Path();
                clip.addRoundRect(new RectF(0, 0, size, size),
                        new float[] { r, r, 0, 0, 0, 0, r, r }, Path.Direction.CW);
                c.clipPath(clip);
            }

            int sw = src.getWidth(), sh = src.getHeight();
            int side = Math.min(sw, sh);
            Rect sRect = new Rect((sw - side) / 2, (sh - side) / 2,
                    (sw - side) / 2 + side, (sh - side) / 2 + side);
            Rect fRect = new Rect(0, 0, size, size);
            c.drawBitmap(src, sRect, fRect, coverPaint);

            Paint fade = new Paint(Paint.ANTI_ALIAS_FLAG);
            fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            fade.setShader(new LinearGradient(size * 0.42f, 0, size, 0,
                    0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, size, size, fade);

            cover = out;
        } catch (Throwable t) {

            if (out != null && out != cover) {
                try { out.recycle(); } catch (Throwable ignored) { }
            }
            cover = null;
        }
    }

    private int tone(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[1] = Math.min(hsv[1], darkMode ? 0.58f : 0.34f);
        if (darkMode) {
            if (hsv[2] < 0.20f) hsv[2] = 0.20f;
            if (hsv[2] > 0.42f) hsv[2] = 0.42f;
        } else {

            if (hsv[2] < 0.86f) hsv[2] = 0.86f;
            if (hsv[2] > 0.99f) hsv[2] = 0.99f;
        }
        return blend(Color.HSVToColor(hsv), bgColor, darkMode ? 0.18f : 0.40f);
    }

    private static int blend(int a, int b, float ratio) {
        float ia = 1f - ratio;
        int r = (int) (Color.red(a) * ia + Color.red(b) * ratio);
        int g = (int) (Color.green(a) * ia + Color.green(b) * ratio);
        int bl = (int) (Color.blue(a) * ia + Color.blue(b) * ratio);
        return Color.argb(255, r, g, bl);
    }

    public static float glowStep(long frameMs) {
        return (float) frameMs / (float) GLOW_PERIOD_MS;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean p = false;
        for (int i = 0; i < state.length; i++) {
            if (state[i] == android.R.attr.state_pressed) { p = true; break; }
        }
        if (p != pressed) {
            pressed = p;
            invalidateSelf();
        }
        return true;
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    public void setAlpha(int alpha) {
        bgPaint.setAlpha(alpha);
        coverPaint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        bgPaint.setColorFilter(cf);
        coverPaint.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    public boolean hasGradient() {
        return hasGradient;
    }

    public void release() {
        srcCover = null;
        if (cover != null) {
            try { cover.recycle(); } catch (Throwable ignored) { }
            cover = null;
        }
    }
}
