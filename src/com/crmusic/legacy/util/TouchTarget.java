package com.crmusic.legacy.util;

import android.app.Activity;
import android.graphics.Rect;
import android.view.TouchDelegate;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

public final class TouchTarget {

    private static final int MIN_DP = 48;

    private static final int MAX_ANCESTOR_WALK = 4;

    private TouchTarget() {
    }

    public static void expand(final View target, final int extraDp) {
        if (target == null) return;
        try {
            target.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        applyNow(target, extraDp);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    public static void expand(View target) {
        expand(target, 0);
    }

    private static void applyNow(View target, int extraDp) {
        int w = target.getWidth();
        int h = target.getHeight();
        if (w <= 0 || h <= 0) return;

        float density = target.getResources().getDisplayMetrics().density;
        if (density <= 0) density = 1f;
        int minPx = (int) (MIN_DP * density);
        int extraPx = (int) (extraDp * density);

        int padX = Math.max(0, (minPx - w) / 2) + extraPx;
        int padY = Math.max(0, (minPx - h) / 2) + extraPx;
        if (padX == 0 && padY == 0) return;

        ViewParent p = target.getParent();
        for (int depth = 0; depth < MAX_ANCESTOR_WALK && p instanceof View; depth++) {
            View ancestor = (View) p;

            Rect hit = new Rect(0, 0, w, h);
            if (!(ancestor instanceof ViewGroup)) break;
            try {
                ((ViewGroup) ancestor).offsetDescendantRectToMyCoords(target, hit);
            } catch (Throwable t) {
                break;
            }

            Rect expanded = new Rect(
                    hit.left - padX,
                    hit.top - padY,
                    hit.right + padX,
                    hit.bottom + padY);

            Rect bounds = new Rect(0, 0, ancestor.getWidth(), ancestor.getHeight());
            if (expanded.intersect(bounds) && !expanded.isEmpty()) {

                if (expanded.width() > w || expanded.height() > h) {
                    ancestor.setTouchDelegate(new TouchDelegate(expanded, target));
                }
                return;
            }
            p = ancestor.getParent();
        }
    }

    public static void expandBackButton(Activity activity) {
        if (activity == null) return;
        try {
            expand(activity.findViewById(com.crmusic.legacy.R.id.btn_back));
        } catch (Throwable ignored) {
        }
    }
}
