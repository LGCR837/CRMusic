package com.crmusic.legacy.util;

import android.content.Context;
import android.content.res.TypedArray;

import com.crmusic.legacy.R;

public class ThemeColors {

    private ThemeColors() { }

    public static int onAccent(Context context) {
        int c = get(context, R.attr.accent, 0xFF7C5CFF);
        int lum = (android.graphics.Color.red(c) * 299
                + android.graphics.Color.green(c) * 587
                + android.graphics.Color.blue(c) * 114) / 1000;
        return lum > 150 ? 0xFF000000 : 0xFFFFFFFF;
    }

    public static int get(Context context, int attr) {
        return get(context, attr, 0);
    }

    public static int get(Context context, int attr, int fallback) {
        if (context == null) return fallback;
        try {
            TypedArray a = context.obtainStyledAttributes(new int[] { attr });
            int color = a.getColor(0, fallback);
            a.recycle();
            return color;
        } catch (Exception e) {
            return fallback;
        }
    }
}
