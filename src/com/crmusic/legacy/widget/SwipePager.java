package com.crmusic.legacy.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.os.Build;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Scroller;

public class SwipePager extends ViewGroup {

    public interface OnPageChanged {
        void onPageChanged(int index);
    }

    private static final float MIN_ALPHA = 0.86f;
    private static final float MIN_SCALE = 0.92f;
    private static final float PARALLAX_RATIO = 0.12f;
    private static final int SNAP_DURATION = 260;

    private final Scroller scroller;
    private final int touchSlop;
    private final int minFlingVelocity;
    private final int maxFlingVelocity;

    private VelocityTracker velocity;
    private float downX;
    private float downY;
    private float lastX;
    private boolean dragging;

    private int currentPage = 0;
    private int pendingPage = 0;
    private OnPageChanged listener;
    private PageAnim anim;

    public SwipePager(Context context) {
        this(context, null);
    }

    public SwipePager(Context context, AttributeSet attrs) {
        super(context, attrs);
        scroller = new Scroller(context);
        ViewConfiguration vc = ViewConfiguration.get(context);
        touchSlop = vc.getScaledTouchSlop();
        minFlingVelocity = vc.getScaledMinimumFlingVelocity();
        maxFlingVelocity = vc.getScaledMaximumFlingVelocity();
        if (Build.VERSION.SDK_INT >= 11) {
            anim = new PageAnim11();
        }
        setWillNotDraw(true);
    }

    public void setOnPageChangedListener(OnPageChanged l) {
        listener = l;
    }

    public int getCurrentItem() {
        return currentPage;
    }

    public void setCurrentItem(int index, boolean smooth) {
        int n = getChildCount();
        if (n == 0) {
            pendingPage = index;
            return;
        }
        if (index < 0) index = 0;
        if (index > n - 1) index = n - 1;
        pendingPage = index;

        int w = getWidth();
        if (w <= 0) {

            currentPage = index;
            return;
        }
        int target = index * w;
        if (smooth) {
            scroller.startScroll(getScrollX(), 0, target - getScrollX(), 0, SNAP_DURATION);
            invalidate();
        } else {
            scroller.abortAnimation();
            scrollTo(target, 0);
        }
        if (index != currentPage) {
            currentPage = index;
            if (listener != null) listener.onPageChanged(index);
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(width, height);

        int cw = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
        int ch = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
        int n = getChildCount();
        for (int i = 0; i < n; i++) {
            getChildAt(i).measure(cw, ch);
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;
        int n = getChildCount();
        for (int i = 0; i < n; i++) {
            getChildAt(i).layout(i * w, 0, (i + 1) * w, h);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0) {
            int page = pendingPage;
            if (page < 0) page = 0;
            if (page > getChildCount() - 1) page = getChildCount() - 1;
            scrollTo(page * w, 0);
            currentPage = page;
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (getChildCount() <= 1) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = ev.getX();
                downY = ev.getY();
                dragging = false;
                scroller.abortAnimation();
                return false;
            case MotionEvent.ACTION_MOVE: {
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;

                if (!dragging && Math.abs(dx) > touchSlop
                        && Math.abs(dx) > Math.abs(dy) * 1.3f) {
                    dragging = true;
                    lastX = ev.getX();
                    if (velocity == null) velocity = VelocityTracker.obtain();
                    velocity.addMovement(ev);
                    return true;
                }
                break;
            }
            default:
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (getChildCount() <= 1) return false;
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(ev);

        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = ev.getX();
                downY = ev.getY();
                scroller.abortAnimation();
                return true;

            case MotionEvent.ACTION_MOVE: {
                float dx = lastX - ev.getX();
                int sx = getScrollX() + (int) dx;
                int max = (getChildCount() - 1) * getWidth();
                if (sx < 0) sx = 0;
                if (sx > max) sx = max;
                scrollTo(sx, 0);
                lastX = ev.getX();
                return true;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                int page;
                float vx = 0;
                if (velocity != null) {
                    velocity.computeCurrentVelocity(1000, maxFlingVelocity);
                    vx = velocity.getXVelocity();
                }
                int w = getWidth();
                if (Math.abs(vx) > minFlingVelocity) {

                    page = vx < 0 ? currentPage + 1 : currentPage - 1;
                } else {
                    page = (getScrollX() + w / 2) / Math.max(1, w);
                }
                setCurrentItem(page, true);
                releaseVelocity();
                return true;
            }
        }
        return true;
    }

    private void releaseVelocity() {
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), 0);
            postInvalidate();
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (anim != null) {
            int w = getWidth();
            int n = getChildCount();
            if (w > 0) {
                for (int i = 0; i < n; i++) {
                    float position = (getScrollX() - i * w) / (float) w;
                    anim.apply(getChildAt(i), position, w);
                }
            }
        }
        super.dispatchDraw(canvas);
    }

    private interface PageAnim {
        void apply(View page, float position, int width);
    }

    private static final class PageAnim11 implements PageAnim {
        @Override
        public void apply(View page, float position, int width) {
            float abs = Math.abs(position);
            if (abs >= 1f) {

                page.setAlpha(1f);
                page.setScaleX(1f);
                page.setScaleY(1f);
                page.setTranslationX(0f);
                return;
            }
            page.setPivotX(width * 0.5f);
            page.setPivotY(page.getHeight() * 0.5f);
            page.setAlpha(1f - (1f - MIN_ALPHA) * abs);
            float scale = 1f - (1f - MIN_SCALE) * abs;
            page.setScaleX(scale);
            page.setScaleY(scale);
            page.setTranslationX(-position * width * PARALLAX_RATIO);
        }
    }
}
