package com.crmusic.legacy.api;

import android.content.Context;

import java.util.ArrayList;

import com.crmusic.legacy.api.vip.SourceHealth;
import com.crmusic.legacy.api.vip.VipSource;
import com.crmusic.legacy.api.vip.VipSourceManager;

public final class LoadChain {

    private static final String PREF = "crmusic_prefs";
    public static final String KEY = "load_chain";

    public static final String MODE_AUTO = "auto";
    public static final String MODE_CLIENT = "client";
    public static final String MODE_OTHER = "other";

    public static final int KIND_URL = 0;

    public static final int KIND_SERVER = 1;

    public static final int KIND_FAIL = 2;

    public static final class Result {
        public final String url;
        public final int kind;

        public final boolean vip;

        public final String serverUrl;

        Result(String url, int kind) {
            this(url, kind, false, null);
        }

        Result(String url, int kind, boolean vip) {
            this(url, kind, vip, null);
        }

        Result(String url, int kind, boolean vip, String serverUrl) {
            this.url = url;
            this.kind = kind;
            this.vip = vip;
            this.serverUrl = serverUrl;
        }
    }

    private LoadChain() {
    }

    private static final long CACHE_TTL = 5 * 60 * 1000L;

    private static final class Cached {
        final String url;
        final long at;

        Cached(String url, long at) {
            this.url = url;
            this.at = at;
        }
    }

    private static final java.util.LinkedHashMap<String, Cached> CACHE =
            new java.util.LinkedHashMap<String, Cached>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, Cached> eldest) {

                    return size() > 40;
                }
            };

    private static final Object PREFETCH_LOCK = new Object();
    private static boolean prefetching;
    private static boolean preloading;

    private static final int PRELOAD_LIMIT = 30;

    private static String cacheKey(long songId, int br) {
        return songId + ":" + br;
    }

    private static String peekCached(long songId, int br) {
        String key = cacheKey(songId, br);
        synchronized (CACHE) {
            Cached c = CACHE.get(key);
            if (c == null) return null;
            if (android.os.SystemClock.elapsedRealtime() - c.at > CACHE_TTL) {
                CACHE.remove(key);
                return null;
            }
            return c.url;
        }
    }

    private static void putCached(long songId, int br, String url) {
        if (url == null || url.length() == 0) return;
        synchronized (CACHE) {
            CACHE.put(cacheKey(songId, br), new Cached(url, android.os.SystemClock.elapsedRealtime()));
        }
    }

    public static void prefetch(final Context ctx, final long songId, final int brKbps) {
        if (ctx == null || songId <= 0) return;
        if (MODE_OTHER.equals(getMode(ctx))) return;
        if (peekCached(songId, brKbps) != null) return;
        synchronized (PREFETCH_LOCK) {
            if (prefetching) return;
            prefetching = true;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String[] info = NeteaseApi.songUrl(songId, brKbps);
                    if (info != null && info.length > 1
                            && info[0] != null && info[0].length() > 0
                            && "0".equals(info[1])) {
                        putCached(songId, brKbps, info[0]);
                    }
                } catch (Throwable ignored) {
                } finally {
                    synchronized (PREFETCH_LOCK) {
                        prefetching = false;
                    }
                }
            }
        }).start();
    }

    public static void preload(final Context ctx, final java.util.List<Long> ids, final int brKbps) {
        if (ctx == null || ids == null || ids.isEmpty()) return;
        if (MODE_OTHER.equals(getMode(ctx))) return;

        final ArrayList<Long> need = new ArrayList<Long>();
        int limit = ids.size() < PRELOAD_LIMIT ? ids.size() : PRELOAD_LIMIT;
        for (int i = 0; i < limit; i++) {
            Long id = ids.get(i);
            if (id == null || id.longValue() <= 0) continue;
            if (need.contains(id)) continue;
            if (peekCached(id.longValue(), brKbps) != null) continue;
            need.add(id);
        }
        if (need.isEmpty()) return;

        synchronized (PREFETCH_LOCK) {
            if (preloading) return;
            preloading = true;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    long[] arr = new long[need.size()];
                    for (int i = 0; i < arr.length; i++) arr[i] = need.get(i).longValue();
                    java.util.HashMap<Long, String[]> got = NeteaseApi.songUrlBatch(arr, brKbps);
                    if (got == null) return;
                    for (java.util.Iterator<java.util.Map.Entry<Long, String[]>> it =
                         got.entrySet().iterator(); it.hasNext(); ) {
                        java.util.Map.Entry<Long, String[]> e = it.next();
                        String[] v = e.getValue();

                        if (v == null || v.length < 2 || v[0] == null || v[0].length() == 0) continue;
                        if (!"0".equals(v[1])) continue;
                        putCached(e.getKey().longValue(), brKbps, v[0]);
                    }
                } catch (Throwable ignored) {
                } finally {
                    synchronized (PREFETCH_LOCK) {
                        preloading = false;
                    }
                }
            }
        }).start();
    }

    public static String[] modeIds() {
        return new String[]{MODE_AUTO, MODE_CLIENT, MODE_OTHER};
    }

    public static String[] modeNames(Context ctx) {
        return new String[]{
                ctx.getString(com.crmusic.legacy.R.string.load_chain_auto),
                ctx.getString(com.crmusic.legacy.R.string.load_chain_client),
                ctx.getString(com.crmusic.legacy.R.string.load_chain_other)
        };
    }

    public static String getMode(Context ctx) {
        try {
            String m = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .getString(KEY, MODE_AUTO);
            return m == null ? MODE_AUTO : m;
        } catch (Throwable t) {
            return MODE_AUTO;
        }
    }

    public static void setMode(Context ctx, String mode) {
        try {
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .edit().putString(KEY, mode == null ? MODE_AUTO : mode).commit();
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

    public static Result resolve(Context ctx, long songId, int brKbps, String serverUrl) {
        if (songId <= 0) {

            return new Result(serverUrl, KIND_SERVER);
        }
        String mode = getMode(ctx);

        if (MODE_OTHER.equals(mode)) {
            String u = resolveAnyOther(ctx, songId, brKbps);
            return (u != null && u.length() > 0)
                    ? new Result(u, KIND_URL)
                    : new Result(null, KIND_FAIL);
        }

        String cached = peekCached(songId, brKbps);
        if (cached != null) return new Result(cached, KIND_URL);

        String[] info = NeteaseApi.songUrl(songId, brKbps);
        boolean haveDirect = info != null && info.length > 1
                && info[0] != null && info[0].length() > 0;
        boolean vip = haveDirect && !"0".equals(info[1]);

        if (haveDirect && !vip) {
            putCached(songId, brKbps, info[0]);
            return new Result(info[0], KIND_URL);
        }
        if (MODE_CLIENT.equals(mode)) {

            return haveDirect ? new Result(info[0], KIND_URL, vip) : new Result(null, KIND_FAIL);
        }

        if (vip) return resolveVip(ctx, songId, brKbps, serverUrl);

        return new Result(null, KIND_SERVER, vip);
    }

    private static Result resolveVip(Context ctx, long songId, int brKbps, String serverUrl) {
        String mode = VipSourceManager.getMode(ctx);
        boolean thirdFirst = VipSourceManager.MODE_THIRD_FIRST.equals(mode);
        boolean baseFirst = VipSourceManager.MODE_BASEURL_FIRST.equals(mode);
        boolean startOnly = VipSourceManager.MODE_STARTURL.equals(mode);

        String effServer = startOnly
                ? ApiClient.getStartUrl() + "/v1/music/url/?id=" + songId : serverUrl;

        if (!thirdFirst && !baseFirst) {

            String u = VipSourceManager.resolve(ctx, songId, brKbps);
            if (u != null && u.length() > 0) return new Result(u, KIND_URL);
            return new Result(null, KIND_SERVER, true, effServer);
        }

        if (baseFirst && serverOk(effServer, brKbps)) {
            return new Result(null, KIND_SERVER, true, effServer);
        }

        if (!SourceHealth.isFailed(VipSourceManager.SRC_GDSTUDIO)) {
            String u = VipSourceManager.resolveById(ctx, VipSourceManager.SRC_GDSTUDIO, songId, brKbps);
            if (u != null && u.length() > 0) return new Result(u, KIND_URL);
        }

        if (thirdFirst && serverOk(effServer, brKbps)) {
            return new Result(null, KIND_SERVER, true, effServer);
        }

        if (!SourceHealth.isFailed(VipSourceManager.SRC_RAINY)) {
            String u2 = VipSourceManager.resolveById(ctx, VipSourceManager.SRC_RAINY, songId, brKbps);
            if (u2 != null && u2.length() > 0) return new Result(u2, KIND_URL);
        }

        return new Result(null, KIND_SERVER, true, effServer);
    }

    private static boolean serverOk(String serverUrl, int brKbps) {
        if (serverUrl == null || serverUrl.length() == 0) return false;
        if (SourceHealth.isFailed(SourceHealth.KEY_SERVER)) return false;
        int st = com.crmusic.legacy.api.vip.AudioProbe.probeState(serverUrl, brKbps);
        if (st == com.crmusic.legacy.api.vip.AudioProbe.STATE_UNREACHABLE) {
            SourceHealth.markFailed(SourceHealth.KEY_SERVER);
            return false;
        }
        return st != com.crmusic.legacy.api.vip.AudioProbe.STATE_TRIAL;
    }

    private static String resolveAnyOther(Context ctx, long songId, int brKbps) {
        ArrayList<VipSource> list = VipSourceManager.sources();
        for (int i = 0; i < list.size(); i++) {
            try {
                String u = list.get(i).resolve(songId, brKbps);
                if (u != null && u.length() > 0
                        && !com.crmusic.legacy.api.vip.AudioProbe.isTrial(u, brKbps)) {
                    return u;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
