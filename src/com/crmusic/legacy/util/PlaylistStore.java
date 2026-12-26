package com.crmusic.legacy.util;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

public final class PlaylistStore {
    private static final String PREFS = "playlist_store";
    private static final String KEY_IDS = "playlist_ids";
    private static final String KEY_META = "playlist_meta";

    private PlaylistStore() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static class PlaylistMeta {
        public String id;
        public String name;
        public String creator;
        public String coverUrl;
        public int trackCount;
    }

    public static java.util.Set<String> ids(Context context) {
        java.util.Set<String> out = new java.util.LinkedHashSet<String>();
        try {
            JSONArray arr = new JSONArray(prefs(context).getString(KEY_IDS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (s.length() > 0) out.add(s);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static boolean isCollected(Context context, String playlistId) {
        return ids(context).contains(playlistId);
    }

    public static void collect(Context context, String playlistId, String name,
                               String creator, String coverUrl, int trackCount) {
        if (playlistId == null || playlistId.length() == 0) return;
        try {
            SharedPreferences p = prefs(context);
            JSONArray arr = new JSONArray(p.getString(KEY_IDS, "[]"));
            boolean exists = false;
            for (int i = 0; i < arr.length(); i++) {
                if (playlistId.equals(arr.optString(i))) { exists = true; break; }
            }
            if (!exists) {
                arr.put(playlistId);
                p.edit().putString(KEY_IDS, arr.toString()).commit();
            }
            putMeta(context, playlistId, name, creator, coverUrl, trackCount);
        } catch (Exception ignored) {
        }
    }

    public static void uncollect(Context context, String playlistId) {
        try {
            SharedPreferences p = prefs(context);
            JSONArray arr = new JSONArray(p.getString(KEY_IDS, "[]"));
            JSONArray left = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                if (!playlistId.equals(arr.optString(i))) left.put(arr.optString(i));
            }
            p.edit().putString(KEY_IDS, left.toString()).commit();
            JSONObject meta = readMeta(p);
            meta.remove(playlistId);
            p.edit().putString(KEY_META, meta.toString()).commit();
        } catch (Exception ignored) {
        }
    }

    public static void replaceIds(Context context, java.util.Set<String> ids) {
        try {
            JSONArray arr = new JSONArray();
            for (String id : ids) arr.put(id);
            prefs(context).edit().putString(KEY_IDS, arr.toString()).commit();
        } catch (Exception ignored) {
        }
    }

    public static void pruneMeta(Context context) {
        try {
            SharedPreferences p = prefs(context);
            JSONObject meta = readMeta(p);
            java.util.Set<String> keep = ids(context);
            boolean changed = false;
            java.util.Iterator<String> it = meta.keys();
            while (it.hasNext()) {
                String id = it.next();
                if (!keep.contains(id)) { it.remove(); changed = true; }
            }
            if (changed) p.edit().putString(KEY_META, meta.toString()).commit();
        } catch (Exception ignored) {
        }
    }

    public static void putMeta(Context context, String playlistId, String name,
                               String creator, String coverUrl, int trackCount) {
        if (playlistId == null || playlistId.length() == 0) return;
        try {
            SharedPreferences p = prefs(context);
            JSONObject meta = readMeta(p);
            JSONObject item = meta.optJSONObject(playlistId);
            if (item == null) item = new JSONObject();
            if (name != null && name.length() > 0) item.put("n", name);
            if (creator != null && creator.length() > 0) item.put("cr", creator);
            if (coverUrl != null && coverUrl.length() > 0) item.put("c", coverUrl);

            if (trackCount > 0) {
                item.put("tc", trackCount);
            } else if (!item.has("tc")) {
                item.put("tc", 0);
            }
            if (item.length() == 0) return;
            meta.put(playlistId, item);
            p.edit().putString(KEY_META, meta.toString()).commit();
        } catch (Exception ignored) {
        }
    }

    public static ArrayList<PlaylistMeta> collected(Context context) {
        ArrayList<PlaylistMeta> out = new ArrayList<PlaylistMeta>();
        try {
            JSONObject meta = readMeta(prefs(context));
            for (String id : ids(context)) {
                JSONObject item = meta.optJSONObject(id);
                PlaylistMeta pm = new PlaylistMeta();
                pm.id = id;
                if (item != null) {
                    pm.name = item.optString("n", "");
                    pm.creator = item.optString("cr", "");
                    pm.coverUrl = item.optString("c", "");
                    pm.trackCount = item.optInt("tc", 0);
                }
                out.add(pm);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static JSONObject readMeta(SharedPreferences p) {
        try {
            return new JSONObject(p.getString(KEY_META, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }
}
