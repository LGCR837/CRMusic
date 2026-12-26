package com.crmusic.legacy.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.ImageView;

import com.crmusic.legacy.R;

public class ImageLoader {
    private static ImageLoader instance;

    private final Map<String, Bitmap> memoryCache = new HashMap<String, Bitmap>();
    private final Map<String, java.util.LinkedHashMap<ImageView, Runnable>> downloading = new HashMap<String, java.util.LinkedHashMap<ImageView, Runnable>>();

    private final java.util.Set<Long> coverRecoveryTried =
            java.util.Collections.synchronizedSet(new java.util.HashSet<Long>());

    private static final long MEMORY_CACHE_LIMIT_MAX = 12L * 1024 * 1024;
    private static final long MEMORY_CACHE_LIMIT_MIN = 3L * 1024 * 1024;

    private static final long MEMORY_CACHE_LIMIT_LOW_HEAP = 2L * 1024 * 1024;

    private boolean lowHeap = false;
    private long memoryCacheLimit = MEMORY_CACHE_LIMIT_MAX;
    private long memoryCacheBytes = 0;

    private final Handler mainHandler;
    private String cacheDir;
    private int screenWidth;

    private static final int MAX_DECODE_EDGE = 1024;

    private static final int MIN_DECODE_EDGE = 96;

    private static final int MAX_DOWNLOAD_BYTES = 4 * 1024 * 1024;

    private static final java.util.concurrent.Semaphore DOWNLOAD_SLOTS =
            new java.util.concurrent.Semaphore(4);

    private static final int DOWNLOAD_RETRY = 1;

    private static final int KEEP_DAYS = 7;

    private static final long MAX_CACHE_BYTES = 50L * 1024L * 1024L;

    public static synchronized ImageLoader getInstance(Context context) {
        if (instance == null) {
            instance = new ImageLoader(context.getApplicationContext());
        }
        return instance;
    }

    private ImageLoader(Context context) {
        mainHandler = new Handler(Looper.getMainLooper());
        int memoryClassMb = 0;
        try {
            android.app.ActivityManager am = (android.app.ActivityManager)
                    context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) memoryClassMb = am.getMemoryClass();
        } catch (Throwable ignored) {
        }
        lowHeap = memoryClassMb > 0 && memoryClassMb <= 32;
        try {
            long max = Runtime.getRuntime().maxMemory();
            long limit = lowHeap ? (max / 12) : (max / 8);
            if (lowHeap) {
                if (limit > MEMORY_CACHE_LIMIT_LOW_HEAP) limit = MEMORY_CACHE_LIMIT_LOW_HEAP;
                if (limit < 1024 * 1024) limit = 1024 * 1024;
            } else {
                if (limit > MEMORY_CACHE_LIMIT_MAX) limit = MEMORY_CACHE_LIMIT_MAX;
                if (limit < MEMORY_CACHE_LIMIT_MIN) limit = MEMORY_CACHE_LIMIT_MIN;
            }
            memoryCacheLimit = limit;
        } catch (Throwable ignored) {
        }
        try {
            screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        } catch (Throwable ignored) {
        }
        if (Sdk.VER >= 8) {
            try {
                File extDir = context.getExternalFilesDir(null);
                if (extDir != null) {
                    cacheDir = new File(extDir, "image_cache").getAbsolutePath();
                    new File(cacheDir).mkdirs();
                }
            } catch (Throwable ignored) {
            }
        }
        if (cacheDir == null) {
            try {
                cacheDir = context.getCacheDir().getAbsolutePath();
            } catch (Throwable ignored) {
            }
        }
    }

    public static void clearImage(ImageView view) {
        view.setTag(R.id.tag_image_url, null);
        view.setImageDrawable(null);
    }

    public void loadImage(String url, ImageView imageView) {
        loadImage(url, imageView, 0, null);
    }

    public Bitmap peekAnySize(String url) {
        if (url == null || url.length() == 0) return null;
        String safe;
        try {
            safe = com.crmusic.legacy.api.ApiClient.forceHttps(url);
        } catch (Throwable t) {
            return null;
        }
        for (int target = 128; target <= 2048; target *= 2) {
            Bitmap b = getMemoryCache(cacheKey(safe, target));
            if (b != null) return b;
        }
        return null;
    }

    public void loadImage(String url, ImageView imageView, Runnable onLoaded) {
        loadImage(url, imageView, 0, onLoaded);
    }

    public void loadImage(String url, ImageView imageView, int targetPx, Runnable onLoaded) {
        loadImage(url, imageView, targetPx, onLoaded, null);
    }

    public void loadImage(final String url, final ImageView imageView, int targetPx, final Runnable onLoaded, String fallbackFile) {
        loadImage(url, imageView, targetPx, onLoaded, fallbackFile, 0);
    }

    public void loadImage(final String url, final ImageView imageView, int targetPx, final Runnable onLoaded,
                          String fallbackFile, final long songId) {
        if (imageView == null) return;
        final String fb = (fallbackFile != null && fallbackFile.length() > 0) ? fallbackFile : null;
        if ((url == null || url.length() == 0) && fb == null) {
            imageView.setTag(R.id.tag_image_url, null);
            imageView.setImageBitmap(null);
            if (onLoaded != null) onLoaded.run();
            return;
        }

        final String safeUrl = (url != null && url.length() > 0)
                ? com.crmusic.legacy.api.ApiClient.forceHttps(url) : "";
        final int target = targetPx > 0 ? targetPx : inferTargetPx(imageView);

        final String key = cacheKey(safeUrl.length() > 0 ? safeUrl : "fb:" + fb, target);

        imageView.setTag(R.id.tag_image_url, key);

        Bitmap hit = getMemoryCache(key);
        if (hit != null) {
            imageView.setImageBitmap(hit);
            if (onLoaded != null) onLoaded.run();
            return;
        }

        if (imageView.getDrawable() == null) {
            imageView.setImageBitmap(null);
        }

        final java.util.LinkedHashMap<ImageView, Runnable> targets;
        synchronized (downloading) {
            java.util.LinkedHashMap<ImageView, Runnable> existing = downloading.get(key);
            if (existing != null) {
                existing.put(imageView, onLoaded);
                return;
            }
            targets = new java.util.LinkedHashMap<ImageView, Runnable>();
            targets.put(imageView, onLoaded);
            downloading.put(key, targets);
        }

        final File cacheFile = (cacheDir != null && safeUrl.length() > 0)
                ? new File(cacheDir, String.valueOf(safeUrl.hashCode()) + ".raw") : null;

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Bitmap bmp = null;

                    if (cacheFile != null && cacheFile.exists()) {
                        bmp = decodeSampledFile(cacheFile.getAbsolutePath(), target);
                        if (bmp == null) {

                            try {
                                cacheFile.delete();
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                    if (bmp == null && safeUrl.length() == 0) {
                        if (fb != null) bmp = decodeSampledFile(fb, target);
                    } else if (bmp == null && safeUrl.startsWith("file://")) {
                        bmp = decodeSampledFile(safeUrl.substring(7), target);
                    } else if (bmp == null) {
                        bmp = download(safeUrl, target, cacheFile);
                    }

                    if (bmp == null && fb != null) bmp = decodeSampledFile(fb, target);

                    final File recFile = (cacheDir != null && songId > 0)
                            ? new File(cacheDir, "rec_" + songId + ".raw") : null;
                    if (bmp == null && recFile != null && recFile.exists()) {
                        bmp = decodeSampledFile(recFile.getAbsolutePath(), target);
                        if (bmp == null) {
                            try {
                                recFile.delete();
                            } catch (Throwable ignored) {
                            }
                        }
                    }

                    if (bmp == null && songId > 0
                            && !coverRecoveryTried.contains(Long.valueOf(songId))) {
                        String fresh = com.crmusic.legacy.api.ApiClient.fetchCoverUrl(songId);
                        if (fresh != null && fresh.length() > 0) {

                            bmp = download(fresh, target, recFile);
                        }
                        if (bmp == null) {
                            coverRecoveryTried.add(Long.valueOf(songId));

                        }
                    }

                    if (bmp == null) return;

                    putMemoryCache(key, bmp);

                    synchronized (downloading) { downloading.remove(key); }
                    final Bitmap ready = bmp;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {

                            for (Map.Entry<ImageView, Runnable> e : targets.entrySet()) {
                                ImageView v = e.getKey();
                                if (!key.equals(v.getTag(R.id.tag_image_url))) continue;
                                v.setImageBitmap(ready);
                                if (e.getValue() != null) e.getValue().run();
                            }
                        }
                    });
                } catch (Throwable t) {

                } finally {
                    synchronized (downloading) {
                        if (downloading.get(key) == targets) downloading.remove(key);
                    }
                }
            }
        }).start();
    }

    private int inferTargetPx(ImageView view) {
        int w = view.getWidth();
        if (w <= 0) {
            try {
                ViewGroup.LayoutParams lp = view.getLayoutParams();
                if (lp != null) w = lp.width;
            } catch (Throwable ignored) {
            }
        }
        if (w <= 0 || w == ViewGroup.LayoutParams.MATCH_PARENT || w == ViewGroup.LayoutParams.WRAP_CONTENT) {
            w = screenWidth;
        }
        return w;
    }

    private static String cacheKey(String url, int target) {
        int bucket = 128;
        while (bucket < target && bucket < 2048) bucket *= 2;
        return url + "@" + bucket;
    }

    private Bitmap download(String url, int target, File cacheFile) {

        boolean held = false;
        try {
            DOWNLOAD_SLOTS.acquire();
            held = true;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return null;
        }
        try {
            Bitmap bmp = downloadOnce(url, target, cacheFile);
            for (int i = 0; bmp == null && i < DOWNLOAD_RETRY; i++) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return bmp;
                }
                bmp = downloadOnce(url, target, cacheFile);
            }
            return bmp;
        } finally {
            if (held) DOWNLOAD_SLOTS.release();
        }
    }

    private Bitmap downloadOnce(String url, int target, File cacheFile) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(15000);
            conn.setInstanceFollowRedirects(true);
            if (conn.getResponseCode() != 200) return null;
            InputStream is = conn.getInputStream();
            byte[] data = readAllCapped(is, MAX_DOWNLOAD_BYTES);
            try {
                is.close();
            } catch (Throwable ignored) {
            }
            if (data == null) return null;

            saveBytesToDisk(cacheFile, data);
            return decodeSampled(data, 0, data.length, target);
        } catch (Throwable t) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void saveBytesToDisk(File cacheFile, byte[] data) {
        if (cacheFile == null || data == null) return;
        File tmp = new File(cacheFile.getAbsolutePath() + ".tmp");
        try {
            FileOutputStream fos = new FileOutputStream(tmp);
            fos.write(data);
            fos.close();
            if (cacheFile.exists()) cacheFile.delete();
            if (!tmp.renameTo(cacheFile)) tmp.delete();
        } catch (Throwable ignored) {
            try {
                tmp.delete();
            } catch (Throwable ignored2) {
            }
        }
    }

    private int computeSample(BitmapFactory.Options bounds, int target) {
        int max = Math.max(bounds.outWidth, bounds.outHeight);
        if (max <= 0) return 1;
        int limit = target;
        if (limit < MIN_DECODE_EDGE) limit = MIN_DECODE_EDGE;
        if (limit > MAX_DECODE_EDGE) limit = MAX_DECODE_EDGE;
        int sample = 1;
        while (max / (sample * 2) >= limit && sample < 32) sample *= 2;
        return sample;
    }

    private Bitmap decodeSampledFile(String path, int target) {
        if (path == null) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            BitmapFactory.Options dec = new BitmapFactory.Options();
            dec.inSampleSize = computeSample(bounds, target);
            if (lowHeap) dec.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(path, dec);
        } catch (OutOfMemoryError e) {
            freeMemoryCache();
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    private Bitmap decodeSampled(byte[] data, int offset, int len, int target) {
        if (data == null || len <= 0) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, offset, len, bounds);
            BitmapFactory.Options dec = new BitmapFactory.Options();
            dec.inSampleSize = computeSample(bounds, target);
            if (lowHeap) dec.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeByteArray(data, offset, len, dec);
        } catch (OutOfMemoryError e) {
            freeMemoryCache();
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] readAllCapped(InputStream is, int cap) throws java.io.IOException {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        int total = 0;
        while ((n = is.read(buf)) != -1) {
            total += n;
            if (total > cap) return null;
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private synchronized Bitmap getMemoryCache(String key) {
        Bitmap bmp = memoryCache.get(key);
        if (bmp == null) return null;
        try {
            if (bmp.isRecycled()) {
                memoryCache.remove(key);
                return null;
            }
        } catch (Throwable ignored) {
        }
        return bmp;
    }

    private synchronized void putMemoryCache(String key, Bitmap bmp) {
        if (bmp == null) return;
        long size = bitmapBytes(bmp);
        if (size > memoryCacheLimit) return;
        if (memoryCacheBytes + size > memoryCacheLimit) {
            memoryCache.clear();
            memoryCacheBytes = 0;
        }
        memoryCache.put(key, bmp);
        memoryCacheBytes += size;
    }

    public static void trimMemory() {
        try {
            ImageLoader il = instance;
            if (il != null) il.freeMemoryCache();
        } catch (Throwable ignored) {
        }
    }

    private synchronized void freeMemoryCache() {
        memoryCache.clear();
        memoryCacheBytes = 0;
    }

    private static long bitmapBytes(Bitmap bmp) {
        try {
            return (long) bmp.getRowBytes() * bmp.getHeight();
        } catch (Throwable t) {
            try {
                return (long) bmp.getWidth() * bmp.getHeight() * 4;
            } catch (Throwable ignored) {
                return 0;
            }
        }
    }

    public static Bitmap roundCorners(Bitmap source, int radius) {
        if (source == null) return null;

        try {
            ImageLoader il = instance;
            if (il != null && il.lowHeap) return source;
        } catch (Throwable ignored) {
        }
        int width = source.getWidth();
        int height = source.getHeight();
        Bitmap output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);

        Paint paint = new Paint();
        paint.setAntiAlias(true);
        paint.setColor(0xFFFFFFFF);

        Rect rect = new Rect(0, 0, width, height);
        RectF rectF = new RectF(rect);

        canvas.drawRoundRect(rectF, radius, radius, paint);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(source, rect, rect, paint);

        return output;
    }

    public void clearCache() {
        freeMemoryCache();
        coverRecoveryTried.clear();

        new Thread(new Runnable() {
            @Override
            public void run() {
                if (cacheDir == null) return;
                try {
                    File dir = new File(cacheDir);
                    if (!dir.exists() || !dir.isDirectory()) return;
                    File[] files = dir.listFiles();
                    if (files == null) return;
                    for (File f : files) {

                        String n = f.getName();
                        if (!n.endsWith(".jpg") && !n.endsWith(".raw") && !n.endsWith(".tmp")) continue;
                        try {
                            f.delete();
                        } catch (Throwable ignored) {
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }).start();
    }

    public long getCacheSize() {
        long size = 0;
        if (cacheDir != null) {
            File dir = new File(cacheDir);
            if (dir.exists() && dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {

                        String n = f.getName();
                        if (!n.endsWith(".jpg") && !n.endsWith(".raw") && !n.endsWith(".tmp")) continue;
                        size += f.length();
                    }
                }
            }
        }
        return size;
    }

    public long clearUnusedCache(java.util.Set<Long> keepIds, java.util.Set<String> keepFiles) {
        if (cacheDir == null) return 0;
        long freed = 0;
        try {

            freeMemoryCache();
            File dir = new File(cacheDir);
            if (!dir.exists() || !dir.isDirectory()) return 0;
            File[] files = dir.listFiles();
            if (files == null) return 0;

            final long now = System.currentTimeMillis();
            final long expireMs = KEEP_DAYS * 24L * 60L * 60L * 1000L;

            final java.util.ArrayList<File> trimmable = new java.util.ArrayList<File>();

            for (File f : files) {
                try {
                    if (f == null || !f.isFile()) continue;
                    String n = f.getName();
                    long len = f.length();

                    if (keepFiles != null && keepFiles.contains(n)) continue;

                    if (n.endsWith(".tmp")) {
                        if (f.delete()) freed += len;
                        continue;
                    }

                    if (n.endsWith(".jpg")) {
                        if (f.delete()) freed += len;
                        continue;
                    }
                    if (!n.endsWith(".raw")) continue;

                    if (n.startsWith("rec_")) {
                        long id = parseRecId(n);
                        if (id > 0 && keepIds != null && keepIds.contains(Long.valueOf(id))) {
                            continue;
                        }
                        if (f.delete()) freed += len;
                        continue;
                    }

                    if (now - f.lastModified() > expireMs) {
                        if (f.delete()) freed += len;
                    } else {
                        trimmable.add(f);
                    }
                } catch (Throwable ignored) {
                }
            }

            long total = 0;
            File[] left = dir.listFiles();
            if (left != null) {
                for (File f : left) {
                    if (f != null && f.isFile()) total += f.length();
                }
            }
            if (total > MAX_CACHE_BYTES && trimmable.size() > 1) {
                java.util.Collections.sort(trimmable, new java.util.Comparator<File>() {
                    @Override
                    public int compare(File a, File b) {
                        long x = a.lastModified();
                        long y = b.lastModified();
                        return x < y ? -1 : (x > y ? 1 : 0);
                    }
                });
                for (int i = 0; i < trimmable.size() && total > MAX_CACHE_BYTES; i++) {
                    File f = trimmable.get(i);
                    long len = f.length();
                    if (f.delete()) {
                        total -= len;
                        freed += len;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return freed;
    }

    public long clearUnusedCache(java.util.Set<Long> keepIds) {
        return clearUnusedCache(keepIds, null);
    }

    public static String cacheFileNameFor(String url) {
        try {
            if (url == null || url.length() == 0) return null;
            String safeUrl = com.crmusic.legacy.api.ApiClient.forceHttps(url);
            if (safeUrl.length() == 0) return null;
            return String.valueOf(safeUrl.hashCode()) + ".raw";
        } catch (Throwable t) {
            return null;
        }
    }

    private static long parseRecId(String name) {
        try {
            int end = name.lastIndexOf(".raw");
            if (end < 0) return -1;
            return Long.parseLong(name.substring(4, end));
        } catch (Throwable t) {
            return -1;
        }
    }
}
