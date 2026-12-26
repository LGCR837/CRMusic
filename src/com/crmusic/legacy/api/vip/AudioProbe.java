package com.crmusic.legacy.api.vip;

import android.util.Log;

import com.crmusic.legacy.api.ApiClient;

import java.net.HttpURLConnection;
import java.net.URL;

public final class AudioProbe {

    private static final String TAG = "CRMusic-Vip";

    private static final int TIMEOUT = 5000;

    private static final int MIN_SECONDS = 40;

    public static final int STATE_OK = 0;

    public static final int STATE_TRIAL = 1;

    public static final int STATE_UNKNOWN = 2;

    public static final int STATE_UNREACHABLE = 3;

    private AudioProbe() {
    }

    public static boolean isTrial(String url, int brKbps) {
        return probeState(url, brKbps) == STATE_TRIAL;
    }

    public static int probeState(String url, int brKbps) {
        if (url == null || url.length() == 0) return STATE_UNKNOWN;
        long[] len = new long[1];
        int st = probeRaw(url, 0, len);
        if (st != STATE_OK) return st;
        if (len[0] <= 0) return STATE_UNKNOWN;
        long min = (long) brKbps * 1000L / 8L * MIN_SECONDS;
        if (len[0] < min) {
            Log.w(TAG, "试听片段被拦下: " + len[0] + "B < " + min + "B url=" + url);
            return STATE_TRIAL;
        }
        return STATE_OK;
    }

    private static int probeRaw(String url, int hop, long[] outLen) {
        if (url == null) return STATE_UNKNOWN;
        if (hop > 5) return STATE_UNREACHABLE;
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            ApiClient.applyLineAuth(conn, url);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(TIMEOUT);
            conn.setReadTimeout(TIMEOUT);

            conn.setRequestProperty("Range", "bytes=0-0");
            conn.setRequestProperty("User-Agent", ApiClient.getUserAgent());
            conn.setRequestProperty("Accept-Encoding", "identity");

            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                if (loc == null || loc.trim().length() == 0) return STATE_UNREACHABLE;
                String next = new URL(new URL(url), loc.trim()).toString();
                return probeRaw(next, hop + 1, outLen);
            }
            if (code >= 400) return STATE_UNREACHABLE;
            if (code == 206) {
                String cr = conn.getHeaderField("Content-Range");

                if (cr != null) {
                    int slash = cr.lastIndexOf('/');
                    if (slash > 0) {
                        String total = cr.substring(slash + 1).trim();
                        if (total.length() > 0 && !"*".equals(total)) {
                            try {
                                outLen[0] = Long.parseLong(total);
                                return STATE_OK;
                            } catch (Throwable ignored) {
                                return STATE_UNKNOWN;
                            }
                        }
                    }
                }
                return STATE_UNKNOWN;
            }
            if (code == 200) {
                String cl = conn.getHeaderField("Content-Length");
                if (cl != null) {
                    try {
                        long v = Long.parseLong(cl.trim());
                        if (v > 0) {
                            outLen[0] = v;
                            return STATE_OK;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            return STATE_UNKNOWN;
        } catch (Throwable t) {
            Log.w(TAG, "probe failed: " + t);
            return STATE_UNREACHABLE;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
