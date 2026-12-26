package com.crmusic.legacy.player;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;

import com.crmusic.legacy.util.Sdk;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Map;

public final class AlbumArt {

    private static final int MAX_ENTRIES = 6;
    private static final int TARGET_PX = 320;

    private static final Map<String, Bitmap> CACHE =
            new LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Bitmap> eldest) {
                    return size() > MAX_ENTRIES;
                }
            };

    public interface Callback {
        void onLoaded(String url, Bitmap art);
    }

    private AlbumArt() {
    }

    public static synchronized Bitmap cached(String url) {
        if (url == null || url.length() == 0) return null;
        return CACHE.get(url);
    }

    public static void load(final String url, final Callback cb) {
        if (url == null || url.length() == 0) return;
        Bitmap hit = cached(url);
        if (hit != null) {
            if (cb != null) cb.onLoaded(url, hit);
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Bitmap bmp = fetch(url);
                if (bmp == null) return;
                synchronized (AlbumArt.class) {
                    CACHE.put(url, bmp);
                }
                if (cb != null) {

                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onLoaded(url, bmp);
                        }
                    });
                }
            }
        }).start();
    }

    public static void loadEmbedded(final String audioPath, final Callback cb) {
        if (audioPath == null || audioPath.length() == 0) return;
        final String key = "local:" + audioPath;
        Bitmap hit = cached(key);
        if (hit != null) {
            if (cb != null) cb.onLoaded(key, hit);
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Bitmap bmp = extractEmbedded(audioPath);
                if (bmp == null) return;
                synchronized (AlbumArt.class) {
                    CACHE.put(key, bmp);
                }
                if (cb != null) {
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onLoaded(key, bmp);
                        }
                    });
                }
            }
        }).start();
    }

    private static Bitmap extractEmbedded(String audioPath) {
        if (Sdk.VER < 10) return null;
        android.media.MediaMetadataRetriever mmr = null;
        try {
            mmr = new android.media.MediaMetadataRetriever();
            mmr.setDataSource(audioPath);
            byte[] data = mmr.getEmbeddedPicture();
            if (data != null && data.length > 0) return decodeBytes(data);
        } catch (Throwable ignored) {
        } finally {
            try { if (mmr != null) mmr.release(); } catch (Throwable ignored) { }
        }
        return null;
    }

    private static Bitmap fetch(String url) {
        if (url == null) return null;
        if (url.startsWith("file://")) {
            try {
                String path = android.net.Uri.parse(url).getPath();
                if (path == null) return null;

                BitmapFactory.Options probe = new BitmapFactory.Options();
                probe.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(path, probe);
                if (probe.outWidth <= 0 || probe.outHeight <= 0) return null;
                int sample = 1;
                int max = Math.max(probe.outWidth, probe.outHeight);
                while (max / sample > TARGET_PX) sample *= 2;
                BitmapFactory.Options opt = new BitmapFactory.Options();
                opt.inSampleSize = sample;
                return BitmapFactory.decodeFile(path, opt);
            } catch (Throwable t) {
                return null;
            }
        }
        if (!url.startsWith("http")) return null;
        HttpURLConnection conn = null;
        InputStream is = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("User-Agent", com.crmusic.legacy.api.ApiClient.getUserAgent());
            if (conn.getResponseCode() != 200) return null;
            is = conn.getInputStream();
            byte[] data = readAll(is, 2 * 1024 * 1024);
            if (data == null) return null;
            return decodeBytes(data);
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (is != null) is.close(); } catch (Throwable ignored) { }
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) { }
            }
        }
    }

    private static Bitmap decodeBytes(byte[] data) {
        try {
            BitmapFactory.Options probe = new BitmapFactory.Options();
            probe.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, probe);
            if (probe.outWidth <= 0 || probe.outHeight <= 0) return null;
            BitmapFactory.Options opt = new BitmapFactory.Options();
            int sample = 1;
            int max = Math.max(probe.outWidth, probe.outHeight);
            while (max / sample > TARGET_PX) sample *= 2;
            opt.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(data, 0, data.length, opt);
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] readAll(InputStream is, int limit) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        int total = 0;
        while ((n = is.read(buf)) > 0) {
            total += n;
            if (total > limit) return null;
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }
}
