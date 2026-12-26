package com.crmusic.legacy.util;

import android.content.Context;
import android.content.SharedPreferences;

public final class AudioQuality {

    public static final String KEY_PLAY = "quality_play";
    public static final String KEY_DOWNLOAD = "quality_download";
    public static final int DEFAULT_PLAY = 192;

    public static final int FOLLOW_PLAY = 0;
    public static final int DEFAULT_DOWNLOAD = FOLLOW_PLAY;

    public static final int[] LEVELS = {128, 192, 320, 999};

    public static final int[] DOWNLOAD_LEVELS = {FOLLOW_PLAY, 128, 192, 320, 999};

    private AudioQuality() {
    }

    public static String label(int br) {
        if (br == FOLLOW_PLAY) return "跟随试听";
        switch (br) {
            case 128: return "128";
            case 192: return "192";
            case 320: return "320";
            case 999: return "FLAC";
            default:  return String.valueOf(br);
        }
    }

    public static int getPlay(Context c) {
        return clamp(prefs(c).getInt(KEY_PLAY, DEFAULT_PLAY));
    }

    public static int getDownload(Context c) {
        return clamp(prefs(c).getInt(KEY_DOWNLOAD, DEFAULT_DOWNLOAD));
    }

    public static int resolveDownload(Context c) {
        int v = getDownload(c);
        return v == FOLLOW_PLAY ? getPlay(c) : v;
    }

    public static void setPlay(Context c, int br) {
        prefs(c).edit().putInt(KEY_PLAY, clamp(br)).commit();
    }

    public static void setDownload(Context c, int br) {
        prefs(c).edit().putInt(KEY_DOWNLOAD, clamp(br)).commit();
    }

    private static int clamp(int br) {
        if (br == FOLLOW_PLAY) return br;
        for (int level : LEVELS) {
            if (level == br) return br;
        }
        return DEFAULT_PLAY;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("crmusic_prefs", Context.MODE_PRIVATE);
    }

    public static int playBr(Context c) {
        return getPlay(c);
    }

    public static int downloadBr(Context c) {
        return getDownload(c);
    }

    public static String applyBr(String url, int br) {
        if (url == null || url.length() == 0) return url;
        if (!url.contains("/v1/music/url/")) return url;

        String cleaned = url.replaceAll("([?&])br=\\d+&?", "$1");

        if (cleaned.endsWith("?") || cleaned.endsWith("&")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        return cleaned + (cleaned.contains("?") ? "&" : "?") + "br=" + br;
    }
}
