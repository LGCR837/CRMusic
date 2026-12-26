package com.crmusic.legacy.util;

import android.app.Activity;

public final class PredictiveBack {

    public interface Action {
        boolean onBack();
    }

    public static void attach(Activity activity, Action action) {
        attach(activity, action, true);
    }

    static void attach(Activity activity, Action action, boolean animate) {
        attach(activity, action, animate, android.R.id.content);
    }

    public static void attach(Activity activity, Action action, boolean animate, int animViewId) {
        if (activity == null || action == null) return;
        if (Sdk.VER >= 34) {
            PredictiveBackV34.attach(activity, action, animate, animViewId);
        } else if (Sdk.VER >= 33) {
            PredictiveBackV33.attach(activity, action);
        }

    }

    static void finishIfNeeded(Activity activity, Action action, boolean consumed) {
        if (!consumed) {
            try {
                activity.finish();
            } catch (Throwable ignored) {
            }
        }
    }

    private PredictiveBack() {
    }
}
