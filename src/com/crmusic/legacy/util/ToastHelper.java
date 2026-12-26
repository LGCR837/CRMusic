package com.crmusic.legacy.util;

import android.content.Context;
import android.widget.Toast;

public final class ToastHelper {

    private static Toast last;

    private ToastHelper() { }

    public static void show(Context context, CharSequence text, int duration) {
        if (context == null || text == null) return;
        try {
            if (last != null) last.cancel();
            last = Toast.makeText(context.getApplicationContext(), text, duration);
            last.show();
        } catch (Throwable ignored) {

        }
    }

    public static void show(Context context, int resId, int duration) {
        if (context == null) return;
        try {
            show(context, context.getString(resId), duration);
        } catch (Throwable ignored) {
        }
    }
}
