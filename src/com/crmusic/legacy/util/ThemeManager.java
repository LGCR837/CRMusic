package com.crmusic.legacy.util;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import com.crmusic.legacy.R;
import com.crmusic.legacy.PlayerActivity;

import java.util.WeakHashMap;

public class ThemeManager {

    private static final String PREFS_NAME = "crmusic_prefs";
    private static final String KEY_THEME = "theme";

    public static final String KEY_BG_COLOR_EXTRACT = "bg_color_extract";

    public static final String KEY_VERSION_STAMP = "version_stamp";

    public static final String KEY_BG_AMBIENT_BLOBS = "bg_ambient_blobs";

    public static final String KEY_BG_CONTROLS_THEME = "bg_controls_theme";

    public static final String KEY_LYRIC_ANIM_MODE = "lyric_anim_mode";

    public static final String LYRIC_MODE_ELASTIC = "elastic";

    public static final String LYRIC_MODE_ELASTIC_LITE = "elastic_lite";

    public static final String LYRIC_MODE_ELASTIC_FLAT = "elastic_flat";

    public static final String LYRIC_MODE_EASE = "ease";
    public static final String LYRIC_MODE_CLASSIC = "classic";

    public static final String LYRIC_MODE_NONE = "none";

    public static final String[] LYRIC_MODE_KEYS = {
            LYRIC_MODE_ELASTIC, LYRIC_MODE_ELASTIC_LITE, LYRIC_MODE_ELASTIC_FLAT,
            LYRIC_MODE_EASE, LYRIC_MODE_CLASSIC, LYRIC_MODE_NONE
    };
    public static final int[] LYRIC_MODE_NAME_RES = {
            R.string.lyric_anim_elastic, R.string.lyric_anim_elastic_lite,
            R.string.lyric_anim_elastic_flat, R.string.lyric_anim_ease,
            R.string.lyric_anim_classic, R.string.lyric_anim_none
    };

    public static int lyricModeNameRes(String key) {
        for (int i = 0; i < LYRIC_MODE_KEYS.length; i++) {
            if (LYRIC_MODE_KEYS[i].equals(key)) return LYRIC_MODE_NAME_RES[i];
        }
        return R.string.lyric_anim_elastic;
    }

    public static final String KEY_LYRIC_ALIGN_PORTRAIT = "lyric_align_portrait";
    public static final String KEY_LYRIC_ALIGN_LANDSCAPE = "lyric_align_landscape";
    public static final String LYRIC_ALIGN_LEFT = "left";
    public static final String LYRIC_ALIGN_CENTER = "center";
    public static final String LYRIC_ALIGN_RIGHT = "right";
    public static final String[] LYRIC_ALIGN_KEYS = {
            LYRIC_ALIGN_LEFT, LYRIC_ALIGN_CENTER, LYRIC_ALIGN_RIGHT
    };
    public static final int[] LYRIC_ALIGN_NAME_RES = {
            R.string.lyric_align_left, R.string.lyric_align_center, R.string.lyric_align_right
    };

    public static String defaultLyricAlignPortrait() {
        return LYRIC_ALIGN_CENTER;
    }

    public static String defaultLyricAlignLandscape() {
        return LYRIC_ALIGN_LEFT;
    }

    public static int lyricAlignNameRes(String key) {
        for (int i = 0; i < LYRIC_ALIGN_KEYS.length; i++) {
            if (LYRIC_ALIGN_KEYS[i].equals(key)) return LYRIC_ALIGN_NAME_RES[i];
        }
        return R.string.lyric_align_center;
    }

    private static final int API_BOUNDARY = 14;

    public static String defaultLyricAnimMode() {
        return Sdk.VER >= API_BOUNDARY ? "elastic" : "classic";
    }

    public static boolean defaultAmbientBlobsOn() {
        return Sdk.VER >= API_BOUNDARY;
    }

    public static boolean defaultColorExtractOn() {
        return true;
    }

    public static boolean defaultControlsThemeOn() {
        return false;
    }

    public static final String THEME_PURPLE = "purple";
    public static final String THEME_GREEN = "green";
    public static final String THEME_BLUE = "blue";
    public static final String THEME_PINK = "pink";

    public static final String THEME_NEUTRAL = "neutral";

    public static final String THEME_SOFT = "soft";

    public static final String THEME_COFFEE = "coffee";

    public static final String[] HUE_KEYS = {
            THEME_PURPLE, THEME_GREEN, THEME_BLUE, THEME_PINK, THEME_NEUTRAL, THEME_SOFT, THEME_COFFEE
    };
    public static final int[] HUE_NAME_RES = {
            R.string.theme_purple, R.string.theme_green, R.string.theme_blue,
            R.string.theme_pink, R.string.theme_neutral, R.string.theme_soft, R.string.theme_coffee
    };

    public static final String[] ALL_KEYS = HUE_KEYS;
    public static final int[] ALL_NAME_RES = HUE_NAME_RES;

    private static String migrate(String t) {
        if (t == null || t.length() == 0) return THEME_SOFT;

        if ("dark".equals(t)) return "purple_dark";
        if ("bw".equals(t)) return THEME_NEUTRAL;
        if ("bw_dark".equals(t)) return "neutral_dark";
        if ("oled".equals(t)) return THEME_NEUTRAL;
        if ("oled_dark".equals(t)) return "neutral_dark";
        if ("plain".equals(t)) return THEME_NEUTRAL;
        if ("black".equals(t)) return "neutral_dark";

        if (isValidKey(t)) return t;

        for (int i = 0; i < HUE_KEYS.length; i++) {
            if (HUE_KEYS[i].equals(t)) return t;
        }
        return THEME_SOFT;
    }

    private static boolean isValidKey(String t) {
        for (int i = 0; i < HUE_KEYS.length; i++) {
            if (HUE_KEYS[i].equals(t)) return true;
            if ((HUE_KEYS[i] + "_dark").equals(t)) return true;
        }
        return false;
    }

    public static int nameResOf(String key) {
        String hue = key;
        if (hue != null && hue.endsWith("_dark")) hue = hue.substring(0, hue.length() - 5);
        if ("dark".equals(hue)) hue = THEME_PURPLE;
        for (int i = 0; i < HUE_KEYS.length; i++) {
            if (HUE_KEYS[i].equals(hue)) return HUE_NAME_RES[i];
        }
        return R.string.theme_soft;
    }

    public static boolean isColorExtractOn(Context ctx) {
        try {
            return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(KEY_BG_COLOR_EXTRACT, defaultColorExtractOn());
        } catch (Exception e) {
            return defaultColorExtractOn();
        }
    }

    public static boolean isAmbientBlobsOn(Context ctx) {
        try {
            return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(KEY_BG_AMBIENT_BLOBS, defaultAmbientBlobsOn());
        } catch (Exception e) {
            return defaultAmbientBlobsOn();
        }
    }

    public static boolean isControlsThemeOn(Context ctx) {
        try {
            return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(KEY_BG_CONTROLS_THEME, defaultControlsThemeOn());
        } catch (Exception e) {
            return defaultControlsThemeOn();
        }
    }

    public static String getCurrentHue(Context ctx) {
        String t = getCurrent(ctx);
        if (t.endsWith("_dark")) return t.substring(0, t.length() - 5);
        return t;
    }

    public static boolean isDarkMode(Context ctx) {
        return getCurrent(ctx).endsWith("_dark");
    }

    public static void setHue(Context ctx, String hue) {
        if (!isValidHue(hue)) return;
        boolean dark = isDarkMode(ctx);
        setTheme(ctx, dark ? hue + "_dark" : hue);
    }

    private static boolean isValidHue(String hue) {
        for (int i = 0; i < HUE_KEYS.length; i++) {
            if (HUE_KEYS[i].equals(hue)) return true;
        }
        return false;
    }

    public static void setDarkMode(Context ctx, boolean dark) {
        String hue = getCurrentHue(ctx);
        setTheme(ctx, dark ? hue + "_dark" : hue);
    }

    private static final WeakHashMap<Activity, String> sApplied =
            new WeakHashMap<Activity, String>();

    private static volatile String sCachedTheme;

    private ThemeManager() { }

    public static String getCurrent(Context ctx) {
        String cached = sCachedTheme;
        if (cached != null) return cached;
        try {
            SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String v = migrate(p.getString(KEY_THEME, THEME_SOFT));
            sCachedTheme = v;
            return v;
        } catch (Exception e) {   }
        return THEME_SOFT;
    }

    public static int getThemeRes(Context ctx) {
        String t = getCurrent(ctx);
        if ("purple".equals(t)) return R.style.AppTheme;
        if ("dark".equals(t)) return R.style.AppTheme_Dark;
        if ("purple_dark".equals(t)) return R.style.AppTheme_Dark;
        if ("green".equals(t)) return R.style.AppTheme_Green;
        if ("green_dark".equals(t)) return R.style.AppTheme_GreenDark;
        if ("blue".equals(t)) return R.style.AppTheme_Blue;
        if ("blue_dark".equals(t)) return R.style.AppTheme_BlueDark;
        if ("pink".equals(t)) return R.style.AppTheme_Pink;
        if ("pink_dark".equals(t)) return R.style.AppTheme_PinkDark;
        if ("neutral".equals(t)) return R.style.AppTheme_Neutral;
        if ("neutral_dark".equals(t)) return R.style.AppTheme_NeutralDark;
        if ("soft".equals(t)) return R.style.AppTheme_Soft;
        if ("soft_dark".equals(t)) return R.style.AppTheme_SoftDark;
        if ("coffee".equals(t)) return R.style.AppTheme_Coffee;
        if ("coffee_dark".equals(t)) return R.style.AppTheme_CoffeeDark;
        return R.style.AppTheme_Soft;
    }

    private static int getThemeResFor(Activity activity) {
        if (isColorExtractOn(activity) && !isControlsThemeOn(activity)
                && activity instanceof PlayerActivity) {
            return isDarkMode(activity) ? R.style.AppTheme_BwDark : R.style.AppTheme_Bw;
        }
        return getThemeRes(activity);
    }

    private static String appliedKey(Activity activity) {
        String key = getCurrent(activity);
        if (isColorExtractOn(activity) && !isControlsThemeOn(activity)
                && activity instanceof PlayerActivity) {
            key = key + "#extract";
        }
        return key;
    }

    public static void stampVersion(Context ctx) {
        if (ctx == null) return;
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            int code;
            try {
                code = ctx.getPackageManager()
                        .getPackageInfo(ctx.getPackageName(), 0).versionCode;
            } catch (Throwable t) {
                code = 0;
            }
            if (prefs.getInt(KEY_VERSION_STAMP, 0) == 0) {

                setTheme(ctx, isDarkMode(ctx) ? THEME_SOFT + "_dark" : THEME_SOFT);
            }

            prefs.edit().putInt(KEY_VERSION_STAMP, code > 0 ? code : -1).commit();
        } catch (Throwable ignored) {
        }
    }

    public static void apply(Activity activity) {
        if (activity == null) return;
        stampVersion(activity);
        try {
            sApplied.put(activity, appliedKey(activity));
            activity.setTheme(getThemeResFor(activity));
        } catch (Exception e) {   }
    }

    public static void refreshIfChanged(Activity activity) {
        if (activity == null) return;
        try {
            String cur = appliedKey(activity);
            String applied = sApplied.get(activity);
            if (applied != null && !applied.equals(cur)) {
                sApplied.put(activity, cur);
                restart(activity);
            }
        } catch (Exception e) {   }
    }

    public static void setTheme(Context ctx, String theme) {
        sCachedTheme = migrate(theme);
        try {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString(KEY_THEME, sCachedTheme).commit();
        } catch (Exception e) {   }
    }

    public static void restart(Activity activity) {
        if (activity == null) return;
        try {
            if (Sdk.VER >= 11) {
                activity.recreate();
            } else {
                activity.startActivity(activity.getIntent());
                activity.finish();
            }
        } catch (Exception e) {   }
    }
}
