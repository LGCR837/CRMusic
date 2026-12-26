package com.crmusic.legacy.util;

import android.view.Window;

final class CutoutV30 {
    private CutoutV30() { }

    static void apply(Window w) {
        try {
            w.setDecorFitsSystemWindows(false);
        } catch (Throwable ignored) {
        }
    }
}
