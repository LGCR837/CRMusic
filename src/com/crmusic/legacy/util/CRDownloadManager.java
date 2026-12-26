package com.crmusic.legacy.util;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;

import com.crmusic.legacy.R;
import com.crmusic.legacy.api.ApiClient;

public class CRDownloadManager {

    private static final String TAG = "CRMusic";
    private static final String DIR_NAME = "CRMusicDownload";
    private static final String PREFS_NAME = "crmusic_prefs";
    private static final String KEY_DOWNLOAD_LOCATION = "download_location";
    private static final String KEY_CUSTOM_PATH = "custom_download_path";

    public interface ProgressCallback {
        void onProgress(int progress);
        void onComplete(boolean success);
    }

    public interface StageListener {
        void onStage(int stage);
    }

    public static final int STAGE_AUDIO = 0;
    public static final int STAGE_LYRIC = 1;
    public static final int STAGE_COVER = 2;

    public static final class DlTask {
        public volatile boolean cancelled;
        public volatile HttpURLConnection conn;
        private int httpStatus;
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getDownloadLocation(Context context) {
        return getPrefs(context).getString(KEY_DOWNLOAD_LOCATION, "app");
    }

    public static void setDownloadLocation(Context context, String location) {
        getPrefs(context).edit().putString(KEY_DOWNLOAD_LOCATION, location).commit();
    }

    public static String getCustomPath(Context context) {
        return getPrefs(context).getString(KEY_CUSTOM_PATH, null);
    }

    public static void setCustomPath(Context context, String path) {
        getPrefs(context).edit().putString(KEY_CUSTOM_PATH, path).commit();
    }

    public static File getDownloadDir(Context context) {
        String loc = getDownloadLocation(context);

        if ("custom".equals(loc)) {
            String path = getCustomPath(context);
            if (path != null) {
                File dir = new File(path);
                if (dir.exists() && dir.isDirectory()) {
                    ensureDir(dir);
                    return dir;
                }
            }

        }

        if ("external".equals(loc)) {
            File dir = getExternalDownloadDir(context);
            if (dir != null) {
                ensureDir(dir);
                return dir;
            }

        }

        return getAppDownloadDir(context);
    }

    public static File getAppDownloadDir(Context context) {
        File dir = null;
        if (Sdk.VER >= 8) {
            try {
                java.lang.reflect.Method m = Context.class.getMethod("getExternalFilesDir", String.class);
                File base = (File) m.invoke(context, (Object) null);
                if (base != null) dir = new File(base, DIR_NAME);
            } catch (Throwable ignored) {}
        }
        if (dir == null) {
            dir = new File(context.getFilesDir(), DIR_NAME);
        }
        ensureDir(dir);
        return dir;
    }

    public static File getExternalDownloadDir(Context context) {
        try {
            File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (downloads != null) {
                return new File(downloads, DIR_NAME);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static boolean canUseExternalStorage(Context context) {
        File dir = getExternalDownloadDir(context);
        if (dir == null) return false;

        if (Sdk.VER >= 30) {
            try {
                return Api30Storage.isExternalStorageManager();
            } catch (Throwable e) {
                return false;
            }
        }

        if (Sdk.VER >= 23) {
            try {

                if (!dir.exists()) dir.mkdirs();

                File test = new File(dir, ".test_write");
                boolean canWrite = test.createNewFile();
                if (canWrite) test.delete();
                return canWrite;
            } catch (Throwable e) {
                return false;
            }
        }

        return true;
    }

    public static boolean requestExternalStoragePermission(Activity activity) {
        if (Sdk.VER >= 30) {
            try {
                boolean managed = Api30Storage.isExternalStorageManager();
                if (!managed) {
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                        intent.setData(Uri.parse("package:" + activity.getPackageName()));
                        activity.startActivity(intent);
                    } catch (Throwable e) {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                        activity.startActivity(intent);
                    }
                    return true;
                }
            } catch (Throwable ignored) {}
        } else if (Sdk.VER >= 23) {
            if (activity.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                activity.requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 8802);
                return true;
            }
        }
        return false;
    }

    public static boolean needsWritePermission(Context context) {
        if (context == null) return false;
        if (Sdk.VER < 23) return false;
        if (Sdk.VER >= 30) return false;
        try {
            return context.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static int migrateDir(File fromDir, File toDir) {
        if (fromDir == null || toDir == null) return 0;
        if (!fromDir.exists()) return 0;
        ensureDir(toDir);

        int count = 0;
        File[] files = fromDir.listFiles();
        if (files == null) return 0;

        for (File file : files) {
            if (file.isFile()) {
                File target = new File(toDir, file.getName());
                boolean ok = file.renameTo(target);
                if (!ok) {

                    ok = copyFile(file, target);
                    if (ok) file.delete();
                }
                if (ok) count++;
            }
        }

        if (fromDir.list() != null && fromDir.list().length == 0) {
            fromDir.delete();
        }

        return count;
    }

    private static boolean copyFile(File src, File dst) {
        try {
            FileInputStream fis = new FileInputStream(src);
            FileOutputStream fos = new FileOutputStream(dst);
            byte[] buf = new byte[8192];
            int len;
            while ((len = fis.read(buf)) > 0) {
                fos.write(buf, 0, len);
            }
            fos.flush();
            fos.close();
            fis.close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static java.util.List<String> detectSdCards(Context context) {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        String primary = null;
        try {
            primary = Environment.getExternalStorageDirectory().getAbsolutePath();
        } catch (Throwable ignored) {
        }
        if (Sdk.VER >= 21) {
            try {
                Object sm = context.getSystemService("storage");
                if (sm != null) {
                    Object vols = sm.getClass().getMethod("getVolumeList").invoke(sm);
                    if (vols instanceof Object[]) {
                        for (Object v : (Object[]) vols) {
                            try {
                                String path = (String) v.getClass().getMethod("getPath").invoke(v);
                                boolean isPrimary = Boolean.TRUE.equals(
                                        v.getClass().getMethod("isPrimary").invoke(v));
                                boolean isEmulated = Boolean.TRUE.equals(
                                        v.getClass().getMethod("isEmulated").invoke(v));
                                if (path == null || isPrimary || isEmulated) continue;
                                if (primary != null && path.equals(primary)) continue;
                                addSdIfWritable(out, path);
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        String[] candidates = {
                "/storage/sdcard1", "/storage/sdcard2",
                "/mnt/sdcard1", "/mnt/sdcard2",
                "/mnt/extSdCard", "/storage/extSdCard"
        };
        for (String p : candidates) addSdIfWritable(out, p);
        return out;
    }

    private static void addSdIfWritable(java.util.ArrayList<String> out, String path) {
        for (String s : out) if (path.equals(s)) return;
        try {
            File d = new File(path);
            if (d.exists() && d.isDirectory() && d.canWrite()) out.add(path);
        } catch (Throwable ignored) {
        }
    }

    private static void ensureDir(File dir) {
        if (dir != null && !dir.exists()) {
            dir.mkdirs();
        }
    }

    private static String resolveRedirect(String urlString) {
        return resolveRedirect(urlString, 0);
    }

    private static String resolveRedirect(String urlString, int hop) {
        if (hop > 8) return urlString;
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlString);
            java.net.URLConnection rawConn = url.openConnection();
            if (!(rawConn instanceof HttpURLConnection)) {
                return urlString;
            }
            conn = (HttpURLConnection) rawConn;
            com.crmusic.legacy.api.ApiClient.applyLineAuth(conn, urlString);
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", ApiClient.getUserAgent());

            int code = conn.getResponseCode();

            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = conn.getHeaderField("Location");
                if (location != null && location.trim().length() > 0) {
                    conn.disconnect();

                    String next = location.trim();
                    if (!next.startsWith("http://") && !next.startsWith("https://")) {
                        URL base = new URL(urlString);
                        if (next.startsWith("/")) {
                            next = base.getProtocol() + "://" + base.getHost()
                                    + (base.getPort() != -1 && base.getPort() != base.getDefaultPort()
                                       ? ":" + base.getPort() : "") + next;
                        } else {
                            String dir = base.getPath();
                            int slash = dir.lastIndexOf('/');
                            if (slash >= 0) dir = dir.substring(0, slash + 1); else dir = "/";
                            next = base.getProtocol() + "://" + base.getHost()
                                    + (base.getPort() != -1 && base.getPort() != base.getDefaultPort()
                                       ? ":" + base.getPort() : "") + dir + next;
                        }
                    }

                    String safeNext = com.crmusic.legacy.api.ApiClient.netSafeUrl(next);
                    if (safeNext.equals(urlString)) return urlString;
                    return resolveRedirect(safeNext, hop + 1);
                }

                return urlString;
            }

            if (code == 200) {
                String contentType = conn.getContentType();
                if (contentType != null && (contentType.contains("audio") || contentType.contains("mpeg"))) {
                    return urlString;
                }
                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), "UTF-8"));
                String body = reader.readLine();
                reader.close();
                if (body != null && body.trim().startsWith("http")) {
                    return com.crmusic.legacy.api.ApiClient.forceHttps(body.trim());
                }
            }
            return urlString;
        } catch (Exception e) {
            e.printStackTrace();
            return urlString;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static boolean httpDownload(Context context, String urlStr, String fileName, ProgressCallback callback) {
        return httpDownload(context, urlStr, fileName, callback, null);
    }

    private static boolean httpDownload(Context context, String urlStr, String fileName,
                                        ProgressCallback callback, DlTask task) {
        return httpDownload(urlStr, getDownloadDir(context), fileName, callback, task);
    }

    private static boolean isSharedStoragePath(String path) {
        if (path == null || path.length() == 0) return false;
        String p = path.toLowerCase();
        if (p.startsWith("/storage/emulated/0/android/")) return false;
        return p.startsWith("/storage/emulated/0/")
                || p.startsWith("/sdcard/")
                || p.startsWith("/mnt/sdcard/");
    }

    private static boolean httpDownload(String urlStr, File dir, String fileName, ProgressCallback callback) {
        return httpDownload(urlStr, dir, fileName, callback, null);
    }

    private static boolean httpDownload(String urlStr, File dir, String fileName, ProgressCallback callback,
                                        DlTask task) {
        File file = new File(dir, fileName);
        File tmp = null;
        boolean writing = true;
        HttpURLConnection conn = null;
        InputStream is = null;
        FileOutputStream fos = null;
        try {
            if (task != null && task.cancelled) return false;
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
                fail("下载路径不可用，请检查目录或更换下载位置：" + dir.getAbsolutePath());
                return false;
            }

            tmp = File.createTempFile("crdl-", ".part", dir);
            fos = new FileOutputStream(tmp);
            writing = false;
            urlStr = com.crmusic.legacy.api.ApiClient.forceHttps(urlStr);

            int code = 0;
            for (int attempt = 0; attempt < 3; attempt++) {
                URL url = new URL(urlStr);

                java.net.URLConnection rawConn = url.openConnection();
                if (!(rawConn instanceof HttpURLConnection)) {
                    fail("下载地址不是HTTP链接(协议=" + url.getProtocol() + ", 实现=" + rawConn.getClass().getName() + ")");
                    return false;
                }
                conn = (HttpURLConnection) rawConn;
                com.crmusic.legacy.api.ApiClient.applyLineAuth(conn, urlStr);
                if (task != null) task.conn = conn;
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);

                conn.setInstanceFollowRedirects(true);
                code = conn.getResponseCode();
                if (task != null) task.httpStatus = code;
                if (code == 200) break;
                try { conn.disconnect(); } catch (Throwable ignored) { }
                if (task != null && task.cancelled) return false;
                if (attempt >= 2) break;
                boolean retriable = (code >= 300 && code < 400) || code >= 500
                        || code == 408 || code == 429;
                if (!retriable) break;

                String next = resolveRedirect(urlStr, 0);
                if (next != null && next.length() > 0 && !next.equals(urlStr)) urlStr = next;
                try { Thread.sleep(400); } catch (InterruptedException ignored) { }
            }
            if (code != 200) {
                if (fileName.endsWith(".mp3")) audioStatus.set(Integer.valueOf(code));
                fail("服务器返回 HTTP " + code + "(" + httpCodeHint(code) + ")");
                return false;
            }
            is = conn.getInputStream();
            int contentLength = conn.getContentLength();
            byte[] buf = new byte[8192];
            int len;
            long totalRead = 0;
            int lastProgress = -1;
            while ((len = is.read(buf)) != -1) {
                if (task != null && task.cancelled) return false;
                writing = true;
                fos.write(buf, 0, len);
                writing = false;
                totalRead += len;
                if (callback != null && contentLength > 0) {
                    int progress = (int) ((totalRead * 100L) / contentLength);
                    if (progress != lastProgress) {
                        lastProgress = progress;
                        callback.onProgress(progress);
                    }
                }
            }
            writing = true;
            fos.flush();
            if (task != null && task.cancelled) return false;
            if (totalRead <= 0) {
                fail("没有收到任何数据(歌曲直链可能已过期, 换个线路或稍后再试)");
                return false;
            }
            if (contentLength > 0 && totalRead != contentLength) {
                fail("下载中断: 只收到 " + totalRead + "/" + contentLength + " 字节");
                return false;
            }

            fos.close();
            fos = null;
            try { is.close(); } catch (Throwable ignored) { }
            is = null;
            if (task != null && task.cancelled) return false;

            if (!tmp.renameTo(file)) {
                fail("无法将临时文件保存到目标路径，请检查目录或更换下载位置：" + file.getAbsolutePath());
                return false;
            }
            if (callback != null) callback.onProgress(100);
            return true;
        } catch (Throwable e) {
            if (task != null && task.cancelled) return false;
            fail(writing ? storageFailure(e) : "网络请求失败，请检查连接或稍后重试：" + e.toString());
            return false;
        } finally {
            try { if (fos != null) fos.close(); } catch (Throwable ignored) { }
            try { if (is != null) is.close(); } catch (Throwable ignored) { }
            if (conn != null) conn.disconnect();
            if (task != null) task.conn = null;
            try { if (tmp != null) tmp.delete(); } catch (Throwable ignored) { }
        }
    }

    private static String storageFailure(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            String m = t.toString().toLowerCase(java.util.Locale.US);
            if (m.contains("enospc") || m.contains("edquot") || m.contains("no space left"))
                return "存储空间或配额不足，请清理空间后重试";
            if (t instanceof SecurityException || m.contains("eacces") || m.contains("eperm")
                    || m.contains("permission denied") || m.contains("operation not permitted"))
                return "没有写入权限，请授权或改用应用专属目录";
            if (m.contains("erofs") || m.contains("read-only")) return "下载目录只读，请更换下载位置";
            if (m.contains("enoent") || m.contains("enotdir") || m.contains("eisdir") || m.contains("enodev"))
                return "下载路径不可用，请检查目录及存储卡";
        }
        return "写入下载目录失败，请检查目录及存储设备：" + error.toString();
    }

    private static final java.util.LinkedHashMap<String,Long> missingAudio = new java.util.LinkedHashMap<String,Long>();
    private static final ThreadLocal<Integer> audioStatus = new ThreadLocal<Integer>();
    private static synchronized boolean recentlyMissing(String key) {
        Long until = missingAudio.get(key);
        if (until == null) return false;
        if (android.os.SystemClock.elapsedRealtime() < until.longValue()) return true;
        missingAudio.remove(key);
        return false;
    }
    private static synchronized void rememberResult(String key, boolean success, Integer status) {
        if (success) missingAudio.remove(key);
        else if (Integer.valueOf(404).equals(status)) {
            missingAudio.put(key, android.os.SystemClock.elapsedRealtime() + 300000L);
            if (missingAudio.size() > 64) missingAudio.remove(missingAudio.keySet().iterator().next());
        }
    }
    private static final ThreadLocal<String> sFailReason = new ThreadLocal<String>();

    private static void fail(String reason) {
        sFailReason.set(reason);
        Log.w(TAG, "下载失败原因: " + reason);
    }

    public static String getLastFailReason() {
        String reason = sFailReason.get();
        return reason == null ? "原因未知" : reason;
    }

    private static String httpCodeHint(int code) {
        if (code == 403) return "被拒绝访问";
        if (code == 404) return "当前下载链接不可用";
        if (code == 416 || code == 403 || code == 400) return "直链失效";
        if (code >= 500) return "服务器故障";
        return "网络或直链问题";
    }

    private static boolean isHttpUrl(String url) {
        return url != null && (url.startsWith("http://") || url.startsWith("https://"));
    }

    private static void writeId3v1(File mp3, String title, String artist) {
        if (mp3 == null || !mp3.isFile() || mp3.length() < 128) return;
        java.io.RandomAccessFile raf = null;
        try {
            raf = new java.io.RandomAccessFile(mp3, "rw");
            long len = raf.length();

            if (len >= 128) {
                raf.seek(len - 128);
                byte[] tail = new byte[3];
                raf.readFully(tail);
                if (tail[0] == 'T' && tail[1] == 'A' && tail[2] == 'G') {
                    len -= 128;
                    raf.setLength(len);
                }
            }
            byte[] tag = new byte[128];
            tag[0] = 'T'; tag[1] = 'A'; tag[2] = 'G';
            putGbkField(tag, 3, title, 30);
            putGbkField(tag, 33, artist, 30);

            tag[127] = (byte) 0xFF;
            raf.seek(len);
            raf.write(tag);
        } catch (Throwable ignored) {
        } finally {
            if (raf != null) {
                try { raf.close(); } catch (Throwable ignored) { }
            }
        }
    }

    private static void putGbkField(byte[] dst, int offset, String value, int maxLen) {
        if (value == null || value.length() == 0) return;
        try {
            byte[] b = value.getBytes("GBK");
            int n = 0;
            while (n < b.length) {
                int step = ((b[n] & 0xFF) >= 0x81) ? 2 : 1;
                if (n + step > maxLen) break;
                n += step;
            }
            System.arraycopy(b, 0, dst, offset, n);
        } catch (Throwable ignored) {
        }
    }

    private static String normalizeRemoteUrl(String url, long songId) {
        if (isHttpUrl(url)) return url;
        if (songId > 0) return com.crmusic.legacy.api.ApiClient.getBaseUrl() + "/v1/music/url/?id=" + songId;
        return null;
    }

    private static String applyDownloadQuality(Context context, String url) {
        if (url == null || url.length() == 0 || context == null) return url;
        try {
            return AudioQuality.applyBr(url, AudioQuality.resolveDownload(context));
        } catch (Throwable t) {
            return url;
        }
    }

public static boolean downloadSongFull(Context context, long songId, String songName,
                                            String songArtist, String songUrl, String coverUrl) {

        try {
            songUrl = normalizeRemoteUrl(songUrl, songId);
            if (songUrl == null) {
                fail("本地导入歌曲没有云端地址, 无需下载");
                return false;
            }
            songUrl = applyDownloadQuality(context, songUrl);
            String resolvedUrl = resolveRedirect(songUrl);
            boolean mp3 = httpDownload(context, resolvedUrl, songId + ".mp3", null);
            if (!mp3) return false;
            writeId3v1(new File(getDownloadDir(context), songId + ".mp3"), songName, songArtist);

            int lyricResult = downloadLyrics(context, songId);
            boolean hasLrc = lyricResult == 1 || lyricResult == 2 || lyricResult == 3;
            int tlyricFlag = lyricResult == 2 ? LYRIC_TRANS_YES
                    : (lyricResult == 0 || lyricResult == 1 ? LYRIC_TRANS_NO : LYRIC_TRANS_UNKNOWN);
            int yrcResult = downloadYrc(context, songId);
            int yrcFlag = yrcResult == 1 ? LYRIC_TRANS_YES
                    : (yrcResult == 0 ? LYRIC_TRANS_NO : LYRIC_TRANS_UNKNOWN);

            boolean hasCover = false;
            if (coverUrl != null && coverUrl.length() > 0) {
                if (isHttpUrl(coverUrl)) {
                    hasCover = httpDownload(context, coverUrl, songId + ".jpg", null);
                } else {

                    hasCover = new File(getDownloadDir(context), songId + ".jpg").exists();
                }
            }

            saveManifest(context, songId, songName, songArtist, hasCover, hasLrc, tlyricFlag, yrcFlag);
            return mp3;
        } catch (Exception e) {
            return false;
        }
    }

    public static void downloadSongFullAsync(final Context context, final long songId, final String songName,
                                            final String songArtist, final String songUrl, final String coverUrl,
                                            final ProgressCallback callback) {
        downloadSongFullAsync(context, songId, songName, songArtist, songUrl, coverUrl, callback, null, null);
    }

    public static void downloadSongFullAsync(final Context context, final long songId, final String songName,
                                            final String songArtist, final String songUrl, final String coverUrl,
                                            final ProgressCallback callback, final DlTask task,
                                            final StageListener stageListener) {
        new Thread(new Runnable() {
            @Override
            public void run() {

                boolean success = false;
                String key = com.crmusic.legacy.api.ApiClient.getBaseUrl() + "|" + AudioQuality.getDownload(context) + "|" + songId;
                if (task == null && recentlyMissing(key)) {
                    fail("当前链接暂不可用，可手动重试");
                    if (callback != null) callback.onComplete(false);
                    return;
                }
                try {
                    success = doDownloadSongTask(context, songId, songName, songArtist,
                            songUrl, coverUrl, callback, task, stageListener);
                } catch (Throwable t) {
                    fail("下载未完成：" + t.toString());
                }
                rememberResult(key, success, audioStatus.get());
                if (callback != null) callback.onComplete(success);
            }
        }).start();
    }

    private static boolean isDirWritable(File dir) {
        if (dir == null) return false;
        try {
            if (!dir.exists() && !dir.mkdirs()) return false;
            if (!dir.isDirectory()) return false;
            File probe = new File(dir, ".crmusic_write_test");
            FileOutputStream fos = new FileOutputStream(probe);
            fos.write(1);
            fos.close();
            boolean ok = probe.delete();
            return ok;
        } catch (Throwable t) {
            return false;
        }
    }

    private static File tryFallbackDownloadDir(Context context) {
        try {
            if ("app".equals(getDownloadLocation(context))) return null;
            setDownloadLocation(context, "app");
            setCustomPath(context, null);
            return getAppDownloadDir(context);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean doDownloadSongTask(Context context, long songId, String songName,
                                              String songArtist, String songUrl, String coverUrl,
                                              ProgressCallback callback, DlTask task,
                                              StageListener stageListener) {
        notifyStage(stageListener, STAGE_AUDIO);
        if (task != null && task.cancelled) return false;

        if (songId > 0 && com.crmusic.legacy.api.MusicSource.isServerPlayUrl(songUrl)) {
            com.crmusic.legacy.api.LoadChain.Result r =
                    com.crmusic.legacy.api.LoadChain.resolve(context, songId, 320, songUrl);
            if (r.kind == com.crmusic.legacy.api.LoadChain.KIND_FAIL) {
                fail("无法获取下载地址（加载链路: "
                        + com.crmusic.legacy.api.LoadChain.modeNames(context)[
                        com.crmusic.legacy.api.LoadChain.indexOfMode(context,
                                com.crmusic.legacy.api.LoadChain.getMode(context))] + "）");
                return false;
            }
            if (r.kind == com.crmusic.legacy.api.LoadChain.KIND_URL) songUrl = r.url;
            else if (r.serverUrl != null && r.serverUrl.length() > 0) songUrl = r.serverUrl;
        }

        File dir = getDownloadDir(context);
        if (dir == null || !isDirWritable(dir)) {

            File fallback = tryFallbackDownloadDir(context);
            if (fallback != null && isDirWritable(fallback)) {
                Log.w(TAG, "下载目录不可写, 已自动切回应用专属目录: " + fallback.getAbsolutePath());
                dir = fallback;
            } else {
                String where = dir == null ? "(未知)" : dir.getAbsolutePath();

                String tail = isSharedStoragePath(where)
                        ? "\nAndroid 10 及以上不允许直接写共享目录，请改到应用专属目录"
                        : "";
                fail("下载目录不可写, 请在设置中更换下载位置:\n" + where + tail);
                return false;
            }
        }
        String remoteUrl = normalizeRemoteUrl(songUrl, songId);
        if (remoteUrl == null) {
            fail("本地导入歌曲没有云端地址, 无需下载");
            return false;
        }
        remoteUrl = applyDownloadQuality(context, remoteUrl);
        String resolvedUrl = resolveRedirect(remoteUrl);
        boolean mp3 = httpDownload(context, resolvedUrl, songId + ".mp3", callback, task);

        if (!mp3) {
            Log.w(TAG, "音频下载失败 songId=" + songId + " url=" + remoteUrl + " dir=" + getDownloadDir(context));
            return false;
        }
        writeId3v1(new File(getDownloadDir(context), songId + ".mp3"), songName, songArtist);
        if (task != null && task.cancelled) return false;

        notifyStage(stageListener, STAGE_LYRIC);

        int lyricResult = downloadLyrics(context, songId);
        boolean hasLrc = lyricResult == 1 || lyricResult == 2 || lyricResult == 3;
        int tlyricFlag = lyricResult == 2 ? LYRIC_TRANS_YES
                : (lyricResult == 0 || lyricResult == 1 ? LYRIC_TRANS_NO : LYRIC_TRANS_UNKNOWN);
        int yrcResult = downloadYrc(context, songId);
        int yrcFlag = yrcResult == 1 ? LYRIC_TRANS_YES
                : (yrcResult == 0 ? LYRIC_TRANS_NO : LYRIC_TRANS_UNKNOWN);
        if (task != null && task.cancelled) return false;

        notifyStage(stageListener, STAGE_COVER);
        boolean hasCover = false;
        if (coverUrl != null && coverUrl.length() > 0) {
            if (isHttpUrl(coverUrl)) {
                hasCover = httpDownload(context, coverUrl, songId + ".jpg", callback, task);
            } else {

                hasCover = new File(getDownloadDir(context), songId + ".jpg").exists();
            }
        }
        if (task != null && task.cancelled) return false;

        saveManifest(context, songId, songName, songArtist, hasCover, hasLrc, tlyricFlag, yrcFlag);
        return true;
    }

    private static void notifyStage(StageListener l, int stage) {
        if (l == null) return;
        try {
            l.onStage(stage);
        } catch (Throwable ignored) {
        }
    }

    public static void downloadSongWithDialog(final Activity activity, final String url, final long songId,
                                              final String name, final String artist, final String coverUrl) {
        if (activity == null) return;
        final DlTask task = new DlTask();
        final boolean[] completed = { false };
        final ProgressDialog progressDialog = new ProgressDialog(activity);
        progressDialog.setTitle(R.string.downloading);
        progressDialog.setMessage(activity.getString(R.string.preparing_download));
        progressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progressDialog.setMax(100);
        progressDialog.setProgress(0);

        progressDialog.setCancelable(true);

        if (Sdk.VER >= 5) {
            try {
                progressDialog.setCanceledOnTouchOutside(false);
            } catch (Throwable ignored) {
            }
        }

        final int[] stageNow = { STAGE_AUDIO };
        final boolean[] confirmShowing = { false };

        final Runnable askCancel = new Runnable() {
            @Override
            public void run() {
                if (activity.isFinishing() || confirmShowing[0]) return;
                confirmShowing[0] = true;
                final android.content.DialogInterface.OnClickListener yes =
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        confirmShowing[0] = false;
                        if (completed[0]) return;
                        task.cancelled = true;
                        HttpURLConnection c = task.conn;
                        if (c != null) {
                            try {
                                c.disconnect();
                            } catch (Throwable ignored) {
                            }
                        }
                        Toast.makeText(activity, R.string.cancel_dl_done, Toast.LENGTH_SHORT).show();
                    }
                };
                final android.content.DialogInterface.OnClickListener no =
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        confirmShowing[0] = false;

                        if (!activity.isFinishing() && !completed[0]) {
                            try {
                                progressDialog.show();
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                };
                try {
                    android.app.AlertDialog cancelDlg = new android.app.AlertDialog.Builder(activity)
                            .setTitle(R.string.cancel_dl_title)
                            .setMessage(R.string.cancel_dl_msg)
                            .setCancelable(false)
                            .setPositiveButton(R.string.cancel_dl_yes, yes)
                            .setNegativeButton(R.string.cancel_dl_no, no)
                            .show();
                    DialogTint.applyAuto(activity, cancelDlg);
                } catch (Throwable t1) {

                    try {
                        android.app.AlertDialog cancelDlg2 = new android.app.AlertDialog.Builder(activity, android.R.style.Theme_Holo_Light_Dialog)
                                .setTitle(R.string.cancel_dl_title)
                                .setMessage(R.string.cancel_dl_msg)
                                .setPositiveButton(R.string.cancel_dl_yes, yes)
                                .setNegativeButton(R.string.cancel_dl_no, no)
                                .show();
                        DialogTint.applyAuto(activity, cancelDlg2);
                    } catch (Throwable t2) {
                        confirmShowing[0] = false;
                    }
                }
            }
        };

        progressDialog.setButton(android.content.DialogInterface.BUTTON_NEGATIVE,
                activity.getString(R.string.cancel), new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        new android.os.Handler(android.os.Looper.getMainLooper()).post(askCancel);
                    }
                });

        progressDialog.setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(android.content.DialogInterface dialog) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(askCancel);
            }
        });
        progressDialog.show();

        downloadSongFullAsync(activity, songId, name, artist, url, coverUrl,
                new ProgressCallback() {
                    @Override
                    public void onProgress(final int progress) {
                        activity.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (task.cancelled) return;
                                if (progressDialog.isShowing()) {
                                    progressDialog.setProgress(progress);
                                    int st = stageNow[0];
                                    String stageStr;
                                    if (st == STAGE_COVER) stageStr = activity.getString(R.string.dl_stage_cover);
                                    else if (st == STAGE_LYRIC) stageStr = activity.getString(R.string.dl_stage_lyric);
                                    else stageStr = activity.getString(R.string.dl_stage_audio);
                                    progressDialog.setMessage(stageStr + " " + progress + "%");
                                }
                            }
                        });
                    }

@Override
                    public void onComplete(final boolean success) {
                        final String reason = getLastFailReason();
                        activity.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                completed[0] = true;
                                if (!activity.isFinishing() && progressDialog.isShowing()) {

                                    try {
                                        progressDialog.dismiss();
                                    } catch (Throwable ignored) {
                                    }
                                }
                                if (task.cancelled) {

                                } else if (success) {
                                    Toast.makeText(activity, R.string.download_complete, Toast.LENGTH_SHORT).show();
                                } else {

                                    showDownloadFailDialog(activity, songId, name, reason);
                                }
                            }
                        });
                    }
                },
                task,
                new StageListener() {
                    @Override
                    public void onStage(final int stage) {
                        activity.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                stageNow[0] = stage;
                                if (progressDialog.isShowing()) {
                                    if (stage == STAGE_LYRIC) {
                                        progressDialog.setMessage(activity.getString(R.string.dl_stage_lyric));
                                    } else if (stage == STAGE_COVER) {
                                        progressDialog.setMessage(activity.getString(R.string.dl_stage_cover) + " …");
                                    } else {
                                        progressDialog.setMessage(activity.getString(R.string.dl_stage_audio) + " …");
                                    }
                                }
                            }
                        });
                    }
                });
    }

    private static void showDownloadFailDialog(final Activity activity, final long songId, final String name, final String reason) {
        if (activity == null || activity.isFinishing()) return;
        final String report = buildFailReport(activity, songId, name, reason);
        try {
            new android.app.AlertDialog.Builder(activity)
                    .setTitle(R.string.download_failed)
                    .setMessage(report)
                    .setPositiveButton(R.string.dl_copy_and_report, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            copyToClipboard(activity, report);
                            Toast.makeText(activity, R.string.dl_report_sent, Toast.LENGTH_SHORT).show();
                            try {
                                com.crmusic.legacy.CrashRecorder rec = com.crmusic.legacy.CrashRecorder.getInstance();
                                if (rec != null) rec.sendFeedback(report);
                            } catch (Throwable ignored) {
                            }
                        }
                    })
                    .setNeutralButton(R.string.dl_copy, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            copyToClipboard(activity, report);
                        }
                    })
                    .setNegativeButton(R.string.dl_ok, null)
                    .show();
        } catch (Throwable t) {
            Toast.makeText(activity, activity.getString(R.string.download_failed) + ": " + reason,
                    Toast.LENGTH_LONG).show();
        }
    }

    private static String buildFailReport(Context context, long songId, String name, String reason) {
        StringBuilder sb = new StringBuilder();
        sb.append("下载失败\n");
        sb.append("歌曲: ").append(name == null ? "(未知)" : name).append("\n");
        sb.append("歌曲ID: ").append(songId).append("\n");
        sb.append("原因: ").append(reason).append("\n");
        sb.append("线路: ").append(com.crmusic.legacy.api.ApiClient.getBaseUrl()).append("\n");
        try {
            java.io.File dir = getDownloadDir(context);
            sb.append("保存目录: ").append(dir.getAbsolutePath())
                    .append(dir.exists() ? "" : "(不存在)").append("\n");
            java.io.File sd = android.os.Environment.getExternalStorageDirectory();
            sb.append("存储可用: ")
                    .append(sd != null && sd.exists() && sd.canWrite() ? "是" : "否").append("\n");
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }

    private static void copyToClipboard(Context context, String text) {
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setText(text);
        } catch (Throwable ignored) {
        }
    }

    public static void saveManifest(Context context, long songId, String name, String artist,
                                    boolean hasCover, boolean hasLrc, boolean hasTlyric) {
        saveManifest(context, songId, name, artist, hasCover, hasLrc, hasTlyric, false);
    }

    public static void saveManifest(Context context, long songId, String name, String artist,
                                    boolean hasCover, boolean hasLrc, boolean hasTlyric,
                                    boolean hasYrc) {
        saveManifest(context, songId, name, artist, hasCover, hasLrc,
                hasTlyric ? LYRIC_TRANS_YES : LYRIC_TRANS_NO,
                hasYrc ? LYRIC_TRANS_YES : LYRIC_TRANS_NO);
    }

    public static void saveManifest(Context context, long songId, String name, String artist,
                                    boolean hasCover, boolean hasLrc,
                                    int tlyricFlag, int yrcFlag) {
        try {
            JSONObject json = new JSONObject();
            json.put("name", name);
            json.put("artist", artist);
            json.put("hasCover", hasCover);
            json.put("hasLrc", hasLrc);
            if (tlyricFlag != LYRIC_TRANS_UNKNOWN) {
                json.put("hasTlyric", tlyricFlag == LYRIC_TRANS_YES);
            }
            if (yrcFlag != LYRIC_TRANS_UNKNOWN) {
                json.put("hasYrc", yrcFlag == LYRIC_TRANS_YES);
            }
            File file = new File(getDownloadDir(context), songId + ".json");
            FileOutputStream fos = new FileOutputStream(file);
            fos.write(json.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Exception e) {

        }
    }

    public static String readLocalYrc(Context context, long songId) {
        try {
            File file = new File(getDownloadDir(context), songId + ".yrc");
            if (!file.exists() || file.length() == 0) return null;
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new java.io.FileInputStream(file), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append("\n");
            br.close();
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    public static int readManifestYrcFlag(Context context, long songId) {
        try {
            File file = new File(getDownloadDir(context), songId + ".json");
            if (!file.exists() || file.length() == 0) return LYRIC_TRANS_UNKNOWN;
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new java.io.FileInputStream(file), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            org.json.JSONObject j = new org.json.JSONObject(sb.toString());
            if (!j.has("hasYrc")) return LYRIC_TRANS_UNKNOWN;
            return j.optBoolean("hasYrc", false) ? LYRIC_TRANS_YES : LYRIC_TRANS_NO;
        } catch (Throwable t) {
            return LYRIC_TRANS_UNKNOWN;
        }
    }

    public static boolean deleteSong(Context context, long songId) {
        File dir = getDownloadDir(context);
        boolean ok = true;
        String[] exts = {".mp3", ".lrc", ".tlyric", ".yrc", ".jpg", ".json", ".mp3.part", ".jpg.part"};
        for (String ext : exts) {
            File f = new File(dir, songId + ext);
            if (f.exists()) ok = f.delete() && ok;
        }
        return ok;
    }

    public static boolean isSongDownloaded(Context context, long songId) {
        return new File(getDownloadDir(context), songId + ".mp3").exists();
    }

    public static String getSongPath(Context context, long songId) {
        File f = new File(getDownloadDir(context), songId + ".mp3");
        return f.exists() ? f.getAbsolutePath() : null;
    }

    public static String getCoverPath(Context context, long songId) {
        File f = new File(getDownloadDir(context), songId + ".jpg");
        return f.exists() ? f.getAbsolutePath() : null;
    }

    static int downloadYrc(Context context, long songId) {
        try {
            if (!com.crmusic.legacy.util.YrcMode.allowReal(context)) return -1;
            String raw = com.crmusic.legacy.api.YrcApi.fetchKnown(songId);
            if (raw == null) return -1;
            if (raw.trim().length() == 0) return 0;
            File dir = getDownloadDir(context);
            File f = new File(dir, songId + ".yrc");
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(raw.getBytes("UTF-8"));
            fos.close();
            return 1;
        } catch (Throwable t) {
            return -1;
        }
    }

    static int downloadLyrics(Context context, long songId) {
        try {
            String lyric = null;
            String tlyric = null;
            boolean transKnown = false;

            try {
                String url = ApiClient.getBaseUrl() + "/v1/music/lyric2/?id=" + songId;
                String resp = ApiClient.httpGetPublic(url);
                if (resp != null && resp.trim().startsWith("{")) {
                    org.json.JSONObject j = new org.json.JSONObject(resp.trim());
                    if (j.optBoolean("ok", false)) {
                        lyric = j.optString("lyric", "");
                        tlyric = j.optString("tlyric", "");
                        transKnown = true;
                    }
                }
            } catch (Throwable ignored) {
            }

            if (lyric == null || lyric.length() == 0) {
                String legacy = ApiClient.getLyric(songId);
                if (legacy != null && legacy.length() > 0) {
                    lyric = legacy;
                    transKnown = false;
                } else {
                    return transKnown ? 0 : -1;
                }
            }

            File dir = getDownloadDir(context);
            File lrc = new File(dir, songId + ".lrc");
            FileOutputStream fos = new FileOutputStream(lrc);
            fos.write(lyric.getBytes("UTF-8"));
            fos.close();
            boolean transOk = false;
            if (tlyric != null && tlyric.trim().length() > 0) {
                try {
                    File tl = new File(dir, songId + ".tlyric");
                    FileOutputStream f2 = new FileOutputStream(tl);
                    f2.write(tlyric.getBytes("UTF-8"));
                    f2.close();
                    transOk = true;
                } catch (Throwable ignored) {

                    transKnown = false;
                }
            }
            if (transOk) return 2;
            if (!transKnown) return 3;
            return 1;
        } catch (Throwable t) {
            return -1;
        }
    }

    public static final int LYRIC_TRANS_UNKNOWN = -1;
    public static final int LYRIC_TRANS_NO = 0;
    public static final int LYRIC_TRANS_YES = 1;

    public static int readManifestTransFlag(Context context, long songId) {
        try {
            File file = new File(getDownloadDir(context), songId + ".json");
            if (!file.exists() || file.length() == 0) return LYRIC_TRANS_UNKNOWN;
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new java.io.FileInputStream(file), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            org.json.JSONObject j = new org.json.JSONObject(sb.toString());
            if (!j.has("hasTlyric")) return LYRIC_TRANS_UNKNOWN;
            return j.optBoolean("hasTlyric", false) ? LYRIC_TRANS_YES : LYRIC_TRANS_NO;
        } catch (Throwable t) {
            return LYRIC_TRANS_UNKNOWN;
        }
    }

    public static String readLocalTlyric(Context context, long songId) {
        try {
            File file = new File(getDownloadDir(context), songId + ".tlyric");
            if (!file.exists() || file.length() == 0) return null;
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new java.io.FileInputStream(file), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append("\n");
            br.close();
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    public static String readLocalLyrics(Context context, long songId) {
        try {
            File file = new File(getDownloadDir(context), songId + ".lrc");
            if (!file.exists()) return null;
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new java.io.FileInputStream(file), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append("\n");
            br.close();
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    public static DownloadedSong readManifest(Context context, long songId) {
        DownloadedSong ds = new DownloadedSong();
        ds.songId = songId;
        File dir = getDownloadDir(context);
        ds.mp3File = new File(dir, songId + ".mp3");
        ds.lrcFile = new File(dir, songId + ".lrc");
        ds.jpgFile = new File(dir, songId + ".jpg");
        try {
            File manifest = new File(dir, songId + ".json");
            if (manifest.exists()) {
                java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                        new java.io.FileInputStream(manifest), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
                JSONObject json = new JSONObject(sb.toString());
                ds.name = json.optString("name", "");
                ds.artist = json.optString("artist", "");
                ds.hasCover = json.optBoolean("hasCover", false);
                ds.hasLrc = json.optBoolean("hasLrc", false);
                ds.imported = json.optBoolean("import", false);
            }
        } catch (Exception e) {

        }
        if (ds.name.length() == 0) ds.name = "Unknown";
        return ds;
    }

    public static ArrayList<DownloadedSong> listDownloadedSongs(Context context) {
        File dir = getDownloadDir(context);
        File[] files;
        try {
            files = dir.listFiles();
        } catch (Throwable ignored) {
            files = null;
        }
        ArrayList<DownloadedSong> songs = new ArrayList<DownloadedSong>();
        if (files == null) return songs;

        java.util.TreeMap<Long, Boolean> idMap = new java.util.TreeMap<Long, Boolean>();
        for (File f : files) {
            String name = f.getName();
            int dot = name.lastIndexOf(".");
            if (dot < 0) continue;
            String base = name.substring(0, dot);
            String ext = name.substring(dot + 1);
            if (ext.equals("mp3")) {
                try { idMap.put(Long.parseLong(base), Boolean.TRUE); }
                catch (NumberFormatException e) { }
            }
        }

        java.util.List<Long> ids = new java.util.ArrayList<Long>(idMap.keySet());
        for (int i = ids.size() - 1; i >= 0; i--) {
            DownloadedSong ds = readManifest(context, ids.get(i));
            ds.complete = ds.mp3File.exists() && ds.mp3File.length() > 0;
            songs.add(ds);
        }
        return songs;
    }

    public static File[] listAllFiles(Context context) {
        File dir = getDownloadDir(context);
        File[] files;
        try {
            files = dir.listFiles();
        } catch (Throwable ignored) {
            files = null;
        }
        if (files == null || files.length == 0) return new File[0];
        java.util.Arrays.sort(files, new java.util.Comparator<File>() {
            public int compare(File a, File b) {
                if (Sdk.VER >= 19) {
                    return Long.compare(b.lastModified(), a.lastModified());
                }
                long diff = b.lastModified() - a.lastModified();
                return diff > 0 ? 1 : (diff < 0 ? -1 : 0);
            }
        });
        return files;
    }

    public static File getUpdateDir(Context context) {
        File dir = new File(context.getFilesDir(), "UpdateApk");
        ensureDir(dir);
        return dir;
    }

    public static void installApk(Context context, File apkFile) throws Exception {
        if (apkFile == null || !apkFile.exists() || apkFile.length() == 0) {
            throw new Exception("更新包不存在或为空");
        }
        Intent install = new Intent(Intent.ACTION_VIEW);
        if (Sdk.VER >= 24) {
            install.setDataAndType(ApkProvider.getUriForFile(apkFile),
                    "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            File readable = externalReadableCopy(context, apkFile);
            install.setDataAndType(Uri.fromFile(readable),
                    "application/vnd.android.package-archive");
        }
        install.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(install);
    }

    private static File externalReadableCopy(Context context, File src) throws Exception {
        File dir = null;
        if (Sdk.VER >= 8) {
            try {
                File ext = context.getExternalFilesDir(null);
                if (ext != null) dir = new File(ext, "UpdateApk");
            } catch (Throwable ignored) {
            }
        }
        if (dir == null) {

            dir = new File(Environment.getExternalStorageDirectory(), "Download");
        }
        if (!dir.exists() && !dir.mkdirs()) {
            throw new Exception("外部目录不可用, 无法复制更新包: " + dir.getAbsolutePath());
        }
        File target = new File(dir, src.getName());
        if (target.exists() && target.length() == src.length()) return target;
        InputStream in = new FileInputStream(src);
        FileOutputStream out = new FileOutputStream(target);
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        } finally {
            try { out.close(); } catch (Throwable ignored) {}
            try { in.close(); } catch (Throwable ignored) {}
        }
        if (target.length() != src.length()) {
            target.delete();
            throw new Exception("复制更新包不完整");
        }
        return target;
    }

    public static void downloadFileToDirAsync(final String url, final File dir, final String fileName,
                                              final ProgressCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = httpDownload(url, dir, fileName, callback);
                if (callback != null) callback.onComplete(ok);
            }
        }).start();
    }

    public static void downloadFileAsync(final Context context, final String url, final String fileName,
                                         final ProgressCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = httpDownload(context, url, fileName, callback);
                if (callback != null) callback.onComplete(ok);
            }
        }).start();
    }

    public static class DownloadedSong {
        public long songId;
        public String name = "";
        public String artist = "";
        public boolean hasCover;
        public boolean hasLrc;
        public boolean complete;

        public boolean imported;
        public File mp3File;
        public File lrcFile;
        public File jpgFile;
    }

    public static final long IMPORT_ID_FLOOR = 1000000000000L;

    public static boolean isImportedSong(Context context, long songId) {
        if (songId <= 0) return true;
        if (songId >= IMPORT_ID_FLOOR) return true;
        try {
            File manifest = new File(getDownloadDir(context), songId + ".json");
            if (!manifest.exists() || manifest.length() == 0) return false;
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new java.io.FileInputStream(manifest), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            return new JSONObject(sb.toString()).optBoolean("import", false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void markImported(Context context, long songId) {
        try {
            File manifest = new File(getDownloadDir(context), songId + ".json");
            if (!manifest.exists() || manifest.length() == 0) return;
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new java.io.FileInputStream(manifest), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            JSONObject json = new JSONObject(sb.toString());
            json.put("import", true);
            FileOutputStream fos = new FileOutputStream(manifest);
            fos.write(json.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Throwable t) {

        }
    }
}
