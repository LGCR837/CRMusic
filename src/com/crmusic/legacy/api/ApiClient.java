package com.crmusic.legacy.api;

import com.crmusic.legacy.util.Sdk;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;

import org.json.JSONArray;
import org.json.JSONObject;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import com.crmusic.legacy.model.SearchResult;
import com.crmusic.legacy.model.Song;

public class ApiClient {

    private static final String HOST_DEFAULT = "ii.reverie.dpdns.org/ocmusic";

    public static final String FOLLOW_START = "@start";

    public static final String HOST_RAINY = "iiii.rainyday.top";
    private static final int CONNECT_TIMEOUT = 15000;
    private static final int READ_TIMEOUT = 15000;

    private static Context sApp;

    private static String pref(String key, String def) {
        if (sApp != null) {
            try {
                String v = sApp.getSharedPreferences("crmusic_prefs", Context.MODE_PRIVATE)
                        .getString(key, def);
                if (v != null && v.length() > 0) return v;
            } catch (Throwable t) {   }
        }
        return def;
    }

    private static String resolveHost(String h) {
        if (h.startsWith("https://")) return h;
        if (h.startsWith("http://")) {

            if (Sdk.VER >= 28 && !isHttpOnlyHost(h.substring(7))) {
                return "https://" + h.substring(7);
            }
            return h;
        }
        if (Sdk.VER >= 28 && !isHttpOnlyHost(h)) {
            return "https://" + h;
        }
        return "http://" + h;
    }

    public static String getStartUrl() {
        return resolveHost(pref("start_url", HOST_DEFAULT));
    }

    public static String getBaseUrl() {
        String h = pref("base_url", FOLLOW_START);
        if (h == null || h.length() == 0 || FOLLOW_START.equals(h)) return getStartUrl();
        return resolveHost(h);
    }

    public static String getSyncUrl() {
        String h = pref("sync_url", FOLLOW_START);
        if (h == null || h.length() == 0 || FOLLOW_START.equals(h)) return getStartUrl();
        return resolveHost(h);
    }

    public static String describeHttpError(int code) {
        switch (code) {
            case 400: return "请求参数有误，请尝试更新客户端";
            case 401: return "登录状态已失效，请重新登录";
            case 403: return "拒绝访问";
            case 404: return "无法获取到对应内容，可能无版权或已下架";
            case 408: return "请求超时";
            case 429: return "请求过于频繁，请稍后再试";
            case 500:
            case 502:
            case 503:
            case 504: return "服务器繁忙，请稍后重试";
            default: return "请求失败 " + code;
        }
    }

    public interface ApiCallback {
        void onSuccess(SearchResult result);
        void onError(String error);
    }

    public interface LyricCallback {
        void onSuccess(String lyrics);
        void onError(String error);
    }

    public static String netSafeUrl(String url) {
        if (url == null) return null;
        if (Sdk.VER >= 28) {

            if (url.startsWith("http://") && !isHttpOnlyHost(url)) {
                return "https://" + url.substring(7);
            }
            return url;
        }
        if (Sdk.VER < 21 && url.startsWith("https://") && httpCapableHost(url)) {
            return "http://" + url.substring(8);
        }
        return url;
    }

    public static final String RAINY_API_KEY = null;

    public static void applyLineAuth(java.net.URLConnection conn, String url) {
        if (conn == null || url == null) return;
        try {
            if (!isRainyUrl(url)) return;
            if (RAINY_API_KEY != null) conn.setRequestProperty("Authorization", "Bearer " + RAINY_API_KEY);
        } catch (Throwable ignored) {
        }
    }

    private static boolean isRainyUrl(String url) {
        String host = url;
        int scheme = host.indexOf("://");
        if (scheme >= 0) host = host.substring(scheme + 3);
        int cut = host.indexOf('/');
        if (cut >= 0) host = host.substring(0, cut);
        cut = host.indexOf('?');
        if (cut >= 0) host = host.substring(0, cut);
        cut = host.indexOf(':');
        if (cut >= 0) host = host.substring(0, cut);
        return host.equals(HOST_RAINY) || host.endsWith("." + HOST_RAINY);
    }

    private static boolean isHttpOnlyHost(String h) {
        if (h == null) return false;
        String host = h;
        int scheme = h.indexOf("://");
        if (scheme >= 0) host = h.substring(scheme + 3);
        int cut = host.indexOf('/');
        if (cut >= 0) host = host.substring(0, cut);
        cut = host.indexOf(':');
        if (cut >= 0) host = host.substring(0, cut);
        return host.equals(HOST_RAINY) || host.endsWith("." + HOST_RAINY);
    }

    private static volatile String sLastNetError;

    public static void setLastNetError(String msg) {
        sLastNetError = msg;
    }

    public static String getLastNetError() {
        String s = sLastNetError;
        return s == null ? "" : s;
    }

    public static String describeNetException(Throwable t) {
        if (t == null) return "";
        String out = t.toString();
        if (out.length() > 140) out = out.substring(0, 140) + "…";
        return out;
    }

    public static void noteHttpStatus(int code, String path) {
        sLastNetError = "HTTP " + code
                + (path != null && path.length() > 0 ? " · " + path : "");
    }

    private static boolean httpCapableHost(String url) {
        String host;
        try {
            host = new java.net.URL(url).getHost();
        } catch (Throwable t) {
            return false;
        }
        if (host == null) return false;
        host = host.toLowerCase();
        return host.endsWith(".music.126.net") || host.equals("music.126.net")
                || host.equals("music.163.com") || host.endsWith(".music.163.com")
                || host.endsWith(".126.net") || host.endsWith(".127.net")
                || host.contains("reverie.dpdns.org")
                || host.endsWith(".blob.upstash.io");
    }

    public static String forceHttps(String url) {
        return netSafeUrl(url);
    }

    public static boolean isDirectAudioUrl(String url) {
        if (url == null) return false;
        String host;
        try {
            host = new java.net.URL(url).getHost();
        } catch (Throwable t) {
            return false;
        }
        if (host == null) return false;
        host = host.toLowerCase();
        return host.endsWith(".music.126.net") || host.equals("music.126.net")
                || host.equals("music.163.com") || host.endsWith(".music.163.com")
                || host.endsWith(".126.net") || host.endsWith(".127.net");
    }

    public static void search(String keyword, int limit, int offset, ApiCallback callback) {
        final String query = keyword;
        final int qLimit = limit;
        final int qOffset = offset;
        final ApiCallback cb = callback;

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {

                    if (query != null && query.trim().length() > 0) {
                        ArrayList<Song> local = NeteaseApi.search(query, qLimit, qOffset);
                        if (local == null) {
                            cb.onError("搜索失败，请检查网络后重试");
                            return;
                        }
                        SearchResult r = new SearchResult();
                        r.setItems(local);
                        r.setTotal(qOffset + local.size());
                        boolean more = local.size() >= qLimit;
                        r.setHasMore(more);
                        r.setNextOffset(more ? qOffset + qLimit : -1);
                        cb.onSuccess(r);
                        return;
                    }

                    StringBuilder urlBuilder = new StringBuilder(getBaseUrl() + "/v1/music/plaza/");
                    urlBuilder.append("?limit=").append(qLimit);
                    urlBuilder.append("&offset=").append(qOffset);

                    String response = httpGet(urlBuilder.toString());
                    SearchResult result = parseSearchResponse(response);
                    cb.onSuccess(result);
                } catch (Exception e) {
                    cb.onError(e.getMessage() != null ? e.getMessage() : "请求失败");
                }
            }
        }).start();
    }

    public static void loadPlaza(int limit, int offset, ApiCallback callback) {
        search(null, limit, offset, callback);
    }

    private static volatile String sUserAgent = null;

    private static String applyPlayQuality(String url) {
        if (url == null || url.length() == 0 || sApp == null) return url;
        try {
            return com.crmusic.legacy.util.AudioQuality.applyBr(
                    url, com.crmusic.legacy.util.AudioQuality.getPlay(sApp));
        } catch (Throwable t) {
            return url;
        }
    }

    public static android.content.Context getAppContext() {
        return sApp;
    }

    public static String[] fetchSongInfo(long songId) {
        if (songId <= 0) return null;
        String[] local = NeteaseApi.songDetail(songId);
        if (local == null || local.length < 3 || local[0].length() == 0) return null;
        return new String[]{local[0], local[1], forceHttps(local[2])};
    }

    public static void init(Context context) {
        if (context == null) return;
        if (sApp == null) {
            try {
                sApp = context.getApplicationContext();
            } catch (Throwable t) {
                sApp = context;
            }
        }
        if (sUserAgent != null) return;
        try {
            android.content.pm.PackageInfo pi = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            String suffix = (pi.versionName != null && pi.versionName.length() > 0)
                    ? "-" + pi.versionName : "";

            sUserAgent = "CRMusic/" + pi.versionCode + suffix + deviceSegment();
        } catch (Throwable t) {
            sUserAgent = "CRMusic" + deviceSegment();
        }
    }

    private static String deviceSegment() {
        try {
            return " (Linux; Android " + android.os.Build.VERSION.RELEASE
                    + "; " + android.os.Build.MODEL
                    + " Build/" + android.os.Build.DISPLAY + ")";
        } catch (Throwable t) {
            return "";
        }
    }

    public static String getUserAgent() {
        return sUserAgent != null ? sUserAgent : "CRMusic";
    }

    public interface ReportCallback {
        void onResult(boolean ok);
    }

    public static void reportSong(final long songId, final String name, final String artist,
                                  final String coverUrl, final ReportCallback callback) {
        if (songId <= 0) {
            if (callback != null) callback.onResult(false);
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    StringBuilder sb = new StringBuilder();
                    sb.append(getBaseUrl()).append("/v1/music/report/?id=").append(songId);
                    if (name != null && name.length() > 0) {
                        sb.append("&name=").append(URLEncoder.encode(name, "UTF-8"));
                    }
                    if (artist != null && artist.length() > 0) {
                        sb.append("&artist=").append(URLEncoder.encode(artist, "UTF-8"));
                    }
                    if (coverUrl != null && coverUrl.length() > 0) {
                        sb.append("&cover_url=").append(URLEncoder.encode(coverUrl, "UTF-8"));
                    }
                    String response = httpGet(sb.toString());
                    ok = response != null && new JSONObject(response).optBoolean("ok", false);
                } catch (Exception e) {

                }
                if (callback != null) callback.onResult(ok);
            }
        }).start();
    }

    public interface LyricsCallback2 {
        void onResult(String lyric, String tlyric, boolean hasTrans);
    }

    public static void loadLyrics2(long songId, final LyricsCallback2 callback) {
        final long id = songId;
        new Thread(new Runnable() {
            @Override
            public void run() {
                String lyric = null;
                String tlyric = null;
                boolean hasTrans = false;
                try {

                    String[] raw = NeteaseApi.lyricRaw(id);
                    if (raw != null && raw.length > 1 && raw[0].length() > 0) {
                        lyric = raw[0];
                        tlyric = raw[1];
                        hasTrans = tlyric != null && tlyric.length() > 0;
                    }

                    if (lyric == null || lyric.trim().length() == 0) {
                        String resp = httpGet(getBaseUrl() + "/v1/music/lyric2/?id=" + id);
                        if (resp != null && resp.trim().startsWith("{")) {
                            JSONObject json = new JSONObject(resp.trim());
                            if (json.optBoolean("ok", false)) {
                                lyric = json.optString("lyric", "");
                                tlyric = json.optString("tlyric", "");
                                hasTrans = json.optBoolean("has_trans", false)
                                        && tlyric != null && tlyric.length() > 0;
                            }
                        }
                    }
                } catch (Throwable t) {
                    Log.w("CRMusic", "loadLyrics2 failed: " + t.getMessage());
                }
                if (callback != null) callback.onResult(lyric, tlyric, hasTrans);
            }
        }).start();
    }

    public static void loadLyrics(long songId, final LyricCallback callback) {
        final long id = songId;

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {

                    if (com.crmusic.legacy.util.LocalLibrary.isLocalId(id)) {
                        String local = com.crmusic.legacy.util.LocalLibrary.readLyric(sApp, id);
                        if (local != null && local.trim().length() > 0) {
                            callback.onSuccess(local);
                        } else {
                            callback.onError("未找到同名歌词文件");
                        }
                        return;
                    }

                    String local = NeteaseApi.lyric(id);
                    if (local != null && local.trim().length() > 0) {
                        callback.onSuccess(local);
                        return;
                    }
                    String resp = httpGet(getBaseUrl() + "/v1/music/lyric/?id=" + id);
                    if (resp != null && resp.trim().startsWith("{")) {
                        JSONObject json = new JSONObject(resp.trim());
                        if (json.has("lyrics")) {
                            String lrc = json.optString("lyrics", "");
                            if (lrc.trim().length() > 0) {
                                callback.onSuccess(lrc);
                                return;
                            }
                        }
                    } else if (resp != null && resp.trim().length() > 0) {
                        callback.onSuccess(resp);
                        return;
                    }
                    callback.onError("歌词加载失败，请检查网络后重试");
                } catch (Throwable t) {
                    Log.e("CRMusic", "Lyrics load failed: " + t.getMessage());
                    callback.onError("歌词加载失败，请检查网络后重试");
                }
            }
        }).start();
    }

    public static String fetchCoverUrl(long songId) {
        if (songId <= 0) return null;
        String[] local = NeteaseApi.songDetail(songId);
        if (local == null || local.length < 3 || local[2].length() == 0) return null;
        return forceHttps(local[2]);
    }

    public static class PlaylistItem {
        public String id;
        public String name;
        public String creator;
        public int trackCount;
        public long playCount;
        public String coverUrl;
    }

    public static class ArtistItem {
        public long id;
        public String name;
        public String alias;
        public String coverUrl;
        public int albumSize;
        public int musicSize;
    }

    public static java.util.ArrayList<PlaylistItem> searchPlaylists(String keyword, int limit, int page) {
        if (keyword == null || keyword.trim().length() == 0) return null;
        int offset = (page > 1 ? page - 1 : 0) * limit;
        return NeteaseApi.searchPlaylists(keyword, limit, offset);
    }

    public static java.util.ArrayList<PlaylistItem> searchAlbums(String keyword, int limit, int page) {
        if (keyword == null || keyword.trim().length() == 0) return null;
        int offset = (page > 1 ? page - 1 : 0) * limit;
        return NeteaseApi.searchAlbums(keyword, limit, offset);
    }

    public static java.util.ArrayList<ArtistItem> searchArtists(String keyword, int limit, int page) {
        if (keyword == null || keyword.trim().length() == 0) return null;
        int offset = (page > 1 ? page - 1 : 0) * limit;
        return NeteaseApi.searchArtists(keyword, limit, offset);
    }

    public static java.util.ArrayList<Song> fetchHotSongs() {

        return NeteaseApi.hotSongs();
    }

    public static java.util.ArrayList<Song> fetchPlaylistDetail(String playlistId, String[] outMeta) {
        long pid = 0;
        try {
            pid = Long.parseLong(playlistId);
        } catch (Throwable ignored) {
        }
        if (pid <= 0) return null;
        NeteaseApi.PlaylistResult r = NeteaseApi.playlistDetail(pid);
        if (r == null) return null;
        if (outMeta != null && outMeta.length >= 3) {
            outMeta[0] = r.name;
            outMeta[1] = r.creator;
            outMeta[2] = r.cover;
            if (outMeta.length >= 4) {
                outMeta[3] = String.valueOf(r.trackCount > 0 ? r.trackCount : r.tracks.size());
            }
        }
        return r.tracks;
    }

    public static NeteaseApi.AlbumResult fetchAlbumDetail(long albumId) {
        return NeteaseApi.albumDetail(albumId);
    }

    public static NeteaseApi.ArtistResult fetchArtistDetail(long artistId, int albumLimit) {
        return NeteaseApi.artistDetail(artistId, albumLimit);
    }

    private static long safeLong(String s, long def) {
        try {
            return Long.parseLong(s);
        } catch (Throwable t) {
            return def;
        }
    }

    public static String getLyric(long songId) {

        String lrc = NeteaseApi.lyric(songId);
        return lrc == null ? "" : lrc;
    }

    public static String httpGetPublic(String urlString) {
        try {
            return httpGet(urlString);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String httpGet(String urlString) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                String out = httpGetOnce(urlString, 0);
                setLastNetError(null);
                return out;
            } catch (HttpStatusError e) {

                setLastNetError(e.code > 0 ? "HTTP " + e.code : e.getMessage());
                throw e;
            } catch (Exception e) {
                last = e;
                setLastNetError(describeNetException(e));
                if (attempt == 0) {
                    try { Thread.sleep(400); } catch (InterruptedException ignored) { }
                }
            }
        }
        throw last != null ? last : new Exception("请求失败");
    }

    private static class HttpStatusError extends Exception {
        final int code;

        HttpStatusError(String msg) {
            this(msg, -1);
        }

        HttpStatusError(String msg, int code) {
            super(msg);
            this.code = code;
        }
    }

    private static String httpGetOnce(String urlString, int hop) throws Exception {
        if (hop > 8) throw new HttpStatusError("重定向次数过多");
        urlString = forceHttps(urlString);
        HttpURLConnection conn = null;
        BufferedReader reader = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            applyLineAuth(conn, urlString);
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT);
            conn.setReadTimeout(READ_TIMEOUT);
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            conn.setRequestProperty("User-Agent", getUserAgent());

            conn.setInstanceFollowRedirects(false);

            int responseCode = conn.getResponseCode();
            if (responseCode == 301 || responseCode == 302 || responseCode == 303
                    || responseCode == 307 || responseCode == 308) {
                String location = conn.getHeaderField("Location");
                if (location == null || location.trim().length() == 0) {
                    throw new HttpStatusError(describeHttpError(responseCode), responseCode);
                }

                String next = new URL(url, location.trim()).toString();
                return httpGetOnce(next, hop + 1);
            }
            if (responseCode != 200) {
                String detail = readErrorBody(conn);
                throw new HttpStatusError(describeHttpError(responseCode)
                        + (detail.length() > 0 ? "（" + detail + "）" : ""), responseCode);
            }

            reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            String response = sb.toString().trim();

            if (response.length() > 0 && response.charAt(0) == '\uFEFF') {
                response = response.substring(1).trim();
            }
            return response;
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Throwable ignored) { }
            }
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readErrorBody(HttpURLConnection conn) {
        java.io.InputStream es = null;
        try {
            es = conn.getErrorStream();
            if (es == null) return "";
            BufferedReader r = new BufferedReader(new InputStreamReader(es, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null && sb.length() < 400) {
                sb.append(line);
            }
            try { r.close(); } catch (Throwable ignored) { }
            String body = sb.toString().trim();

            int idx = body.indexOf("\"error\"");
            if (idx >= 0) {
                int colon = body.indexOf(':', idx);
                int q1 = colon >= 0 ? body.indexOf('"', colon + 1) : -1;
                int q2 = q1 >= 0 ? body.indexOf('"', q1 + 1) : -1;
                if (q1 > 0 && q2 > q1) {
                    String msg = body.substring(q1 + 1, q2).trim();
                    if (msg.length() > 0) body = msg;
                }
            }
            if (body.length() > 120) body = body.substring(0, 120) + "…";
            return body;
        } catch (Throwable t) {
            return "";
        } finally {
            if (es != null) {
                try { es.close(); } catch (Throwable ignored) { }
            }
        }
    }

    private static SearchResult parseSearchResponse(String json) throws Exception {
        SearchResult result = new SearchResult();
        if (json == null || json.trim().length() == 0) {
            return result;
        }
        JSONObject root = new JSONObject(json);

        if (root.has("items")) {
            JSONArray items = root.getJSONArray("items");
            ArrayList<Song> songs = new ArrayList<Song>();
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                Song song = new Song();
                song.setId(item.optLong("id", 0));
                song.setName(item.optString("name", ""));
                song.setOwnerName(item.optString("owner_name", ""));
                song.setCoverUrl(forceHttps(item.optString("cover_url", "")));
                song.setMediaUrl(forceHttps(item.optString("media_url", "")));
                song.setSongUrl(applyPlayQuality(forceHttps(item.optString("song_url", ""))));
                song.setDuration(item.optString("duration", ""));
                song.setLyricsUrl(forceHttps(item.optString("lyrics_url", "")));
                song.setLikes(item.optInt("likes", 0));
                song.setComments(item.optInt("comments", 0));
                songs.add(song);
            }
            result.setItems(songs);
        }

        result.setTotal(root.optInt("total", 0));
        result.setHasMore(root.optBoolean("has_more", false));

        if (root.has("next_offset") && !root.isNull("next_offset")) {
            result.setNextOffset(root.optInt("next_offset", -1));
        } else {
            result.setNextOffset(-1);
        }

        return result;
    }
}
