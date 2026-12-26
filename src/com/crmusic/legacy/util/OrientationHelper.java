package com.crmusic.legacy.util;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.os.Build;

public final class OrientationHelper {

    private OrientationHelper() {
    }

    public static void apply(Activity activity) {
        if (activity == null) return;
        try {
            boolean allow = activity.getSharedPreferences("crmusic_prefs", Context.MODE_PRIVATE)
                    .getBoolean("landscape", true);
            int target = allow
                    ? ActivityInfo.SCREEN_ORIENTATION_SENSOR
                    : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;

            if (activity.getRequestedOrientation() != target) {
                activity.setRequestedOrientation(target);
            }
        } catch (Throwable ignored) {

        }
    }
}
