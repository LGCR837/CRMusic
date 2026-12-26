package com.crmusic.legacy.widget;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.ImageButton;

public class TransitionButton extends ImageButton {

    private static final int TRANSITION_MS = 150;

    public TransitionButton(Context context) {
        super(context);
    }

    public TransitionButton(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public TransitionButton(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        Drawable bg = getBackground();
        if (bg instanceof TransitionDrawable) {
            TransitionDrawable td = (TransitionDrawable) bg;
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    td.startTransition(TRANSITION_MS);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    td.reverseTransition(TRANSITION_MS);
                    break;
            }
        }
        return super.onTouchEvent(event);
    }
}
