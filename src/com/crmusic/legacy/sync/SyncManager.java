package com.crmusic.legacy.sync;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import com.crmusic.legacy.db.DatabaseHelper;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.PreferenceCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SyncManager {
    private static final String TAG = "CRMusic";
    private static final String PREFS = "crmusic_prefs";

    public static final String KEY_ENABLED = "cloud_sync";
    public static final String KEY_TOKEN = "sync_token";
    public static final String KEY_UID = "sync_uid";
    public static final String KEY_USERNAME = "sync_username";
    public static final String KEY_DEVICE_ID = "sync_device_id";
    public static final String KEY_SEQ = "sync_op_seq";
    public static final String KEY_PENDING = "sync_pending";
    public static final String KEY_CURSOR = "sync_cursor";
    public static final String KEY_LAST_OK = "sync_last_ok";
    public static final String KEY_FAIL_COUNT = "sync_fail_count";
    public static final String KEY_RETRY_AT = "sync_retry_at";
    public static final String KEY_SEEDED = "sync_seeded";

    private static final int PUSH_MAX = 200;
    private static final int PULL_LIMIT = 200;
    private static final int MAX_ROUNDS = 10;
    private static final long DEBOUNCE_MS = 8000L;
    private static final long SYNC_INTERVAL = 30 * 60 * 1000L;
    private static final long[] BACKOFF = {60L, 300L, 1800L, 7200L, 21600L};

    private static Context sApp;
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static volatile boolean sSyncing;

    public interface SyncCallback {
        void onSuccess(String message);

        void onFail(String message);
    }

    public static abstract class SimpleCallback implements SyncCallback {
        public abstract void onDone(boolean ok, String message);

        @Override
        public void onSuccess(final String message) {
            HANDLER.post(new Runnable() {
                @Override
                public void run() {
                    onDone(true, message);
                }
            });
        }

        @Override
        public void onFail(final String message) {
            HANDLER.post(new Runnable() {
                @Override
                public void run() {
                    onDone(false, message);
                }
            });
        }
    }

    public static void init(Context context) {
        sApp = context.getApplicationContext();

        if (isEnabled() && isLoggedIn()) {
            long now = System.currentTimeMillis();
            if (pendingCount() > 0 || now - prefs().getLong(KEY_LAST_OK, 0) > SYNC_INTERVAL
                    || now >= prefs().getLong(KEY_RETRY_AT, 0)) {
                syncNow(null, false);
            }
        }
    }

    public static boolean isEnabled() {
        return sApp != null && prefs().getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(boolean on) {
        prefs().edit().putBoolean(KEY_ENABLED, on).commit();
    }

    public static boolean isLoggedIn() {
        if (sApp == null) return false;
        String token = prefs().getString(KEY_TOKEN, "");
        return token != null && token.length() > 0;
    }

    public static String username() {
        if (sApp == null) return "";
        String u = prefs().getString(KEY_USERNAME, "");
        return u == null ? "" : u;
    }

    public static int pendingCount() {
        if (sApp == null) return 0;
        JSONArray arr = readPending();
        return arr == null ? 0 : arr.length();
    }

    public static long lastSyncTime() {
        if (sApp == null) return 0;
        return prefs().getLong(KEY_LAST_OK, 0);
    }

    public static String deviceName() {
        String name = "";
        try {
            name = android.os.Build.MODEL;
        } catch (Throwable ignored) {
        }
        return name;
    }

    private static synchronized void logoutIfCurrent(String token) {
        if (nonEmpty(token) && token.equals(prefs().getString(KEY_TOKEN, ""))) logoutLocal();
    }

    private static void logoutLocal() {

        prefs().edit().remove(KEY_TOKEN).remove(KEY_USERNAME).remove(KEY_UID)
                .putLong(KEY_CURSOR, 0).putBoolean(KEY_SEEDED, false).commit();
    }

    private static SharedPreferences prefs() {
        return sApp.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void register(String username, String password, final SyncCallback cb) {
        postAuth("/v1/sync/register/", "username=" + enc(username) + "&password=" + enc(password)
                + "&device=" + enc(deviceName()), new SyncCallback() {
            @Override
            public void onSuccess(String message) {
                onAuthed(message);
                if (cb != null) cb.onSuccess(message);
            }

            @Override
            public void onFail(String message) {
                if (cb != null) cb.onFail(message);
            }
        });
    }

    public static void login(String username, String password, final SyncCallback cb) {
        postAuth("/v1/sync/login/", "username=" + enc(username) + "&password=" + enc(password)
                + "&device=" + enc(deviceName()), new SyncCallback() {
            @Override
            public void onSuccess(String message) {
                onAuthed(message);
                if (cb != null) cb.onSuccess(message);
            }

            @Override
            public void onFail(String message) {
                if (cb != null) cb.onFail(message);
            }
        });
    }

    private static void onAuthed(String message) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                seedLocalData();
            }
        }).start();
    }

    public static synchronized void logout() {
        String token = prefs().getString(KEY_TOKEN, "");
        logoutLocal();

        if (nonEmpty(token)) post("/v1/sync/logout/", "", token, null);
    }

    public static void changePassword(String oldPw, String newPw, SyncCallback cb) {
        String token = prefs().getString(KEY_TOKEN, "");
        if (!nonEmpty(token)) {
            if (cb != null) cb.onFail("请先登录账户");
            return;
        }
        post("/v1/sync/password/", "old_password=" + enc(oldPw) + "&new_password=" + enc(newPw),
                token, cb);
    }

    private static boolean isNonPlatformId(long id) {
        return id <= 0 || id >= com.crmusic.legacy.util.CRDownloadManager.IMPORT_ID_FLOOR;
    }

    public static void onPlayed(Song song, long timestamp) {
        if (!canSync() || song == null) return;
        if (isNonPlatformId(song.getId())) return;
        enqueue(SyncOp.play(nextOpId(), song.getId(), timestamp,
                song.getName(), song.getOwnerName(), song.getCoverUrl()));
    }

    public static void onHistoryRemoved(long songId) {
        if (!canSync() || isNonPlatformId(songId)) return;
        SyncOp op = SyncOp.play(nextOpId(), songId, System.currentTimeMillis(), null, null, null);
        op.playDeleted = true;
        enqueue(op);
    }

    public static void onFavoriteChanged(long songId, boolean fav, long timestamp,
                                         String name, String artist, String cover) {
        if (!canSync() || isNonPlatformId(songId)) return;
        enqueue(SyncOp.fav(nextOpId(), songId, fav, timestamp, name, artist, cover));
    }

    public static void onPlaylistChanged(String playlistId, boolean fav, long timestamp,
                                         String name, String cover) {
        if (!canSync()) return;
        if (playlistId == null || playlistId.length() == 0 || !playlistId.matches("[0-9]{1,20}")
                || "0".equals(playlistId)) return;
        enqueue(SyncOp.pl(nextOpId(), playlistId, fav, timestamp, name, cover));
    }

    public static void onCollectionChanged(int type, String itemId, boolean fav, long timestamp,
                                           String name, String sub, String cover,
                                           int count, String extraId) {
        if (!canSync() || itemId == null || !itemId.matches("[0-9]{1,20}") || "0".equals(itemId)) return;
        String opType = type == com.crmusic.legacy.util.CollectionStore.ALBUM ? "al" : "ar";
        enqueue(SyncOp.collection(nextOpId(), opType, itemId, fav, timestamp,
                name, sub, cover, count, extraId));
    }

    public static void recordPlaylistChange(Context ctx, long playlistId, boolean deleted) {
        if (!canSync() || playlistId <= 0 || ctx == null) return;
        try {
            com.crmusic.legacy.util.PlaylistDb db = com.crmusic.legacy.util.PlaylistDb.get(ctx);
            com.crmusic.legacy.model.MusicPlaylist pl = deleted ? null : db.get(playlistId);
            String name = pl == null ? "" : pl.name;
            String cover = pl == null ? "" : pl.cover;
            String tr = pl == null ? "" : com.crmusic.legacy.util.PlaylistDb.toCsv(pl.tracks);
            enqueue(SyncOp.pls(nextOpId(), String.valueOf(playlistId), !deleted,
                    System.currentTimeMillis(), name, cover, tr));
        } catch (Throwable ignored) {
        }
    }

    private static boolean canSync() {
        return isEnabled() && isLoggedIn();
    }

    private static boolean isLocalSong(SyncOp op) {
        if (op == null) return true;
        String sid = op.songId;
        if (sid == null || sid.length() == 0) return true;

        if ("pl".equals(op.type) || "pls".equals(op.type)) return false;
        try {
            return isNonPlatformId(Long.parseLong(sid));
        } catch (Throwable t) {

            return false;
        }
    }

    private static void enqueue(SyncOp op) {
        if (isLocalSong(op)) return;
        synchronized (pendingLock) {            try {
                JSONArray arr = readPending();
                if (arr == null) arr = new JSONArray();
                arr.put(op.toJson());

                if (arr.length() > 2000) arr = trimArray(arr, 1000);
                prefs().edit().putString(KEY_PENDING, arr.toString()).commit();
            } catch (Throwable t) {
                Log.w(TAG, "enqueue failed: " + t.getMessage());
            }
        }
        scheduleSync();
    }

    private static void scheduleSync() {
        if (!canSync()) return;
        HANDLER.removeCallbacks(RUNNER);
        HANDLER.postDelayed(RUNNER, DEBOUNCE_MS);
    }

    private static final Runnable RUNNER = new Runnable() {
        @Override
        public void run() {
            syncNow(null, false);
        }
    };

    private static final Object pendingLock = new Object();

    private static String nextOpId() {
        synchronized (pendingLock) {
            SharedPreferences p = prefs();
            String dev = p.getString(KEY_DEVICE_ID, "");
            if (dev == null || dev.length() == 0) {
                dev = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
                p.edit().putString(KEY_DEVICE_ID, dev).commit();
            }
            int seq = p.getInt(KEY_SEQ, 0) + 1;
            p.edit().putInt(KEY_SEQ, seq).commit();
            return dev + "-" + seq;
        }
    }

    public static void syncNow(final SyncCallback cb, final boolean manual) {
        if (!canSync()) {
            if (manual && cb != null) {
                cb.onFail(!isEnabled() ? "请先开启数据云同步" : "请先登录账户");
            }
            return;
        }
        if (manual) {
            long wait = prefs().getLong(KEY_RETRY_AT, 0) - System.currentTimeMillis();
            if (wait > 0) {
                cb.onFail("上次失败，退避中，请稍后再试");
                return;
            }
        }
        if (sSyncing) {
            if (manual && cb != null) cb.onSuccess("正在同步中…");
            return;
        }
        sSyncing = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                String failMsg = null;
                int rounds = 0;
                try {
                    while (rounds++ < MAX_ROUNDS) {
                        JSONArray pending = readPending();
                        String body = "since=" + prefs().getLong(KEY_CURSOR, 0);
                        JSONArray sent = null;
                        if (pending != null && pending.length() > 0) {
                            JSONArray chunk = pending;
                            if (chunk.length() > PUSH_MAX) {
                                chunk = new JSONArray();
                                for (int i = 0; i < PUSH_MAX; i++) chunk.put(pending.get(i));
                            }
                            body += "&ops=" + enc(chunk.toString());
                            sent = chunk;
                        }

                        JSONObject resp = postBlocking("/v1/sync/sync/", body, prefs().getString(KEY_TOKEN, ""), null);
                        if (resp == null) {
                            failMsg = "网络失败，请稍后再试";
                            break;
                        }
                        if (!applyResponse(resp)) {
                            failMsg = lastError;
                            break;
                        }

                        if (sent != null) {
                            JSONArray ids = new JSONArray();
                            for (int i = 0; i < sent.length(); i++) {
                                JSONObject o = sent.optJSONObject(i);
                                if (o != null) ids.put(o.optString("i", ""));
                            }
                            removePending(ids);
                        }
                        if (!resp.optBoolean("has_more", false) && pendingCount() == 0) break;
                    }
                } catch (Throwable t) {
                    failMsg = "同步异常: " + t.getMessage();
                }

                if (failMsg == null) {
                    prefs().edit().putLong(KEY_LAST_OK, System.currentTimeMillis())
                            .putInt(KEY_FAIL_COUNT, 0).putLong(KEY_RETRY_AT, 0).commit();
                    if (cb != null) cb.onSuccess(pendingCount() > 0 ? "部分数据待下次同步" : "同步完成");
                } else {
                    int n = prefs().getInt(KEY_FAIL_COUNT, 0);
                    long delay = BACKOFF[Math.min(n, BACKOFF.length - 1)] * 1000L;
                    prefs().edit().putInt(KEY_FAIL_COUNT, n + 1)
                            .putLong(KEY_RETRY_AT, System.currentTimeMillis() + delay).commit();
                    if (cb != null) cb.onFail(failMsg);
                }
                sSyncing = false;
            }
        }).start();
    }

    private static volatile String lastError = "";
    private static volatile String lastFailMsg = "";

    private static void removePending(JSONArray ids) {
        if (ids == null || ids.length() == 0) return;
        Set<String> gone = new HashSet<String>();
        for (int i = 0; i < ids.length(); i++) {
            String s = ids.optString(i, "");
            if (s.length() > 0) gone.add(s);
        }
        if (gone.isEmpty()) return;

        synchronized (pendingLock) {
            JSONArray pending = readPending();
            if (pending == null) return;
            JSONArray left = new JSONArray();
            for (int i = 0; i < pending.length(); i++) {
                JSONObject o = pending.optJSONObject(i);
                if (o == null || !gone.contains(o.optString("i", ""))) left.put(o);
            }
            prefs().edit().putString(KEY_PENDING, left.toString()).commit();
        }
    }

    private static boolean applyResponse(JSONObject resp) {
        if (!isOk(resp)) {
            lastError = resp.optString("error", "同步失败");
            return false;
        }
        try {
            JSONArray echoed = resp.optJSONArray("ops");

            if (echoed != null && echoed.length() > 0) {
                Set<String> ack = new HashSet<String>();
                for (int i = 0; i < echoed.length(); i++) {
                    JSONObject o = echoed.optJSONObject(i);
                    if (o != null) ack.add(o.optString("i", ""));
                }
                JSONArray pending = readPending();
                if (pending != null) {
                    JSONArray left = new JSONArray();
                    for (int i = 0; i < pending.length(); i++) {
                        JSONObject o = pending.optJSONObject(i);
                        if (o == null || !ack.contains(o.optString("i", ""))) left.put(o);
                    }
                    prefs().edit().putString(KEY_PENDING, left.toString()).commit();
                }
            }

            if (resp.optBoolean("reset", false)) {
                applySnapshot(resp.optJSONObject("snapshot"));
            } else {
                applyOps(echoed);
            }
            prefs().edit().putLong(KEY_CURSOR, resp.optLong("seq", 0)).commit();
            return true;
        } catch (Throwable t) {
            lastError = "解析响应失败: " + t.getMessage();
            return false;
        }
    }

    private static void applyOps(JSONArray ops) throws Exception {
        if (ops == null || ops.length() == 0) return;
        ArrayList<SyncOp> list = new ArrayList<SyncOp>();
        for (int i = 0; i < ops.length(); i++) {
            SyncOp op = SyncOp.fromJson(ops.optJSONObject(i));
            if (op != null) list.add(op);
        }
        mergeIntoLocal(list);
    }

    private static void applySnapshot(JSONObject snapshot) throws Exception {
        if (snapshot == null) return;
        ArrayList<SyncOp> list = new ArrayList<SyncOp>();
        JSONObject fav = snapshot.optJSONObject("fav");
        if (fav != null) {
            Iterator<String> it = fav.keys();
            while (it.hasNext()) {
                String sid = it.next();
                JSONObject o = fav.optJSONObject(sid);
                if (o == null) continue;
                SyncOp op = SyncOp.fav(o.optString("i", ""), safeLong(sid, 0),
                        o.optInt("v", 0) == 1, o.optLong("ts", 0), "", "", "");
                list.add(op);
            }
        }
        JSONObject play = snapshot.optJSONObject("play");
        if (play != null) {
            Iterator<String> it = play.keys();
            while (it.hasNext()) {
                String sid = it.next();
                JSONObject o = play.optJSONObject(sid);
                if (o == null) continue;
                SyncOp op = SyncOp.play(o.optString("i", ""), safeLong(sid, 0), o.optLong("ts", 0),
                        o.optString("n", ""), o.optString("a", ""), o.optString("c", ""));

                if (o.has("v") && o.optInt("v", 1) == 0) op.playDeleted = true;
                list.add(op);
            }
        }
        appendPlaylistSnapshot(list, snapshot.optJSONObject("pl"), false);
        appendPlaylistSnapshot(list, snapshot.optJSONObject("pls"), true);
        appendCollectionSnapshot(list, snapshot.optJSONObject("al"), "al");
        appendCollectionSnapshot(list, snapshot.optJSONObject("ar"), "ar");
        mergeIntoLocal(list);
    }

    private static void appendCollectionSnapshot(List<SyncOp> list, JSONObject group, String type) {
        if (group == null) return;
        Iterator<String> it = group.keys();
        while (it.hasNext()) {
            String id = it.next();
            JSONObject o = group.optJSONObject(id);
            if (o == null) continue;
            list.add(SyncOp.collection(o.optString("i", ""), type, id,
                    o.optInt("v", 0) == 1, o.optLong("ts", 0),
                    o.optString("n", ""), o.optString("a", ""), o.optString("c", ""),
                    o.optInt("ct", 0), o.optString("ex", "")));
        }
    }

    private static void appendPlaylistSnapshot(List<SyncOp> list, JSONObject group, boolean created) {
        if (group == null) return;
        Iterator<String> it = group.keys();
        while (it.hasNext()) {
            String pid = it.next();
            JSONObject o = group.optJSONObject(pid);
            if (o == null) continue;
            String id = o.optString("i", "");
            boolean active = o.optInt("v", 0) == 1;
            long ts = o.optLong("ts", 0);
            String name = o.optString("n", "");
            String cover = o.optString("c", "");

            list.add(created || o.has("tr")
                    ? SyncOp.pls(id, pid, active, ts, name, cover, o.optString("tr", ""))
                    : SyncOp.pl(id, pid, active, ts, name, cover));
        }
    }

    private static void mergeCollectionOps(List<SyncOp> ops, String opType, int storeType) {
        Set<String> ids = com.crmusic.legacy.util.CollectionStore.ids(sApp, storeType);
        Set<String> merged = new java.util.LinkedHashSet<String>(ids);
        for (SyncOp op : ops) {
            if (!opType.equals(op.type)) continue;
            String id = op.songId;
            if (id == null || !id.matches("[0-9]{1,20}") || "0".equals(id)) continue;
            if (op.favValue) {
                merged.add(id);
                if (op.name != null && op.name.length() > 0) {
                    com.crmusic.legacy.util.CollectionStore.Item item =
                            new com.crmusic.legacy.util.CollectionStore.Item();
                    item.id = id;
                    item.name = op.name;
                    item.sub = op.sub;
                    item.coverUrl = op.cover;
                    item.count = op.count;
                    try {
                        item.extraId = Long.parseLong(op.extraId == null ? "" : op.extraId);
                    } catch (Throwable ignored) {
                    }
                    com.crmusic.legacy.util.CollectionStore.putMeta(sApp, storeType, item);
                }
            } else {
                merged.remove(id);
            }
        }
        com.crmusic.legacy.util.CollectionStore.replaceIds(sApp, storeType, merged);
        com.crmusic.legacy.util.CollectionStore.pruneMeta(sApp, storeType);
    }

    private static void mergeIntoLocal(List<SyncOp> ops) throws Exception {
        DatabaseHelper db = DatabaseHelper.getInstance(sApp);

        Set<String> favIds = com.crmusic.legacy.util.FavoriteStore.ids(sApp);

        Set<String> mergedFav = new java.util.LinkedHashSet<String>(favIds);
        for (SyncOp op : ops) {
            if (!"fav".equals(op.type)) continue;
            long songId = safeLong(op.songId, 0);
            if (songId <= 0) continue;
            if (op.favValue) {
                mergedFav.add(String.valueOf(songId));

                if (op.name != null && op.name.length() > 0) {
                    com.crmusic.legacy.util.FavoriteStore.putMeta(sApp, songId, op.name, op.artist, op.cover);
                }
            } else {
                mergedFav.remove(String.valueOf(songId));
            }
        }
        com.crmusic.legacy.util.FavoriteStore.replaceIds(sApp, mergedFav);
        com.crmusic.legacy.util.FavoriteStore.pruneMeta(sApp);

        for (SyncOp op : ops) {
            if (!"pls".equals(op.type)) continue;
            long plId = safeLong(op.songId, 0);
            if (plId <= 0) continue;
            if (!op.favValue) {
                com.crmusic.legacy.util.PlaylistDb.get(sApp).delete(plId);
            } else {
                com.crmusic.legacy.util.PlaylistDb.get(sApp)
                        .applyRemote(plId, op.name, op.cover, op.timestamp, op.tracks);
            }
        }

        java.util.Set<String> plIds = com.crmusic.legacy.util.PlaylistStore.ids(sApp);
        java.util.Set<String> mergedPl = new java.util.LinkedHashSet<String>(plIds);
        for (SyncOp op : ops) {
            if (!"pl".equals(op.type)) continue;
            String pid = op.songId;
            if (pid == null || pid.length() == 0 || !pid.matches("[0-9]{1,20}") || "0".equals(pid)) continue;
            if (op.favValue) {
                mergedPl.add(pid);
                if (op.name != null && op.name.length() > 0 || op.cover != null && op.cover.length() > 0) {
                    com.crmusic.legacy.util.PlaylistStore.putMeta(sApp, pid, op.name, "", op.cover, 0);
                }
            } else {
                mergedPl.remove(pid);
            }
        }
        com.crmusic.legacy.util.PlaylistStore.replaceIds(sApp, mergedPl);
        com.crmusic.legacy.util.PlaylistStore.pruneMeta(sApp);

        mergeCollectionOps(ops, "al", com.crmusic.legacy.util.CollectionStore.ALBUM);
        mergeCollectionOps(ops, "ar", com.crmusic.legacy.util.CollectionStore.ARTIST);

        Map<Long, DatabaseHelper.HistoryRow> merged = new LinkedHashMap<Long, DatabaseHelper.HistoryRow>();
        for (DatabaseHelper.HistoryRow row : db.getHistoryRows()) {
            merged.put(Long.valueOf(row.song.getId()), row);
        }
        for (SyncOp op : ops) {
            if (!"play".equals(op.type)) continue;
            long songId = safeLong(op.songId, 0);
            if (songId <= 0) continue;
            DatabaseHelper.HistoryRow old = merged.get(Long.valueOf(songId));
            if (old != null && op.timestamp < old.timestamp) continue;

            if (op.playDeleted) {
                merged.remove(Long.valueOf(songId));
                continue;
            }
            Song s = new Song();
            s.setId(songId);

            s.setName(nonEmpty(op.name) ? op.name
                    : (old != null && old.song != null ? old.song.getName() : ""));
            s.setOwnerName(nonEmpty(op.artist) ? op.artist
                    : (old != null && old.song != null ? old.song.getOwnerName() : ""));
            String remoteCover = op.cover;
            if (!nonEmpty(remoteCover) || remoteCover.startsWith("file://")) {
                remoteCover = (old != null && old.song != null) ? old.song.getCoverUrl() : "";
            }
            s.setCoverUrl(remoteCover);
            DatabaseHelper.HistoryRow row = new DatabaseHelper.HistoryRow();
            row.song = s;
            row.timestamp = op.timestamp;
            merged.put(Long.valueOf(songId), row);
        }
        List<DatabaseHelper.HistoryRow> rows = new ArrayList<DatabaseHelper.HistoryRow>(merged.values());
        Collections.sort(rows, new Comparator<DatabaseHelper.HistoryRow>() {
            @Override
            public int compare(DatabaseHelper.HistoryRow a, DatabaseHelper.HistoryRow b) {
                return (a.timestamp < b.timestamp) ? 1 : (a.timestamp > b.timestamp) ? -1 : 0;
            }
        });
        db.replaceHistory(rows);
    }

    private static boolean nonEmpty(String s) {
        return s != null && s.length() > 0;
    }

    public static void seedLocalData() {
        if (!canSync()) return;
        if (prefs().getBoolean(KEY_SEEDED, false)) return;
        try {
            DatabaseHelper db = DatabaseHelper.getInstance(sApp);
            long now = System.currentTimeMillis();
            for (DatabaseHelper.HistoryRow row : db.getHistoryRows()) {
                Song s = row.song;
                if (s.getId() <= 0) continue;
                enqueueQuiet(SyncOp.play(nextOpId(), s.getId(), row.timestamp > 0 ? row.timestamp : now,
                        s.getName(), s.getOwnerName(), s.getCoverUrl()));
            }

            for (Song s : com.crmusic.legacy.util.FavoriteStore.songs(sApp)) {
                if (s.getId() <= 0) continue;
                enqueueQuiet(SyncOp.fav(nextOpId(), s.getId(), true, now,
                        s.getName(), s.getOwnerName(), s.getCoverUrl()));
            }

            seedCollection(com.crmusic.legacy.util.CollectionStore.ALBUM, "al", now);
            seedCollection(com.crmusic.legacy.util.CollectionStore.ARTIST, "ar", now);
            prefs().edit().putBoolean(KEY_SEEDED, true).commit();
            syncNow(null, false);
        } catch (Throwable t) {
            Log.w(TAG, "seed failed: " + t.getMessage());
        }
    }

    private static void seedCollection(int type, String opType, long now) {
        java.util.ArrayList<com.crmusic.legacy.util.CollectionStore.Item> items =
                com.crmusic.legacy.util.CollectionStore.collected(sApp, type);
        for (com.crmusic.legacy.util.CollectionStore.Item it : items) {
            if (it.id == null || !it.id.matches("[0-9]{1,20}") || "0".equals(it.id)) continue;
            enqueueQuiet(SyncOp.collection(nextOpId(), opType, it.id, true, now,
                    it.name, it.sub, it.coverUrl, it.count,
                    type == com.crmusic.legacy.util.CollectionStore.ALBUM
                            ? String.valueOf(it.extraId) : ""));
        }
    }

    private static void enqueueQuiet(SyncOp op) {
        if (isLocalSong(op)) return;        try {
            JSONArray arr = readPending();
            if (arr == null) arr = new JSONArray();
            arr.put(op.toJson());
            prefs().edit().putString(KEY_PENDING, arr.toString()).commit();
        } catch (Throwable ignored) {
        }
    }

    private static JSONObject postBlocking(String path, String body, String token, SyncCallback cb) {
        HttpURLConnection conn = null;
        try {
            String base = com.crmusic.legacy.api.ApiClient.getSyncUrl();
            if (base == null || base.length() == 0) {
                fail(cb, "同步地址未配置");
                return null;
            }
            URL url = new URL(base + path);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            conn.setRequestProperty("User-Agent", com.crmusic.legacy.api.ApiClient.getUserAgent());
            if (token != null && token.length() > 0) {
                conn.setRequestProperty("X-CRM-Sync-Token", token);
            }
            conn.getOutputStream().write(body.getBytes("UTF-8"));

            int code = conn.getResponseCode();
            String text = readText(code == 200 ? conn.getInputStream() : conn.getErrorStream());
            Log.w(TAG, "POST " + path + " -> HTTP " + code);
            JSONObject json = null;
            try {
                json = new JSONObject(text);
            } catch (Throwable ignored) {
            }
            if (code == 404) {
                fail(cb, "当前同步线路不可用，请检查云同步线路设置");
                return null;
            }
            if (code == 401) {
                if (path.startsWith("/v1/sync/sync/")) {
                    logoutIfCurrent(token);
                    fail(cb, "登录已失效，请重新登录");
                } else {
                    fail(cb, json != null ? json.optString("error", "未授权") : "未授权");
                }
                return null;
            }
            if (json == null) {
                fail(cb, "服务器返回异常 (HTTP " + code + "): " + brief(text));
                return null;
            }
            if ("/v1/sync/password/".equals(path) && isOk(json) && json.optBoolean("relogin", false)) {
                logoutIfCurrent(token);
            }
            if (cb != null) {
                String err = json.optString("error", "");
                if (isOk(json)) {
                    cb.onSuccess(json.optString("message", ""));
                } else {
                    fail(cb, err.length() > 0 ? err : "请求失败 (HTTP " + code + "): " + brief(text));
                }
            }
            return json;
        } catch (Throwable t) {
            fail(cb, "网络异常: " + (t.getMessage() != null ? t.getMessage() : t.toString()));
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void fail(SyncCallback cb, String msg) {
        lastFailMsg = msg;
        Log.w(TAG, "fail: " + msg);
        if (cb != null) cb.onFail(msg);
    }

    private static void postAuth(final String path, final String body, final SyncCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final JSONObject json = postBlocking(path, body, null, null);
                final boolean ok = json != null && isOk(json);
                final String msg = ok ? "" : lastFailMsg;
                HANDLER.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!ok) {
                            if (cb != null) cb.onFail(msg.length() > 0 ? msg : "请求失败");
                            return;
                        }
                        if (!saveAuth(json)) {
                            if (cb != null) cb.onFail("服务器未返回 token");
                            return;
                        }
                        if (cb != null) cb.onSuccess(msg);
                    }
                });
            }
        }).start();
    }

    private static synchronized boolean saveAuth(JSONObject json) {
        String token = json.optString("token", "");
        if (token == null || token.length() == 0) return false;
        String uid = json.optString("uid", "");
        String user = json.optString("username", "");
        SharedPreferences p = prefs();
        boolean sameAccount = uid.equals(p.getString(KEY_UID, ""));
        SharedPreferences.Editor ed = p.edit()
                .putString(KEY_TOKEN, token)
                .putString(KEY_UID, uid)
                .putString(KEY_USERNAME, user);
        if (!sameAccount) {
            ed.putLong(KEY_CURSOR, 0).putBoolean(KEY_SEEDED, false).putInt(KEY_FAIL_COUNT, 0);
        }
        ed.commit();
        return true;
    }

    private static String brief(String s) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > 120 ? t.substring(0, 120) + "…" : t;
    }

    private static boolean isOk(JSONObject o) {
        if (o == null) return false;
        Object v = o.opt("ok");
        Log.w(TAG, "isOk: ok=" + v + " (" + (v == null ? "null" : v.getClass().getName()) + ")");
        if (v instanceof Boolean) return ((Boolean) v).booleanValue();
        if (v instanceof Number) return ((Number) v).intValue() == 1;
        String s = String.valueOf(v);
        return "1".equals(s) || "true".equalsIgnoreCase(s);
    }

    private static void post(final String path, final String body, final String token,
                             final SyncCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                postBlocking(path, body, token, cb);
            }
        }).start();
    }

    private static String readText(java.io.InputStream in) {
        if (in == null) return "";
        BufferedReader br = null;
        try {
            br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            return sb.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            try {
                if (br != null) br.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    private static JSONArray readPending() {
        try {
            String s = prefs().getString(KEY_PENDING, "");
            if (s == null || s.length() == 0) return new JSONArray();
            return new JSONArray(s);
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    private static JSONArray trimArray(JSONArray arr, int keep) {
        JSONArray out = new JSONArray();
        int from = Math.max(0, arr.length() - keep);
        for (int i = from; i < arr.length(); i++) {
            try {
                out.put(arr.get(i));
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static long safeLong(String s, long def) {
        try {
            return Long.parseLong(s);
        } catch (Throwable t) {
            return def;
        }
    }

    public static String lastSyncText() {
        long time = lastSyncTime();
        if (time <= 0) return "从未同步";
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault());
            return "上次同步 " + f.format(new java.util.Date(time));
        } catch (Throwable t) {
            return "已同步";
        }
    }

    public static void toast(String msg) {
        if (sApp != null && msg != null && msg.length() > 0) {
            Toast.makeText(sApp, msg, Toast.LENGTH_SHORT).show();
        }
    }
}
