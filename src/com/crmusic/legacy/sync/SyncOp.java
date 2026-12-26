package com.crmusic.legacy.sync;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class SyncOp {
    public String id;
    public String type;
    public String songId;
    public boolean favValue;
    public long timestamp;
    public String name;
    public String artist;
    public String cover;

    public boolean playDeleted;

    public String tracks = "";

    public String sub = "";

    public int count;

    public String extraId = "";

    public static SyncOp fav(String id, long songId, boolean fav, long ts,
                             String name, String artist, String cover) {
        SyncOp op = new SyncOp();
        op.id = id;
        op.type = "fav";
        op.songId = String.valueOf(songId);
        op.favValue = fav;
        op.timestamp = ts;
        op.name = name;
        op.artist = artist;
        op.cover = cover;
        return op;
    }

    public static SyncOp play(String id, long songId, long ts,
                              String name, String artist, String cover) {
        SyncOp op = new SyncOp();
        op.id = id;
        op.type = "play";
        op.songId = String.valueOf(songId);
        op.timestamp = ts;
        op.name = name;
        op.artist = artist;
        op.cover = cover;
        return op;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("i", id);
        o.put("t", type);
        o.put("s", songId);
        o.put("ts", timestamp);

        if ("fav".equals(type) || "pl".equals(type) || "pls".equals(type)
                || "al".equals(type) || "ar".equals(type)) {
            o.put("v", favValue ? 1 : 0);
        } else if ("play".equals(type) && playDeleted) {
            o.put("v", 0);
        }

        if ("pls".equals(type)) {
            try {
                o.put("tr", tracks == null ? "" : tracks);
            } catch (JSONException ignored) {
            }
        }
        if ("al".equals(type) || "ar".equals(type)) {
            if (count > 0) o.put("ct", count);
            if ("al".equals(type)) putIfHas(o, "ex", extraId);
        }
        if (!"0".equals(songId)) {
            putIfHas(o, "n", name);
            putIfHas(o, "a", "al".equals(type) || "ar".equals(type) ? sub : artist);

            if (cover == null || !cover.startsWith("file://")) putIfHas(o, "c", cover);
        }
        return o;
    }

    private static void putIfHas(JSONObject o, String key, String value) {
        try {
            if (value != null && value.length() > 0) o.put(key, value);
        } catch (JSONException ignored) {
        }
    }

    public static SyncOp pls(String id, String playlistId, boolean alive, long ts,
                             String name, String cover, String tracksCsv) {
        SyncOp op = new SyncOp();
        op.id = id;
        op.type = "pls";
        op.songId = playlistId;
        op.favValue = alive;
        op.timestamp = ts;
        op.name = name;
        op.cover = cover;
        op.tracks = tracksCsv == null ? "" : tracksCsv;
        return op;
    }

    public static SyncOp pl(String id, String playlistId, boolean fav, long ts,
                            String name, String cover) {
        SyncOp op = new SyncOp();
        op.id = id;
        op.type = "pl";
        op.songId = playlistId;
        op.favValue = fav;
        op.timestamp = ts;
        op.name = name;
        op.cover = cover;
        return op;
    }

    public static SyncOp collection(String opId, String type, String itemId, boolean fav,
                                    long ts, String name, String sub, String cover,
                                    int count, String extraId) {
        SyncOp op = new SyncOp();
        op.id = opId;
        op.type = type;
        op.songId = itemId;
        op.favValue = fav;
        op.timestamp = ts;
        op.name = name;
        op.sub = sub;
        op.cover = cover;
        op.count = count;
        op.extraId = extraId;
        return op;
    }

    public static SyncOp fromJson(JSONObject o) {
        if (o == null) return null;
        try {
            SyncOp op = new SyncOp();
            op.id = o.optString("i", "");
            op.type = o.optString("t", "");
            op.songId = o.optString("s", "");
            op.favValue = o.optInt("v", 0) == 1;
            op.playDeleted = "play".equals(op.type) && o.has("v") && o.optInt("v", 1) == 0;
            op.timestamp = o.optLong("ts", 0);
            op.name = o.optString("n", "");
            op.artist = o.optString("a", "");
            op.cover = o.optString("c", "");
            if (op.id.length() == 0 || op.songId.length() == 0 || op.timestamp <= 0) return null;
            op.tracks = o.optString("tr", "");
            if ("al".equals(op.type) || "ar".equals(op.type)) {
                op.sub = op.artist;
                op.count = o.optInt("ct", 0);
                op.extraId = o.optString("ex", "");
            }
            if (!"fav".equals(op.type) && !"play".equals(op.type)
                    && !"pl".equals(op.type) && !"pls".equals(op.type)
                    && !"al".equals(op.type) && !"ar".equals(op.type)) return null;
            return op;
        } catch (Throwable t) {
            return null;
        }
    }

    public boolean newerThan(long otherTs, String otherId) {
        if (timestamp != otherTs) return timestamp > otherTs;
        return id.compareTo(otherId == null ? "" : otherId) > 0;
    }
}
