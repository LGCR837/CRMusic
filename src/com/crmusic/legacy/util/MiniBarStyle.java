package com.crmusic.legacy.util;

import android.content.Context;

import com.crmusic.legacy.R;

public final class MiniBarStyle {
    public static final int FLOATING = 0;
    public static final int TIGHT = 1;
    public static final int CLASSIC = 2;

    private static final String PREFS = "crmusic_prefs";
    private static final String KEY_STYLE = "mini_player_style";
    private static final String KEY_DYNAMIC_COLOR = "mini_player_dynamic_color";

    private MiniBarStyle() {
    }

    public static int get(Context c) {
        if (c == null) return FLOATING;
        try {
            int v = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getInt(KEY_STYLE, FLOATING);
            return (v >= FLOATING && v <= CLASSIC) ? v : FLOATING;
        } catch (Throwable t) {
            return FLOATING;
        }
    }

    public static void set(Context c, int style) {
        if (c == null) return;
        if (style < FLOATING || style > CLASSIC) style = FLOATING;
        try {
            c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putInt(KEY_STYLE, style).commit();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isDynamicColor(Context c) {
        if (c == null) return true;
        try {
            return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean(KEY_DYNAMIC_COLOR, true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setDynamicColor(Context c, boolean on) {
        if (c == null) return;
        try {
            c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_DYNAMIC_COLOR, on).commit();
        } catch (Throwable ignored) {
        }
    }

    public static int labelRes(int style) {
        switch (style) {
            case TIGHT:
                return R.string.mini_style_tight;
            case CLASSIC:
                return R.string.mini_style_classic;
            default:
                return R.string.mini_style_floating;
        }
    }

    public static boolean isTop(int style) {
        return style == CLASSIC;
    }

    public static boolean autoHide(int style) {
        return style != CLASSIC;
    }

    public static boolean isRounded(int style) {
        return style == FLOATING;
    }
}
