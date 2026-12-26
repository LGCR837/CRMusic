package com.crmusic.legacy.widget;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;
import android.widget.ListView;

public final class SafeListView extends ListView {
    public SafeListView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public boolean requestChildRectangleOnScreen(View child, Rect rectangle, boolean immediate) {
        try {
            return super.requestChildRectangleOnScreen(child, rectangle, immediate);
        } catch (NullPointerException e) {
            StackTraceElement[] stack = e.getStackTrace();
            if (stack.length == 0 || !"android.widget.ListView".equals(stack[0].getClassName())
                    || !"scrollListItemsBy".equals(stack[0].getMethodName())) throw e;
            return false;
        }
    }
}
