package com.crmusic.legacy.util;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.util.DisplayMetrics;

public final class UiScale {

    public static final String KEY = "ui_scale";

    public static final String KEY_MODE = "ui_scale_mode";
    public static final String MODE_TEXT = "text";
    public static final String MODE_ALL = "all";

    private UiScale() {
    }

    public static String getMode(Context ctx) {
        String m = MODE_TEXT;
        try {
            m = ctx.getSharedPreferences("crmusic_prefs", Context.MODE_PRIVATE)
                    .getString(KEY_MODE, MODE_TEXT);
        } catch (Throwable ignored) {
        }
        return MODE_ALL.equals(m) ? MODE_ALL : MODE_TEXT;
    }

    public static void setMode(Context ctx, String mode) {
        try {
            ctx.getSharedPreferences("crmusic_prefs", Context.MODE_PRIVATE)
                    .edit().putString(KEY_MODE, MODE_ALL.equals(mode) ? MODE_ALL : MODE_TEXT).commit();
        } catch (Throwable ignored) {
        }
    }

    public static int getPercent(Context ctx) {
        int v = 100;
        try {
            v = ctx.getSharedPreferences("crmusic_prefs", Context.MODE_PRIVATE).getInt(KEY, 100);
        } catch (Throwable ignored) {
        }
        if (v < 50) v = 50;
        if (v > 200) v = 200;
        return v;
    }

    public static void setPercent(Context ctx, int percent) {
        if (percent < 50) percent = 50;
        if (percent > 200) percent = 200;
        try {
            ctx.getSharedPreferences("crmusic_prefs", Context.MODE_PRIVATE)
                    .edit().putInt(KEY, percent).commit();
        } catch (Throwable ignored) {
        }
    }

    private static final DisplayMetrics sBase = new DisplayMetrics();
    private static boolean sBaseCaptured = false;

    private static float sBaseFontScale = 1f;

    private static int sAppliedPercent = 100;

    private static boolean sAppliedInProcess = false;

    public static void captureBaseDensity(Context appCtx) {
        if (sBaseCaptured || appCtx == null) return;
        try {
            DisplayMetrics dm = appCtx.getResources().getDisplayMetrics();
            if (dm != null && dm.densityDpi > 0) {
                synchronized (sBase) {
                    if (!sBaseCaptured) {
                        copyMetrics(dm, sBase);
                        try {
                            float fs = appCtx.getResources().getConfiguration().fontScale;
                            if (fs > 0.1f && fs < 5f) sBaseFontScale = fs;
                        } catch (Throwable ignored) {
                        }
                        sBaseCaptured = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void copyMetrics(DisplayMetrics src, DisplayMetrics dst) {
        if (src == null || dst == null) return;
        dst.widthPixels = src.widthPixels;
        dst.heightPixels = src.heightPixels;
        dst.density = src.density;
        dst.scaledDensity = src.scaledDensity;
        dst.densityDpi = src.densityDpi;
        dst.xdpi = src.xdpi;
        dst.ydpi = src.ydpi;
    }

    public static int getAppliedPercent() {
        return sAppliedPercent;
    }

    public static void apply(Activity activity) {
        if (activity == null) return;
        try {

            if (sAppliedInProcess) return;

            int percent = getPercent(activity);

            if (!sBaseCaptured) captureBaseDensity(activity.getApplicationContext());
            if (!sBaseCaptured) return;

            sAppliedInProcess = true;
            sAppliedPercent = percent;

            if (percent == 100) return;

            final int baseDpi;
            final DisplayMetrics baseSnapshot = new DisplayMetrics();
            synchronized (sBase) {
                baseDpi = sBase.densityDpi;
                copyMetrics(sBase, baseSnapshot);
            }
            if (baseDpi <= 0) return;

            int scaled = (int) (baseDpi * percent / 100f);
            if (scaled <= 0) return;

            final float ratio = (float) scaled / (float) baseDpi;
            DisplayMetrics out = new DisplayMetrics();
            copyMetrics(baseSnapshot, out);

            Configuration cfg = new Configuration(activity.getResources().getConfiguration());
            if (MODE_ALL.equals(getMode(activity))) {

                out.densityDpi = scaled;
                out.density = baseSnapshot.density * ratio;
                out.scaledDensity = baseSnapshot.scaledDensity * ratio;
                cfg.densityDpi = scaled;
            } else {

                out.densityDpi = baseSnapshot.densityDpi;
                out.density = baseSnapshot.density;
                out.scaledDensity = baseSnapshot.scaledDensity;
                cfg.densityDpi = baseSnapshot.densityDpi;
                float baseFs = sBaseFontScale > 0.1f ? sBaseFontScale : 1f;
                float fs = baseFs * ratio;
                if (fs < 0.3f) fs = 0.3f;
                if (fs > 3f) fs = 3f;
                cfg.fontScale = fs;
            }

            activity.getResources().updateConfiguration(cfg, out);
        } catch (Throwable ignored) {

        }
    }
}
