package com.crmusic.legacy.util;

import android.content.Context;

public final class PlaybackSpeed {

    public static final float[] SPEEDS = {
            0.1f, 0.25f, 0.5f, 0.75f, 0.9f, 1.0f,
            1.1f, 1.2f, 1.5f, 2.0f, 3.0f, 5.0f
    };
    public static final float DEFAULT = 1.0f;

    private static final String PREFS = "crmusic_prefs";
    private static final String KEY_SPEED = "playback_speed";

    private static volatile boolean sRuntimeUnsupported;

    private PlaybackSpeed() {
    }

    public static boolean isSupported() {
        return Sdk.VER >= 23 && !sRuntimeUnsupported;
    }

    public static void markUnsupported() {
        sRuntimeUnsupported = true;
    }

    public static float get(Context ctx) {
        try {
            return normalize(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getFloat(KEY_SPEED, DEFAULT));
        } catch (Throwable t) {
            return DEFAULT;
        }
    }

    public static void save(Context ctx, float speed) {
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putFloat(KEY_SPEED, normalize(speed)).commit();
        } catch (Throwable ignored) {
        }
    }

    public static float normalize(float speed) {
        for (int i = 0; i < SPEEDS.length; i++) {
            if (Math.abs(SPEEDS[i] - speed) < 0.0001f) return SPEEDS[i];
        }
        return DEFAULT;
    }

    public static String label(float speed) {
        return Float.toString(normalize(speed)) + "x";
    }
}
