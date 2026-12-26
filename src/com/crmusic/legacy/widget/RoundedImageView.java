package com.crmusic.legacy.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.util.AttributeSet;
import android.widget.ImageView;

public class RoundedImageView extends ImageView {

    private static final float RADIUS_DP = 6f;

    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float radius;
    private final boolean clipSupported;
    private boolean circle;

    public void setCircle(boolean on) {
        if (circle != on) {
            circle = on;
            invalidate();
        }
    }

    public RoundedImageView(Context context) {
        this(context, null);
    }

    public RoundedImageView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public RoundedImageView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        radius = RADIUS_DP * context.getResources().getDisplayMetrics().density;
        clipSupported = Build.VERSION.SDK_INT >= 18;
    }

    @Override
    public void draw(Canvas canvas) {
        if (!clipSupported || radius <= 0) {
            super.draw(canvas);
            return;
        }

        float r = circle ? Math.min(getWidth(), getHeight()) / 2f : radius;
        if (r <= 0) {
            super.draw(canvas);
            return;
        }
        rect.set(0, 0, getWidth(), getHeight());
        path.reset();
        path.addRoundRect(rect, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(path);
        super.draw(canvas);
        canvas.restore();
    }
}
