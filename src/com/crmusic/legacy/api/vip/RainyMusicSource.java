package com.crmusic.legacy.api.vip;

import android.util.Log;

import com.crmusic.legacy.api.ApiClient;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class RainyMusicSource implements VipSource {

    private static final String TAG = "CRMusic-Vip";
    private static final String BASE = "http://iiii.rainyday.top";
    private static final String PATH = "/v1/url";
    private static final int TIMEOUT = 5000;

    @Override
    public String id() {
        return "rainymusic";
    }

    @Override
    public String name() {
        return "RainyMusic";
    }

    @Override
    public String resolve(long songId, int brKbps) {
        String body = request(songId, brKbps);
        if (body == null) return null;
        try {
            String u = new JSONObject(body).optString("url", "");

            return u.length() > 0 ? ApiClient.netSafeUrl(u) : null;
        } catch (Throwable t) {
            Log.w(TAG, "rainymusic json failed: " + t);
            return null;
        }
    }

    private String request(long songId, int brKbps) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(BASE + PATH).openConnection();
            ApiClient.applyLineAuth(conn, BASE + PATH);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(TIMEOUT);
            conn.setReadTimeout(TIMEOUT);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Accept-Encoding", "identity");
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/120.0 Safari/537.36");

            byte[] payload = ("id=" + songId + "&source=netease&br=" + brKbps).getBytes("UTF-8");
            conn.setFixedLengthStreamingMode(payload.length);
            OutputStream os = conn.getOutputStream();
            try {
                os.write(payload);
                os.flush();
            } finally {
                try {
                    os.close();
                } catch (Throwable ignored) {
                }
            }

            int code = conn.getResponseCode();
            if (code != 200) {
                Log.w(TAG, "rainymusic http " + code + " id=" + songId);
                if (SourceHealth.isFatalStatus(code)) SourceHealth.markFailed(id());
                return null;
            }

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
            if (text.length() == 0 || text.charAt(0) != '{') {
                Log.w(TAG, "rainymusic 非 JSON: "
                        + text.substring(0, Math.min(120, text.length())));
                return null;
            }
            return text;
        } catch (Throwable t) {
            Log.w(TAG, "rainymusic failed: " + t);
            if (SourceHealth.isFatal(t)) SourceHealth.markFailed(id());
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
