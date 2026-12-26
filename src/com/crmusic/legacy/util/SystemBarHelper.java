package com.crmusic.legacy.util;

import android.app.Activity;
import android.os.Build;
import android.view.View;
import android.view.Window;

import com.crmusic.legacy.R;

public class SystemBarHelper {

    private static final int FLAG_TRANSLUCENT_STATUS = 0x04000000;
    private static final int FLAG_TRANSLUCENT_NAVIGATION = 0x08000000;
    private static final int FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS = 0x80000000;

    private static final int SYSTEM_UI_FLAG_LIGHT_STATUS_BAR = 0x2000;
    private static final int COLOR_TRANSPARENT = 0x00000000;

    private static final int COLOR_STATUS_BAR_FALLBACK = 0xFFF0EBF5;

    public static void setupSystemBars(Activity activity) {
        if (activity == null) return;
        if (Sdk.VER < 19) return;

        Window window = activity.getWindow();
        if (window == null) return;

        if (Sdk.VER >= 21) {
            int statusColor = ThemeColors.get(activity, R.attr.pageBg, COLOR_STATUS_BAR_FALLBACK);
            applyBars(activity, statusColor, COLOR_TRANSPARENT);
        } else {

            window.addFlags(FLAG_TRANSLUCENT_STATUS);
            window.addFlags(FLAG_TRANSLUCENT_NAVIGATION);
        }
    }

    public static void setBarsFromGradient(Activity activity, int topColor, int bottomColor) {
        if (activity == null || Sdk.VER < 21) return;
        if (topColor == 0) return;
        applyBars(activity, topColor, bottomColor);
    }

    private static void applyBars(Activity activity, int statusColor, int navColor) {
        Window window = activity.getWindow();
        if (window == null) return;

        window.addFlags(FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        try {
            window.setStatusBarColor(statusColor);
        } catch (Exception e) {   }
        try {
            window.setNavigationBarColor(navColor);
        } catch (Exception e) {   }

        if (Sdk.VER >= 29) {
            try {
                window.setNavigationBarContrastEnforced(false);
            } catch (Exception e) {   }
        }

        try {
            View decor = window.getDecorView();
            int ui = decor.getSystemUiVisibility();
            if (Sdk.VER >= 23) {
                if (isLightColor(statusColor)) ui |= SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                else ui &= ~SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            decor.setSystemUiVisibility(ui);
        } catch (Exception e) {   }
    }

    private static boolean isLightColor(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000 >= 128;
    }
}
