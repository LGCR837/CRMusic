package com.crmusic.legacy.widget;

import android.content.Context;
import android.os.Handler;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ListView;

public class DragListView extends ListView {

    public interface OnItemMoveListener {

        void onItemMove(int from, int to);

        void onMoveFinished();

        void onItemHold(int position);
    }

    private static final long LONG_PRESS_MS = 350;

    private OnItemMoveListener moveListener;
    private final Handler handler = new Handler();
    private boolean dragging;
    private boolean movedDuringDrag;
    private int dragPos = -1;
    private int dragStartPos = -1;
    private float downX, downY;
    private int touchSlop;

    private final Runnable startDrag = new Runnable() {
        @Override
        public void run() {
            if (dragPos < 0) return;
            dragging = true;
            movedDuringDrag = false;
            dragStartPos = dragPos;
            try {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            } catch (Throwable ignored) {
            }
        }
    };

    public DragListView(Context context, AttributeSet attrs) {
        super(context, attrs);
        try {
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        } catch (Throwable ignored) {
            touchSlop = 12;
        }
    }

    public void setOnItemMoveListener(OnItemMoveListener l) {
        this.moveListener = l;
    }

    public boolean isDragging() {
        return dragging;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                dragPos = pointToPosition((int) downX, (int) downY);
                dragging = false;
                handler.removeCallbacks(startDrag);
                if (dragPos >= 0) handler.postDelayed(startDrag, LONG_PRESS_MS);
                break;

            case MotionEvent.ACTION_MOVE: {
                float dy = Math.abs(ev.getY() - downY);
                float dx = Math.abs(ev.getX() - downX);
                if (!dragging) {

                    if (dy > touchSlop || dx > touchSlop) handler.removeCallbacks(startDrag);
                    break;
                }
                int over = pointToPosition((int) ev.getX(), (int) ev.getY());
                if (over >= 0 && over != dragPos && moveListener != null) {
                    moveListener.onItemMove(dragPos, over);
                    dragPos = over;
                    movedDuringDrag = true;
                }
                return true;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(startDrag);
                if (dragging) {
                    boolean noMove = !movedDuringDrag;
                    int startPos = dragStartPos;
                    dragging = false;
                    dragPos = -1;
                    dragStartPos = -1;
                    if (moveListener != null) {
                        if (noMove) moveListener.onItemHold(startPos);
                        else moveListener.onMoveFinished();
                    }
                    return true;
                }
                dragPos = -1;
                break;
        }
        return super.onTouchEvent(ev);
    }
}
