package com.crmusic.legacy.api;

import android.util.Log;

import com.crmusic.legacy.util.Sdk;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public final class YrcApi {

    private static final String TAG = "CRMusic-Yrc";
    private static final String API_HOST = "interface.music.163.com";
    private static final String API_PATH = "/api/song/lyric/v1";
    private static final int TIMEOUT = 10000;

    private static final String UA =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 15_0 like Mac OS X) AppleWebKit/605.1.15 "
            + "(KHTML, like Gecko) Mobile/15E148 CloudMusic/0.1.1 NeteaseMusic/8.2.30";

    private YrcApi() {
    }

    private static final java.util.LinkedHashMap<Long, String> CACHE =
            new java.util.LinkedHashMap<Long, String>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<Long, String> eldest) {
                    return size() > 12;
                }
            };

    public static String fetch(long songId) {
        String raw = fetchKnown(songId);
        return (raw == null || raw.length() == 0) ? null : raw;
    }

    public static String fetchKnown(long songId) {
        if (songId <= 0) return null;
        synchronized (CACHE) {
            String hit = CACHE.get(Long.valueOf(songId));
            if (hit != null) return hit;
        }
        String raw = fetchRemoteKnown(songId);
        if (raw != null && raw.length() > 0) {
            synchronized (CACHE) {
                CACHE.put(Long.valueOf(songId), raw);
            }
        }
        return raw;
    }

    private static String fetchRemoteKnown(long songId) {
        boolean httpFirst = Sdk.VER < 21;
        String body = request(httpFirst ? "http" : "https", songId);
        if (body == null) body = request(httpFirst ? "https" : "http", songId);
        if (body == null) return null;
        try {
            JSONObject root = new JSONObject(body);
            if (root.optInt("code", 0) != 200) return null;
            JSONObject yrc = root.optJSONObject("yrc");
            if (yrc == null) return "";
            return yrc.optString("lyric", "");
        } catch (Throwable t) {
            Log.w(TAG, "yrc json failed: " + t);
            return null;
        }
    }

    private static String requestParams(long songId) {
        return "{\"id\":\"" + songId + "\",\"cp\":false,\"lv\":0,\"kv\":0,\"tv\":0,"
                + "\"rv\":0,\"rv2\":0,\"yv\":0,\"ytv\":0,\"yrv\":0}";
    }

    private static String request(String scheme, long songId) {
        HttpURLConnection conn = null;
        try {
            String enc = Eapi.params(API_PATH, requestParams(songId));
            if (enc.length() == 0) return null;

            byte[] data = ("params=" + enc).getBytes("UTF-8");
            URL url = new URL(scheme + "://" + API_HOST + "/eapi" + API_PATH);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(TIMEOUT);
            conn.setReadTimeout(TIMEOUT);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            conn.setRequestProperty("Content-Length", String.valueOf(data.length));
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Referer", "https://music.163.com/");
            conn.setRequestProperty("Accept-Encoding", "identity");

            OutputStream os = conn.getOutputStream();
            try {
                os.write(data);
                os.flush();
            } finally {
                try {
                    os.close();
                } catch (Throwable ignored) {
                }
            }

            if (conn.getResponseCode() != 200) return null;

            InputStream is = conn.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try {
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            } finally {
                try {
                    is.close();
                } catch (Throwable ignored) {
                }
            }
            String text = new String(bos.toByteArray(), "UTF-8").trim();
            if (text.length() == 0 || text.charAt(0) != '{') return null;
            return text;
        } catch (Throwable t) {
            Log.w(TAG, "yrc " + scheme + " failed: " + t);
            return null;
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
