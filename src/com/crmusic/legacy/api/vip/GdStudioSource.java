package com.crmusic.legacy.api.vip;

import android.util.Log;

import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.util.Sdk;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class GdStudioSource implements VipSource {

    private static final String TAG = "CRMusic-Vip";
    private static final String HOST = "music-api.gdstudio.xyz";
    private static final String PATH = "/api.php";
    private static final int TIMEOUT = 4000;

    @Override
    public String id() {
        return "gdstudio";
    }

    @Override
    public String name() {
        return "gdstudio";
    }

    @Override
    public String resolve(long songId, int brKbps) {
        boolean httpFirst = Sdk.VER < 21;
        String body = request(httpFirst ? "http" : "https", songId, brKbps);
        if (body == null) body = request(httpFirst ? "https" : "http", songId, brKbps);
        if (body == null) return null;
        try {
            String u = new JSONObject(body).optString("url", "");

            return u.length() > 0 ? ApiClient.netSafeUrl(u) : null;
        } catch (Throwable t) {
            Log.w(TAG, "gdstudio json failed: " + t);
            return null;
        }
    }

    private String request(String scheme, long songId, int brKbps) {
        HttpURLConnection conn = null;
        try {
            String url = scheme + "://" + HOST + PATH
                    + "?types=url&source=netease&id=" + songId + "&br=" + brKbps;
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(TIMEOUT);
            conn.setReadTimeout(TIMEOUT);
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (iPhone; CPU iPhone OS 15_0 like Mac OS X) AppleWebKit/605.1.15 "
                            + "(KHTML, like Gecko) Mobile/15E148 CloudMusic/0.1.1 NeteaseMusic/8.2.30");
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("Accept-Encoding", "identity");
            int code = conn.getResponseCode();
            if (code != 200) {
                Log.w(TAG, "gdstudio " + scheme + " http " + code + " id=" + songId);
                if (SourceHealth.isFatalStatus(code)) SourceHealth.markFailed(id());
                return null;
            }

            InputStream is = conn.getInputStream();
            String enc = conn.getContentEncoding();
            if (enc != null && enc.toLowerCase().indexOf("gzip") >= 0) {
                is = new java.util.zip.GZIPInputStream(is);
            }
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
                Log.w(TAG, "gdstudio 非 JSON(" + scheme + "): "
                        + text.substring(0, Math.min(120, text.length())));
                return null;
            }
            return text;
        } catch (Throwable t) {
            Log.w(TAG, "gdstudio " + scheme + " failed: " + t);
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
