package com.crmusic.legacy.util;

import android.view.Window;
import android.view.WindowManager;

public final class CutoutV28 {
    private CutoutV28() { }

    public static void apply(Window w) {
        try {
            if (Sdk.VER >= 30) CutoutV30.apply(w);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        } catch (Throwable ignored) {
        }
    }
}
