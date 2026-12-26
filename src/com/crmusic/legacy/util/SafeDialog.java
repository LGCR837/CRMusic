package com.crmusic.legacy.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.util.Log;
import android.widget.Toast;

public final class SafeDialog {

    private static final String TAG = "CRMusic";

    private SafeDialog() {
    }

    public static boolean show(AlertDialog.Builder builder, CharSequence fallbackText) {
        if (builder == null) return false;

        try {
            AlertDialog d = builder.show();
            apply(d, null);
            return true;
        } catch (Throwable t1) {
            Log.w(TAG, "dialog.show() failed, retry: " + t1);
        }

        try {
            AlertDialog d = builder.show();
            apply(d, null);
            return true;
        } catch (Throwable t2) {
            Log.w(TAG, "dialog.show() retry failed: " + t2);
        }
        return false;
    }

    public static boolean showWith(Context ctx, Configurer configurer, CharSequence fallbackText) {
        if (ctx == null || configurer == null) return false;
        if (ctx instanceof Activity && !isAlive((Activity) ctx)) return false;

        try {
            AlertDialog.Builder b = new AlertDialog.Builder(ctx);
            configurer.configure(b);
            AlertDialog d = b.show();
            apply(d, ctx);
            return true;
        } catch (RuntimeException t1) {
            Log.w(TAG, "SafeDialog default failed, retry Holo", t1);
        }

        if (Sdk.VER >= 11) {
            try {
                AlertDialog.Builder b2 = new AlertDialog.Builder(ctx, AlertDialog.THEME_HOLO_LIGHT);
                configurer.configure(b2);
                AlertDialog d = b2.show();
                apply(d, ctx);
                return true;
            } catch (RuntimeException t2) {
                Log.w(TAG, "SafeDialog Holo failed", t2);
            }
        }

        toastFallback(ctx, fallbackText);
        return false;
    }

    public interface Configurer {
        void configure(AlertDialog.Builder builder);
    }

    private static void toastFallback(Context ctx, CharSequence fallbackText) {
        if (ctx == null || fallbackText == null || fallbackText.length() == 0) return;
        try {
            Toast.makeText(ctx, fallbackText, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {

        }
    }

    public static boolean showIfAlive(Activity activity, AlertDialog.Builder builder) {
        if (activity == null || builder == null) return false;
        if (!isAlive(activity)) {
            Log.w(TAG, "skip dialog: activity not alive (finishing/destroyed)");
            return false;
        }
        try {
            AlertDialog d = builder.show();
            apply(d, activity);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "showIfAlive failed: " + t);
            return false;
        }
    }

    private static void apply(AlertDialog d, Context ctx) {
        try {
            if (d == null) return;
            if (ctx == null) ctx = d.getContext();
            FocusUtil.applyToDialog(d, ctx);
        } catch (Throwable ignored) {
        }
    }

    public static boolean isAlive(Activity activity) {
        if (activity == null) return false;
        try {
            if (activity.isFinishing()) return false;
            if (Sdk.VER >= 17 && activity.isDestroyed()) return false;
        } catch (Throwable t) {
            return false;
        }
        return true;
    }
}
