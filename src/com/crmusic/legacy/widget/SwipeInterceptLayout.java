package com.crmusic.legacy.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

public class SwipeInterceptLayout extends FrameLayout {

    public interface OnSwipeListener {
        void onSwipeLeft();
        void onSwipeRight();
        void onScrollIntent();
    }

    private static final int LOCK_NONE = 0;
    private static final int LOCK_V = 1;
    private static final int LOCK_H = 2;

    private OnSwipeListener listener;

    private boolean horizontalEnabled = true;
    private int lock = LOCK_NONE;
    private boolean edgeExempt;
    private float downX, downY;
    private final int touchSlop;
    private final int edgePx;
    private final int flingThreshold;
    private VelocityTracker velocityTracker;

    public SwipeInterceptLayout(Context context) {
        this(context, null);
    }

    public SwipeInterceptLayout(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SwipeInterceptLayout(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        ViewConfiguration vc = ViewConfiguration.get(context);
        touchSlop = vc.getScaledTouchSlop();
        float density = context.getResources().getDisplayMetrics().density;
        edgePx = (int) (24 * density + 0.5f);
        flingThreshold = (int) (400 * density + 0.5f);
    }

    public void setOnSwipeListener(OnSwipeListener l) {
        listener = l;
    }

    public void setHorizontalEnabled(boolean enabled) {
        horizontalEnabled = enabled;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getAction()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                lock = LOCK_NONE;
                edgeExempt = ev.getX() < edgePx || ev.getX() > getWidth() - edgePx;
                if (velocityTracker == null) {
                    velocityTracker = VelocityTracker.obtain();
                } else {
                    velocityTracker.clear();
                }
                return false;

            case MotionEvent.ACTION_MOVE: {
                if (edgeExempt) return false;
                if (velocityTracker != null) velocityTracker.addMovement(ev);
                if (lock == LOCK_NONE) {
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (Math.abs(dx) < touchSlop && Math.abs(dy) < touchSlop) return false;
                    if (horizontalEnabled && Math.abs(dx) >= Math.abs(dy) * 1.3f) {
                        lock = LOCK_H;
                        return true;
                    }
                    lock = LOCK_V;
                }

                if (lock == LOCK_V && listener != null) listener.onScrollIntent();
                return lock == LOCK_H;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:

                releaseTracker();
                lock = LOCK_NONE;
                return false;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {

        switch (ev.getAction()) {
            case MotionEvent.ACTION_MOVE:
                if (velocityTracker != null) velocityTracker.addMovement(ev);
                return true;

            case MotionEvent.ACTION_UP: {
                if (velocityTracker != null) velocityTracker.addMovement(ev);
                float dx = ev.getX() - downX;
                float vx = 0;
                if (velocityTracker != null) {
                    velocityTracker.computeCurrentVelocity(1000,
                            ViewConfiguration.get(getContext()).getMaximumFlingVelocity());
                    vx = velocityTracker.getXVelocity();
                }
                releaseTracker();
                lock = LOCK_NONE;

                if (Math.abs(dx) > getWidth() / 4 || Math.abs(vx) > flingThreshold) {
                    boolean left = Math.abs(dx) > 1 ? dx < 0 : vx < 0;
                    if (listener != null) {
                        if (left) listener.onSwipeLeft();
                        else listener.onSwipeRight();
                    }
                }
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                releaseTracker();
                lock = LOCK_NONE;
                return true;
        }
        return true;
    }

    private void releaseTracker() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }
}
