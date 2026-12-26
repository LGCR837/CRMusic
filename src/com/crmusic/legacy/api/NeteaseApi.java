package com.crmusic.legacy.api;

import android.util.Log;

import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.Sdk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class NeteaseApi {

    private static final String TAG = "CRMusic-Netease";

    private static final String HOST = "music.163.com";

    private static final String API_HOST = "interface.music.163.com";
    private static final String IV = "0102030405060708";
    private static final String NONCE = "0CoJUm6Qyw8W8jud";
    private static final String SKEY = "B3v3kH4vRPWRJFfH";
    private static final String ENC_SEC_KEY =
            "85302b818aea19b68db899c25dac229412d9bba9b3fcfe4f714dc016bc1686fc446a08844b1f8327fd9cb623cc189be00c"
            + "5a365ac835e93d4858ee66f43fdc59e32aaed3ef24f0675d70172ef688d376a4807228c55583fe5bac647d10ecef1522"
            + "0feef61477c28cae8406f6f9896ed329d6db9f88757e31848a6c2ce2f94308";

    private static final String UA =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 15_0 like Mac OS X) AppleWebKit/605.1.15 "
            + "(KHTML, like Gecko) Mobile/15E148 CloudMusic/0.1.1 NeteaseMusic/8.2.30";
    private static final String COOKIE =
            "appver=8.2.30; os=iPhone OS; osver=15.0; EVNSM=1.0.0; buildver=2206; "
            + "channel=distribution; machineid=iPhone13.3";

    private static final int TIMEOUT = 12000;

    public static final long HOT_PLAYLIST_ID = 3778678L;

    private NeteaseApi() {
    }

    private static final int FAIL_LIMIT = 3;
    private static final long COOL_DOWN_MS = 5 * 60 * 1000L;

    private static int sFailCount = 0;
    private static long sBlockedUntil = 0L;

    public static boolean isBlocked() {
        return System.currentTimeMillis() < sBlockedUntil;
    }

    public static void markFailed() {
        onFail();
    }

    private static void onFail() {
        synchronized (NeteaseApi.class) {
            sFailCount++;
            if (sFailCount >= FAIL_LIMIT) {
                sBlockedUntil = System.currentTimeMillis() + COOL_DOWN_MS;
                sFailCount = 0;
                Log.w(TAG, "直连失败次数过多, 冷却 5 分钟只走服务器");
            }
        }
    }

    private static void onSuccess() {
        synchronized (NeteaseApi.class) {
            sFailCount = 0;
            sBlockedUntil = 0L;
        }
    }

    private static byte[] aes(byte[] data, String key) throws Exception {
        SecretKeySpec ks = new SecretKeySpec(key.getBytes("UTF-8"), "AES");
        IvParameterSpec iv = new IvParameterSpec(IV.getBytes("UTF-8"));
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.ENCRYPT_MODE, ks, iv);
        return c.doFinal(data);
    }

    private static String weapiParams(String json) throws Exception {
        byte[] once = aes(json.getBytes("UTF-8"), NONCE);
        String b64 = base64Encode(once);
        byte[] twice = aes(b64.getBytes("UTF-8"), SKEY);
        return base64Encode(twice);
    }

    private static final char[] B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    private static String base64Encode(byte[] in) {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder((in.length + 2) / 3 * 4);
        int i = 0;
        while (i + 2 < in.length) {
            int n = ((in[i] & 0xFF) << 16) | ((in[i + 1] & 0xFF) << 8) | (in[i + 2] & 0xFF);
            sb.append(B64[(n >> 18) & 63]).append(B64[(n >> 12) & 63])
                    .append(B64[(n >> 6) & 63]).append(B64[n & 63]);
            i += 3;
        }
        int left = in.length - i;
        if (left == 1) {
            int n = (in[i] & 0xFF) << 16;
            sb.append(B64[(n >> 18) & 63]).append(B64[(n >> 12) & 63]).append("==");
        } else if (left == 2) {
            int n = ((in[i] & 0xFF) << 16) | ((in[i + 1] & 0xFF) << 8);
            sb.append(B64[(n >> 18) & 63]).append(B64[(n >> 12) & 63])
                    .append(B64[(n >> 6) & 63]).append('=');
        }
        return sb.toString();
    }

    private static String post(String path, String jsonBody) {

        boolean httpFirst = Sdk.VER < 21;
        String resp = postOnce(httpFirst ? "http" : "https", path, jsonBody);
        if (resp == null) {
            resp = postOnce(httpFirst ? "https" : "http", path, jsonBody);
        }
        if (resp == null) {
            onFail();
        } else {
            onSuccess();
        }
        return resp;
    }

    private static String postOnce(String scheme, String path, String jsonBody) {
        if (isBlocked()) return null;
        HttpURLConnection conn = null;

        boolean reusable = false;
        try {
            String params = weapiParams(jsonBody);
            String form = "params=" + URLEncoder.encode(params, "UTF-8")
                    + "&encSecKey=" + URLEncoder.encode(ENC_SEC_KEY, "UTF-8");
            byte[] data = form.getBytes("UTF-8");

            URL url = new URL(scheme + "://" + HOST + path);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(TIMEOUT);
            conn.setReadTimeout(TIMEOUT);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            conn.setRequestProperty("Content-Length", String.valueOf(data.length));
            conn.setRequestProperty("Referer", "https://music.163.com/");
            conn.setRequestProperty("Cookie", COOKIE);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept", "*/*");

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

            int code = conn.getResponseCode();
            if (code != 200) {
                Log.w(TAG, scheme + " http " + code + " on " + path);
                ApiClient.noteHttpStatus(code, path);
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

                Log.w(TAG, "非 JSON 响应 " + scheme + " " + path + ": "
                        + text.substring(0, Math.min(200, text.length())));
                return null;
            }
            reusable = true;
            return text;
        } catch (Throwable t) {
            Log.w(TAG, "post " + scheme + " " + path + " failed: " + t);
            ApiClient.setLastNetError(ApiClient.describeNetException(t));
            return null;
        } finally {
            if (conn != null && !reusable) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String encodeKey(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Throwable t) {
            return s;
        }
    }

    private static String apiPost(String path, String form) {

        boolean httpFirst = Sdk.VER < 21;
        String resp = apiPostOnce(httpFirst ? "http" : "https", path, form);
        if (resp == null) {
            resp = apiPostOnce(httpFirst ? "https" : "http", path, form);
        }
        if (resp == null) {
            onFail();
        } else {
            onSuccess();
        }
        return resp;
    }

    private static String apiPostOnce(String scheme, String path, String form) {
        if (isBlocked()) return null;
        HttpURLConnection conn = null;
        boolean reusable = false;
        try {
            byte[] data = (form == null ? "" : form).getBytes("UTF-8");
            URL url = new URL(scheme + "://" + API_HOST + path);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(TIMEOUT);
            conn.setReadTimeout(TIMEOUT);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            conn.setRequestProperty("Content-Length", String.valueOf(data.length));
            conn.setRequestProperty("Referer", "https://music.163.com/");
            conn.setRequestProperty("Cookie", COOKIE);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept", "*/*");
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

            int code = conn.getResponseCode();
            if (code != 200) {
                Log.w(TAG, scheme + " api " + code + " on " + path);
                ApiClient.noteHttpStatus(code, path);
                return null;
            }
            String body = readJsonBody(conn, scheme, path);
            if (body != null) reusable = true;
            return body;
        } catch (Throwable t) {
            Log.w(TAG, "apiPost " + scheme + " " + path + " failed: " + t);
            ApiClient.setLastNetError(ApiClient.describeNetException(t));
            return null;
        } finally {
            if (conn != null && !reusable) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String readJsonBody(HttpURLConnection conn, String scheme, String path)
            throws Exception {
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
            Log.w(TAG, "非 JSON 响应 " + scheme + " " + path + ": "
                    + text.substring(0, Math.min(200, text.length())));
            return null;
        }
        return text;
    }

    public static ArrayList<Song> search(String keyword, int limit, int offset) {
        if (keyword == null || keyword.length() == 0) return null;
        try {
            JSONObject body = new JSONObject();
            body.put("s", keyword);
            body.put("type", 1);
            body.put("limit", limit);
            body.put("total", "true");
            body.put("offset", offset);

            String resp = post("/weapi/cloudsearch/pc", body.toString());
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            JSONObject result = json.optJSONObject("result");
            if (result == null) return null;
            JSONArray songs = result.optJSONArray("songs");
            ArrayList<Song> out = new ArrayList<Song>();
            if (songs != null) {
                for (int i = 0; i < songs.length(); i++) {
                    Song s = fromJson(songs.optJSONObject(i));
                    if (s != null) out.add(s);
                }
            }
            return out;
        } catch (Throwable t) {
            onFail();
            return null;
        }
    }

    public static ArrayList<ApiClient.PlaylistItem> searchPlaylists(String keyword, int limit, int offset) {
        if (keyword == null || keyword.length() == 0) return null;
        try {
            JSONObject body = new JSONObject();
            body.put("s", keyword);
            body.put("type", 1000);
            body.put("limit", limit);
            body.put("total", "true");
            body.put("offset", offset);
            String resp = post("/weapi/cloudsearch/pc", body.toString());
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            JSONObject result = json.optJSONObject("result");
            if (result == null) return null;
            JSONArray pls = result.optJSONArray("playlists");
            ArrayList<ApiClient.PlaylistItem> out = new ArrayList<ApiClient.PlaylistItem>();
            if (pls != null) {
                for (int i = 0; i < pls.length(); i++) {
                    JSONObject o = pls.optJSONObject(i);
                    if (o == null) continue;
                    ApiClient.PlaylistItem p = new ApiClient.PlaylistItem();
                    p.id = o.optString("id", "");
                    p.name = o.optString("name", "");
                    JSONObject creator = o.optJSONObject("creator");
                    p.creator = creator != null ? creator.optString("nickname", "") : "";
                    p.trackCount = o.optInt("trackCount", 0);
                    p.playCount = o.optLong("playCount", 0);
                    p.coverUrl = ApiClient.netSafeUrl(o.optString("coverImgUrl", ""));
                    out.add(p);
                }
            }
            return out;
        } catch (Throwable t) {
            onFail();
            return null;
        }
    }

    public static ArrayList<ApiClient.PlaylistItem> searchAlbums(String keyword, int limit, int offset) {
        if (keyword == null || keyword.length() == 0) return null;
        try {
            JSONObject result = cloudSearch(keyword, 10, limit, offset);
            if (result == null) return null;
            JSONArray arr = result.optJSONArray("albums");
            ArrayList<ApiClient.PlaylistItem> out = new ArrayList<ApiClient.PlaylistItem>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    ApiClient.PlaylistItem p = new ApiClient.PlaylistItem();
                    p.id = o.optString("id", "");
                    p.name = o.optString("name", "");
                    JSONObject artist = o.optJSONObject("artist");
                    p.creator = artist != null ? artist.optString("name", "") : "";
                    p.trackCount = o.optInt("size", 0);
                    p.coverUrl = ApiClient.netSafeUrl(o.optString("picUrl", ""));
                    out.add(p);
                }
            }
            return out;
        } catch (Throwable t) {
            onFail();
            return null;
        }
    }

    public static ArrayList<ApiClient.ArtistItem> searchArtists(String keyword, int limit, int offset) {
        if (keyword == null || keyword.length() == 0) return null;
        try {
            JSONObject result = cloudSearch(keyword, 100, limit, offset);
            if (result == null) return null;
            JSONArray arr = result.optJSONArray("artists");
            ArrayList<ApiClient.ArtistItem> out = new ArrayList<ApiClient.ArtistItem>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    ApiClient.ArtistItem a = new ApiClient.ArtistItem();
                    a.id = o.optLong("id", 0);
                    a.name = o.optString("name", "");
                    a.alias = joinAlias(o.optJSONArray("alias"));
                    a.coverUrl = ApiClient.netSafeUrl(o.optString("picUrl", ""));
                    a.albumSize = o.optInt("albumSize", 0);
                    a.musicSize = o.optInt("musicSize", 0);
                    out.add(a);
                }
            }
            return out;
        } catch (Throwable t) {
            onFail();
            return null;
        }
    }

    private static JSONObject cloudSearch(String keyword, int type, int limit, int offset) throws Exception {
        JSONObject body = new JSONObject();
        body.put("s", keyword);
        body.put("type", type);
        body.put("limit", limit);
        body.put("total", "true");
        body.put("offset", offset);
        String resp = post("/weapi/cloudsearch/pc", body.toString());
        if (resp == null) return null;
        JSONObject json = new JSONObject(resp);
        return json.optJSONObject("result");
    }

    private static final long DETAIL_TTL = 10 * 60 * 1000L;
    private static final java.util.HashMap<Long, Object[]> sDetailCache = new java.util.HashMap<Long, Object[]>();

    public static String[] songDetail(long id) {
        synchronized (sDetailCache) {
            Object[] hit = sDetailCache.get(Long.valueOf(id));
            if (hit != null && System.currentTimeMillis() - ((Long) hit[1]).longValue() < DETAIL_TTL) {
                return (String[]) hit[0];
            }
        }
        try {
            JSONObject body = new JSONObject();
            JSONArray c = new JSONArray();
            JSONObject one = new JSONObject();
            one.put("id", id);
            c.put(one);
            body.put("c", c.toString());
            body.put("ids", c);

            String resp = post("/weapi/v3/song/detail", body.toString());
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            JSONArray songs = json.optJSONArray("songs");
            if (songs == null || songs.length() == 0) return null;
            JSONObject o = songs.optJSONObject(0);
            if (o == null) return null;
            Song s = fromJson(o);
            if (s == null || s.getName() == null || s.getName().length() == 0) return null;
            String[] out = new String[]{
                    s.getName(),
                    s.getOwnerName() == null ? "" : s.getOwnerName(),
                    s.getCoverUrl() == null ? "" : s.getCoverUrl()
            };
            synchronized (sDetailCache) {
                if (sDetailCache.size() > 60) sDetailCache.clear();
                sDetailCache.put(Long.valueOf(id), new Object[]{out, Long.valueOf(System.currentTimeMillis())});
            }
            return out;
        } catch (Throwable t) {
            onFail();
            return null;
        }
    }

    public static String[] songUrl(long id, int brKbps) {
        try {
            JSONObject body = new JSONObject();
            JSONArray ids = new JSONArray();
            ids.put(id);
            body.put("ids", ids);
            body.put("br", brKbps * 1000);

            String resp = post("/weapi/song/enhance/player/url", body.toString());
            String[] out = parseSongUrl(resp);
            if (out != null) return out;

            return songUrlEapi(id, brKbps);
        } catch (Throwable t) {
            onFail();
            return null;
        }
    }

    public static String[] songUrlEapi(long id, int brKbps) {
        try {
            String json = "{\"ids\":\"[" + id + "]\",\"level\":\"exhigh\","
                    + "\"encodeType\":\"mp3\",\"br\":" + (brKbps * 1000L) + "}";
            String enc = Eapi.params("/api/song/enhance/player/url/v1", json);
            if (enc == null || enc.length() == 0) return null;
            String resp = apiPost("/eapi/api/song/enhance/player/url/v1", "params=" + enc);
            return parseSongUrl(resp);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String[] parseSongUrl(String resp) {
        if (resp == null) return null;
        try {
            JSONObject json = new JSONObject(resp);
            JSONArray data = json.optJSONArray("data");
            if (data == null || data.length() == 0) return null;
            return parseEntry(data.optJSONObject(0));
        } catch (Throwable t) {
            return null;
        }
    }

    private static String[] parseEntry(JSONObject first) {
        if (first == null) return null;
        String url = first.optString("url", "");
        if (url.length() == 0) return null;
        int fee = first.optInt("fee", 0);
        int payed = first.optInt("payed", 0);

        JSONObject trialInfo = first.optJSONObject("freeTrialInfo");
        boolean trial = trialInfo != null && trialInfo.optInt("end", 0) > 0;
        boolean vip = (fee == 1 && payed == 0) || trial;

        return new String[]{ApiClient.netSafeUrl(url), vip ? "1" : "0"};
    }

    public static java.util.HashMap<Long, String[]> songUrlBatch(long[] ids, int brKbps) {
        java.util.HashMap<Long, String[]> out = new java.util.HashMap<Long, String[]>();
        if (ids == null || ids.length == 0) return out;
        try {
            StringBuilder idList = new StringBuilder("[");
            JSONArray arr = new JSONArray();
            for (int i = 0; i < ids.length; i++) {
                if (i > 0) idList.append(',');
                idList.append(ids[i]);
                arr.put(ids[i]);
            }
            idList.append(']');

            JSONObject body = new JSONObject();
            body.put("ids", arr);
            body.put("br", brKbps * 1000);
            String resp = post("/weapi/song/enhance/player/url", body.toString());
            if (resp == null) {
                String json = "{\"ids\":" + idList + ",\"level\":\"exhigh\","
                        + "\"encodeType\":\"mp3\",\"br\":" + (brKbps * 1000L) + "}";
                String enc = Eapi.params("/api/song/enhance/player/url/v1", json);
                if (enc != null && enc.length() > 0) {
                    resp = apiPost("/eapi/api/song/enhance/player/url/v1", "params=" + enc);
                }
            }
            if (resp == null) return out;

            JSONObject json = new JSONObject(resp);
            JSONArray data = json.optJSONArray("data");
            if (data == null) return out;
            for (int i = 0; i < data.length(); i++) {
                JSONObject o = data.optJSONObject(i);
                if (o == null) continue;
                long id = o.optLong("id", 0);
                String[] entry = parseEntry(o);
                if (id > 0 && entry != null) out.put(Long.valueOf(id), entry);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static String[] lyricRaw(long id) {
        try {
            JSONObject body = new JSONObject();
            body.put("id", id);
            body.put("os", "linux");
            body.put("lv", -1);
            body.put("kv", -1);
            body.put("tv", -1);
            String resp = post("/weapi/song/lyric", body.toString());
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            String lrc = "";
            JSONObject l = json.optJSONObject("lrc");
            if (l != null) lrc = l.optString("lyric", "");
            String tlrc = "";
            JSONObject t = json.optJSONObject("tlyric");
            if (t != null) tlrc = t.optString("lyric", "");
            if (lrc.length() == 0) return null;
            return new String[]{lrc, tlrc};
        } catch (Throwable t) {
            onFail();
            return null;
        }
    }

    public static String lyric(long id) {
        try {
            JSONObject body = new JSONObject();
            body.put("id", id);
            body.put("os", "linux");
            body.put("lv", -1);
            body.put("kv", -1);
            body.put("tv", -1);
            String resp = post("/weapi/song/lyric", body.toString());
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            String lrc = "";
            JSONObject l = json.optJSONObject("lrc");
            if (l != null) lrc = l.optString("lyric", "");

            String tlrc = "";
            JSONObject t = json.optJSONObject("tlyric");
            if (t != null) tlrc = t.optString("lyric", "");
            if (lrc.length() == 0) return null;
            if (tlrc.length() == 0) return lrc;
            return mergeTranslation(lrc, tlrc);
        } catch (Throwable t) {
            onFail();
            return null;
        }
    }

    public static class PlaylistResult {
        public ArrayList<Song> tracks = new ArrayList<Song>();
        public String name = "";
        public String creator = "";
        public String cover = "";
        public int trackCount;
    }

    public static ArrayList<Song> playlistTracks(long playlistId) {
        PlaylistResult r = playlistDetail(playlistId);
        return r == null ? null : r.tracks;
    }

    public static PlaylistResult playlistDetail(long playlistId) {
        try {
            JSONObject body = new JSONObject();
            body.put("s", "0");
            body.put("id", playlistId);
            body.put("n", "1000");
            body.put("t", "0");
            String resp = post("/weapi/v6/playlist/detail", body.toString());
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            JSONObject pl = json.optJSONObject("playlist");
            if (pl == null) return null;

            PlaylistResult out = new PlaylistResult();
            out.name = pl.optString("name", "");
            out.cover = ApiClient.netSafeUrl(pl.optString("coverImgUrl", ""));
            out.trackCount = pl.optInt("trackCount", 0);
            JSONObject creator = pl.optJSONObject("creator");
            out.creator = creator != null ? creator.optString("nickname", "") : "";

            JSONArray tracks = pl.optJSONArray("tracks");
            if (tracks != null) {
                for (int i = 0; i < tracks.length(); i++) {
                    Song s = fromJson(tracks.optJSONObject(i));
                    if (s != null) out.tracks.add(s);
                }
            }
            return out;
        } catch (Throwable t) {
            onFail();
            return null;
        }
    }

    public static ArrayList<Song> hotSongs() {
        return playlistTracks(HOT_PLAYLIST_ID);
    }

    public static class AlbumResult {
        public long id;
        public String name;
        public String artist;
        public long artistId;
        public String cover;
        public long publishTime;
        public String company;
        public String description;
        public int trackCount;
        public ArrayList<Song> tracks = new ArrayList<Song>();
    }

    public static class ArtistResult {
        public long id;
        public String name;
        public String alias;
        public String briefDesc;
        public String cover;
        public int albumSize;
        public int musicSize;
        public boolean albumMore;
        public ArrayList<Song> topSongs = new ArrayList<Song>();
        public ArrayList<ApiClient.PlaylistItem> albums = new ArrayList<ApiClient.PlaylistItem>();
    }

    public static AlbumResult albumDetail(long albumId) {
        if (albumId <= 0) return null;
        try {
            String resp = apiPost("/api/v1/album/" + albumId, "");
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            if (json.optInt("code", 200) != 200) return null;
            AlbumResult out = new AlbumResult();
            out.id = albumId;
            JSONObject al = json.optJSONObject("album");
            if (al != null) {
                out.name = al.optString("name", "");
                out.cover = ApiClient.netSafeUrl(al.optString("picUrl", ""));
                out.publishTime = al.optLong("publishTime", 0);
                out.company = al.optString("company", "");
                out.description = al.optString("description", "");
                out.trackCount = al.optInt("size", 0);
                JSONObject ar = al.optJSONObject("artist");
                if (ar != null) {
                    out.artist = ar.optString("name", "");
                    out.artistId = ar.optLong("id", 0);
                    if (out.cover.length() == 0) {
                        out.cover = ApiClient.netSafeUrl(ar.optString("picUrl", ""));
                    }
                }
            }
            JSONArray songs = json.optJSONArray("songs");
            if (songs != null) {
                for (int i = 0; i < songs.length(); i++) {
                    Song s = fromJson(songs.optJSONObject(i));
                    if (s != null) out.tracks.add(s);
                }
            }
            if (out.trackCount <= 0) out.trackCount = out.tracks.size();
            return out;
        } catch (Throwable t) {
            onFail();
            return null;
        }
    }

    public static ArtistResult artistDetail(long artistId, int albumLimit) {
        if (artistId <= 0) return null;
        ArtistResult out = new ArtistResult();
        out.id = artistId;
        boolean any = false;

        try {
            String resp = apiPost("/api/artist/albums/" + artistId,
                    "limit=" + albumLimit + "&offset=0");
            if (resp != null) {
                JSONObject json = new JSONObject(resp);
                if (json.optInt("code", 200) == 200) {
                    any = true;
                    JSONObject ar = json.optJSONObject("artist");
                    if (ar != null) {
                        out.name = ar.optString("name", "");
                        out.cover = ApiClient.netSafeUrl(ar.optString("picUrl", ""));
                        out.briefDesc = ar.optString("briefDesc", "");
                        out.albumSize = ar.optInt("albumSize", 0);
                        out.musicSize = ar.optInt("musicSize", 0);
                        out.alias = joinAlias(ar.optJSONArray("alias"));
                        if (out.cover.length() == 0) {
                            out.cover = ApiClient.netSafeUrl(ar.optString("img1v1Url", ""));
                        }
                    }
                    JSONArray albums = json.optJSONArray("hotAlbums");
                    if (albums != null) {
                        for (int i = 0; i < albums.length(); i++) {
                            JSONObject o = albums.optJSONObject(i);
                            if (o == null) continue;
                            ApiClient.PlaylistItem p = new ApiClient.PlaylistItem();
                            p.id = o.optString("id", "");
                            p.name = o.optString("name", "");
                            p.trackCount = o.optInt("size", 0);
                            p.coverUrl = ApiClient.netSafeUrl(o.optString("picUrl", ""));

                            p.creator = String.valueOf(o.optLong("publishTime", 0));
                            out.albums.add(p);
                        }
                    }
                    out.albumMore = json.optBoolean("more", false);
                }
            }
        } catch (Throwable t) {
            onFail();
        }

        try {
            String resp = apiPost("/api/artist/top/song", "id=" + artistId);
            if (resp != null) {
                JSONObject json = new JSONObject(resp);
                if (json.optInt("code", 200) == 200) {
                    any = true;
                    ArrayList<Song> songs = parseSongArray(json.optJSONArray("songs"));
                    if (songs != null) out.topSongs.addAll(songs);
                }
            }
        } catch (Throwable t) {
            onFail();
        }

        if (!any) return null;
        if (out.albumSize <= 0) out.albumSize = out.albums.size();
        return out;
    }

    public static class ArtistRef {
        public long id;
        public String name;
    }

    public static ArrayList<ArtistRef> songArtists(long songId) {
        if (songId <= 0) return null;
        try {
            String resp = apiPost("/api/song/detail", "ids=[" + songId + "]");
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            if (json.optInt("code", 200) != 200) return null;
            JSONArray songs = json.optJSONArray("songs");
            if (songs == null || songs.length() == 0) return null;
            JSONObject s = songs.optJSONObject(0);
            if (s == null) return null;
            JSONArray ar = s.optJSONArray("ar");
            if (ar == null) ar = s.optJSONArray("artists");
            if (ar == null) return null;
            ArrayList<ArtistRef> out = new ArrayList<ArtistRef>();
            for (int i = 0; i < ar.length(); i++) {
                JSONObject a = ar.optJSONObject(i);
                if (a == null) continue;
                long id = a.optLong("id", 0);
                String nm = a.optString("name", "");
                if (id <= 0 || nm.length() == 0) continue;
                ArtistRef r = new ArtistRef();
                r.id = id;
                r.name = nm;
                out.add(r);
            }
            return out.size() > 0 ? out : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public static class SongAnchorMeta {
        public long albumId;
        public String albumName = "";
        public ArrayList<ArtistRef> artists = new ArrayList<ArtistRef>();
    }

    public static SongAnchorMeta songAnchorMeta(long songId) {
        if (songId <= 0) return null;
        try {
            String resp = apiPost("/api/song/detail", "ids=[" + songId + "]");
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            if (json.optInt("code", 200) != 200) return null;
            JSONArray songs = json.optJSONArray("songs");
            if (songs == null || songs.length() == 0) return null;
            JSONObject s = songs.optJSONObject(0);
            if (s == null) return null;
            SongAnchorMeta out = new SongAnchorMeta();
            JSONObject al = s.optJSONObject("al");
            if (al == null) al = s.optJSONObject("album");
            if (al != null) {
                out.albumId = al.optLong("id", 0);
                out.albumName = al.optString("name", "");
            }
            JSONArray ar = s.optJSONArray("ar");
            if (ar == null) ar = s.optJSONArray("artists");
            if (ar != null) {
                for (int i = 0; i < ar.length(); i++) {
                    JSONObject a = ar.optJSONObject(i);
                    if (a == null) continue;
                    long id = a.optLong("id", 0);
                    String nm = a.optString("name", "");
                    if (id <= 0 || nm.length() == 0) continue;
                    ArtistRef r = new ArtistRef();
                    r.id = id;
                    r.name = nm;
                    out.artists.add(r);
                }
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    public static ArrayList<Song> artistTopSongs(long artistId) {
        if (artistId <= 0) return null;
        try {
            String resp = apiPost("/api/artist/top/song", "id=" + artistId);
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            if (json.optInt("code", 200) != 200) return null;
            ArrayList<Song> songs = parseSongArray(json.optJSONArray("songs"));
            return songs != null ? songs : new ArrayList<Song>();
        } catch (Throwable t) {
            return null;
        }
    }

    public static ArrayList<ApiClient.PlaylistItem> artistAlbums(long artistId, int limit, int offset,
                                                                boolean[] moreOut) {
        if (artistId <= 0 || limit <= 0) return null;
        try {
            String resp = apiPost("/api/artist/albums/" + artistId,
                    "limit=" + limit + "&offset=" + Math.max(0, offset));
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            if (json.optInt("code", 200) != 200) return null;
            if (moreOut != null && moreOut.length > 0) moreOut[0] = json.optBoolean("more", false);
            ArrayList<ApiClient.PlaylistItem> out = new ArrayList<ApiClient.PlaylistItem>();
            JSONArray albums = json.optJSONArray("hotAlbums");
            if (albums != null) {
                for (int i = 0; i < albums.length(); i++) {
                    JSONObject o = albums.optJSONObject(i);
                    if (o == null) continue;
                    ApiClient.PlaylistItem p = new ApiClient.PlaylistItem();
                    p.id = o.optString("id", "");
                    p.name = o.optString("name", "");
                    p.trackCount = o.optInt("size", 0);
                    p.coverUrl = ApiClient.netSafeUrl(o.optString("picUrl", ""));
                    p.creator = String.valueOf(o.optLong("publishTime", 0));
                    out.add(p);
                }
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String joinAlias(JSONArray alias) {
        if (alias == null || alias.length() == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < alias.length(); k++) {
            String s = alias.optString(k, "");
            if (s == null || s.length() == 0) continue;
            if (sb.length() > 0) sb.append(" / ");
            sb.append(s);
        }
        return sb.toString();
    }

    public static ArrayList<Song> simiSong(long songId) {
        if (songId <= 0) return null;
        try {
            String resp = apiPost("/api/v1/discovery/simiSong",
                    "songid=" + songId + "&limit=5");
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            if (json.optInt("code", 200) != 200) return null;
            return parseSongArray(json.optJSONArray("songs"));
        } catch (Throwable t) {
            return null;
        }
    }

    public static Song radioGet() {
        try {
            String resp = apiPost("/api/v1/radio/get", "");
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            if (json.optInt("code", 200) != 200) return null;
            JSONArray arr = json.optJSONArray("data");
            if (arr == null || arr.length() == 0) return null;
            return fromJson(arr.optJSONObject(0));
        } catch (Throwable t) {
            return null;
        }
    }

    public static ArrayList<Song> recommendSongs() {
        try {
            String resp = apiPost("/api/v3/discovery/recommend/songs", "limit=30");
            if (resp == null) return null;
            JSONObject json = new JSONObject(resp);
            if (json.optInt("code", 200) != 200) return null;
            JSONObject data = json.optJSONObject("data");
            if (data == null) return null;
            return parseSongArray(data.optJSONArray("dailySongs"));
        } catch (Throwable t) {
            return null;
        }
    }

    private static ArrayList<Song> parseSongArray(JSONArray arr) {
        if (arr == null) return null;
        ArrayList<Song> out = new ArrayList<Song>();
        for (int i = 0; i < arr.length(); i++) {
            Song s = fromJson(arr.optJSONObject(i));
            if (s != null) out.add(s);
        }
        return out;
    }

    private static Song fromJson(JSONObject o) {
        if (o == null) return null;
        long id = o.optLong("id", 0);
        if (id <= 0) return null;
        Song s = new Song();
        s.setId(id);
        s.setName(o.optString("name", ""));

        StringBuilder artist = new StringBuilder();
        JSONArray ar = o.optJSONArray("ar");
        if (ar == null) ar = o.optJSONArray("artists");
        if (ar != null) {
            for (int i = 0; i < ar.length(); i++) {
                JSONObject a = ar.optJSONObject(i);
                if (a == null) continue;
                String nm = a.optString("name", "");
                if (nm.length() == 0) continue;
                if (artist.length() > 0) artist.append("/");
                artist.append(nm);
            }
        }
        s.setOwnerName(artist.toString());

        JSONObject al = o.optJSONObject("al");
        if (al == null) al = o.optJSONObject("album");
        if (al != null) s.setCoverUrl(ApiClient.netSafeUrl(al.optString("picUrl", "")));

        long dt = o.optLong("dt", 0);
        if (dt <= 0) dt = o.optLong("duration", 0);
        s.setDuration(dt > 0 ? String.valueOf(dt) : "");
        return s;
    }

    private static String mergeTranslation(String lrc, String tlrc) {
        try {
            String[] tr = tlrc.split("\n");
            java.util.HashMap<String, String> map = new java.util.HashMap<String, String>();
            for (int i = 0; i < tr.length; i++) {
                String line = tr[i].trim();
                int close = line.indexOf(']');
                if (close <= 0 || close + 1 >= line.length()) continue;
                map.put(line.substring(0, close + 1), line.substring(close + 1).trim());
            }
            String[] ori = lrc.split("\n");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ori.length; i++) {
                String line = ori[i];
                if (i > 0) sb.append("\n");
                sb.append(line);
                int close = line.indexOf(']');
                if (close <= 0) continue;
                String keyTag = line.substring(0, close + 1);
                String trans = map.get(keyTag);
                if (trans != null && trans.length() > 0) {
                    sb.append(" / ").append(trans);
                }
            }
            return sb.toString();
        } catch (Throwable t) {
            return lrc;
        }
    }
}
