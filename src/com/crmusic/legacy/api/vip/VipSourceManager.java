package com.crmusic.legacy.api.vip;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.ArrayList;
import java.util.LinkedHashMap;

public final class VipSourceManager {

    private static final String TAG = "CRMusic-Vip";
    private static final String PREF = "crmusic_prefs";
    public static final String KEY_MODE = "vip_source";

    public static final String MODE_THIRD_FIRST = "third_first";

    public static final String MODE_BASEURL_FIRST = "baseurl_first";

    public static final String MODE_BASEURL = "baseurl";

    public static final String MODE_STARTURL = "starturl";

    public static final String SRC_GDSTUDIO = "gdstudio";
    public static final String SRC_RAINY = "rainymusic";

    private static final LinkedHashMap<String, VipSource> REGISTRY = new LinkedHashMap<String, VipSource>();

    static {

        register(new GdStudioSource());
        register(new RainyMusicSource());
    }

    private VipSourceManager() {
    }

    public static void register(VipSource src) {
        if (src == null || src.id() == null) return;
        synchronized (REGISTRY) {
            REGISTRY.put(src.id(), src);
        }
    }

    public static ArrayList<VipSource> sources() {
        synchronized (REGISTRY) {
            return new ArrayList<VipSource>(REGISTRY.values());
        }
    }

    public static String[] modeIds() {
        ArrayList<VipSource> list = sources();
        String[] out = new String[list.size() + 4];
        out[0] = MODE_THIRD_FIRST;
        out[1] = MODE_BASEURL_FIRST;
        out[2] = MODE_BASEURL;
        out[3] = MODE_STARTURL;
        for (int i = 0; i < list.size(); i++) {
            out[i + 4] = list.get(i).id();
        }
        return out;
    }

    public static String[] modeNames(Context ctx, int nameThirdFirst, int nameBaseUrlFirst,
                                     int nameBaseUrl) {
        ArrayList<VipSource> list = sources();
        String[] out = new String[list.size() + 4];
        out[0] = ctx.getString(nameThirdFirst);
        out[1] = ctx.getString(nameBaseUrlFirst);
        out[2] = ctx.getString(nameBaseUrl);
        out[3] = ctx.getString(com.crmusic.legacy.R.string.follow_start_url);
        for (int i = 0; i < list.size(); i++) {
            out[i + 4] = list.get(i).name();
        }
        return out;
    }

    public static String getMode(Context ctx) {
        try {
            String m = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .getString(KEY_MODE, MODE_THIRD_FIRST);
            if (m == null || m.length() == 0) return MODE_THIRD_FIRST;

            if ("auto".equals(m)) return MODE_THIRD_FIRST;
            return m;
        } catch (Throwable t) {
            return MODE_THIRD_FIRST;
        }
    }

    public static void setMode(Context ctx, String mode) {
        try {
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .edit().putString(KEY_MODE, mode == null ? MODE_THIRD_FIRST : mode).commit();
        } catch (Throwable ignored) {
        }
    }

    public static int indexOfMode(Context ctx, String mode) {
        String[] ids = modeIds();
        for (int i = 0; i < ids.length; i++) {
            if (ids[i].equals(mode)) return i;
        }
        return 0;
    }

    public static String resolve(Context ctx, long songId, int brKbps) {
        if (songId <= 0) return null;
        String mode = getMode(ctx);
        if (MODE_BASEURL.equals(mode)) return null;
        if (MODE_STARTURL.equals(mode)) return null;
        if (MODE_THIRD_FIRST.equals(mode) || MODE_BASEURL_FIRST.equals(mode)) return null;

        VipSource one;
        synchronized (REGISTRY) {
            one = REGISTRY.get(mode);
        }
        if (one == null) return null;
        return safeResolve(one, songId, brKbps);
    }

    public static String resolveById(Context ctx, String id, long songId, int brKbps) {
        if (songId <= 0 || id == null) return null;
        VipSource s;
        synchronized (REGISTRY) {
            s = REGISTRY.get(id);
        }
        return s == null ? null : safeResolve(s, songId, brKbps);
    }

    private static String safeResolve(VipSource s, long songId, int br) {
        try {
            String u = s.resolve(songId, br);
            if (u == null || u.length() == 0) return null;

            if (AudioProbe.isTrial(u, br)) return null;

            SourceHealth.clearFailed(s.id());
            return u;
        } catch (Throwable t) {
            Log.w(TAG, s.id() + " resolve failed: " + t);
            return null;
        }
    }
}
