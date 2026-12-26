package com.crmusic.legacy.util;

import android.os.Build;

public final class Sdk {

    public static final int VER = resolve();

    private static int resolve() {
        try {
            String s = Build.VERSION.SDK;
            if (s != null) {
                return Integer.parseInt(s.trim());
            }
        } catch (Throwable ignored) {
        }
        return 1;
    }

    public static final int API_1 = 1;
    public static final int API_4 = 4;
    public static final int API_5 = 5;
    public static final int API_8 = 8;
    public static final int API_11 = 11;
    public static final int API_14 = 14;
    public static final int API_16 = 16;
    public static final int API_21 = 21;
    public static final int API_23 = 23;
    public static final int API_26 = 26;
    public static final int API_29 = 29;
    public static final int API_33 = 33;

    private Sdk() {
    }
}
