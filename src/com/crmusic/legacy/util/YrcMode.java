package com.crmusic.legacy.util;

import android.content.Context;

import com.crmusic.legacy.R;

public final class YrcMode {

    public static final String KEY = "lyric_word_mode";

    public static final String ALWAYS = "always";
    public static final String REAL = "real";
    public static final String FAKE = "fake";
    public static final String OFF = "off";

    public static final String[] KEYS = {ALWAYS, REAL, FAKE, OFF};
    public static final int[] NAME_RES = {
            R.string.yrc_mode_always,
            R.string.yrc_mode_real,
            R.string.yrc_mode_fake,
            R.string.yrc_mode_off
    };

    private YrcMode() {
    }

    public static String get(Context c) {
        if (c == null) return ALWAYS;
        try {
            String v = c.getSharedPreferences("crmusic_prefs", Context.MODE_PRIVATE)
                    .getString(KEY, ALWAYS);
            if (REAL.equals(v) || FAKE.equals(v) || OFF.equals(v)) return v;
            return ALWAYS;
        } catch (Throwable t) {
            return ALWAYS;
        }
    }

    public static void set(Context c, String mode) {
        if (c == null) return;
        try {
            c.getSharedPreferences("crmusic_prefs", Context.MODE_PRIVATE)
                    .edit().putString(KEY, mode == null ? ALWAYS : mode).commit();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isOff(Context c) {
        return OFF.equals(get(c));
    }

    public static boolean allowReal(Context c) {
        String m = get(c);
        return ALWAYS.equals(m) || REAL.equals(m);
    }

    public static boolean allowFake(Context c) {
        String m = get(c);
        return !REAL.equals(m) && !OFF.equals(m);
    }
}
