package com.crmusic.legacy.util;

import android.app.Activity;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.ListView;
import android.widget.ScrollView;

public final class WheelScroll {

    private static final float ROW_RATIO = 1.2f;

    private static float pendingPx;
    private static java.lang.ref.WeakReference<View> lastTarget;

    private WheelScroll() {
    }

    public static boolean handle(Activity activity, MotionEvent ev) {
        if (activity == null || ev == null) return false;
        if (ev.getAction() != MotionEvent.ACTION_SCROLL) return false;
        float delta = axis(ev, MotionEvent.AXIS_VSCROLL);
        if (delta == 0f) delta = axis(ev, MotionEvent.AXIS_SCROLL);
        if (delta == 0f) delta = axis(ev, MotionEvent.AXIS_HSCROLL);
        if (delta == 0f) return false;

        View target = findTarget(activity);
        if (target == null) return false;

        View last = lastTarget == null ? null : lastTarget.get();
        if (last != target) {
            lastTarget = new java.lang.ref.WeakReference<View>(target);
            pendingPx = 0f;
        }
        float unit = unitPx(target);

        pendingPx += -delta * unit * ROW_RATIO;

        if (pendingPx > unit * 6f) pendingPx = unit * 6f;
        else if (pendingPx < -unit * 6f) pendingPx = -unit * 6f;

        int dy = (int) pendingPx;
        if (dy == 0) return true;
        pendingPx -= dy;
        scrollBy(target, dy);
        return true;
    }

    private static float axis(MotionEvent ev, int which) {
        try {
            return ev.getAxisValue(which);
        } catch (Throwable ignored) {
            return 0f;
        }
    }

    private static float unitPx(View target) {
        int unit = -1;
        if (target instanceof ListView) {
            ListView lv = (ListView) target;
            View c = lv.getChildCount() > 0 ? lv.getChildAt(0) : null;
            unit = c != null && c.getHeight() > 0 ? c.getHeight() : -1;
        }
        if (unit <= 0) {
            float d = target.getResources().getDisplayMetrics().density;
            unit = (int) (44 * d);
        }
        return Math.max(1f, unit);
    }

    private static void scrollBy(View target, int dy) {
        if (target instanceof AbsListView) {
            AbsListView lv = (AbsListView) target;
            if (Sdk.VER >= 19) {

                lv.scrollListBy(dy);
            } else if (Sdk.VER >= 8) {

                lv.smoothScrollBy(dy, 1);
            } else if (lv instanceof ListView) {

                ListView list = (ListView) lv;
                int first = list.getFirstVisiblePosition();
                int count = list.getCount();
                int pos = dy > 0 ? Math.min(count - 1, first + 1) : Math.max(0, first - 1);
                if (pos >= 0 && pos < count) list.setSelectionFromTop(pos, 0);
            }
        } else if (target instanceof ScrollView) {

            target.scrollBy(0, dy);
        }
    }

    private static View findTarget(Activity activity) {
        try {
            View root = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (root == null) return null;
            return findIn(root);
        } catch (Throwable t) {
            return null;
        }
    }

    private static View findIn(View v) {
        if (v == null || v.getVisibility() != View.VISIBLE) return null;
        if (isScrollTarget(v)) {
            try {
                if (v.getWidth() > 0 && v.getHeight() > 0 && v.isShown()) {
                    Rect r = new Rect();
                    if (v.getGlobalVisibleRect(r) && r.width() > 0 && r.height() > 0) {
                        return v;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View r = findIn(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    private static boolean isScrollTarget(View v) {

        return (v instanceof AbsListView) || (v instanceof ScrollView);
    }
}
