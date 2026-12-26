package com.crmusic.legacy.util;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

public final class CollectionStore {
    public static final int ALBUM = 1;
    public static final int ARTIST = 2;

    private static final String PREFS = "media_store";

    private CollectionStore() {
    }

    public static class Item {
        public String id;
        public String name;
        public String sub;
        public String coverUrl;
        public int count;
        public long extraId;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String keyIds(int type) {
        return type == ARTIST ? "artist_ids" : "album_ids";
    }

    private static String keyMeta(int type) {
        return type == ARTIST ? "artist_meta" : "album_meta";
    }

    public static Set<String> ids(Context context, int type) {
        Set<String> out = new LinkedHashSet<String>();
        try {
            JSONArray arr = new JSONArray(prefs(context).getString(keyIds(type), "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (s.length() > 0) out.add(s);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static boolean isCollected(Context context, int type, String id) {
        return id != null && id.length() > 0 && ids(context, type).contains(id);
    }

    public static void collect(Context context, int type, Item item) {
        if (item == null || item.id == null || item.id.length() == 0) return;
        try {
            SharedPreferences p = prefs(context);
            JSONArray arr = new JSONArray(p.getString(keyIds(type), "[]"));
            boolean exists = false;
            for (int i = 0; i < arr.length(); i++) {
                if (item.id.equals(arr.optString(i))) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                arr.put(item.id);
                p.edit().putString(keyIds(type), arr.toString()).commit();
            }
            putMeta(context, type, item);
        } catch (Exception ignored) {
        }
    }

    public static void uncollect(Context context, int type, String id) {
        if (id == null) return;
        try {
            SharedPreferences p = prefs(context);
            JSONArray arr = new JSONArray(p.getString(keyIds(type), "[]"));
            JSONArray left = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (!id.equals(s) && s.length() > 0) left.put(s);
            }
            JSONObject meta = readMeta(p, type);
            meta.remove(id);
            p.edit().putString(keyIds(type), left.toString())
                    .putString(keyMeta(type), meta.toString()).commit();
        } catch (Exception ignored) {
        }
    }

    public static void putMeta(Context context, int type, Item item) {
        if (item == null || item.id == null || item.id.length() == 0) return;
        try {
            SharedPreferences p = prefs(context);
            JSONObject meta = readMeta(p, type);
            JSONObject o = meta.optJSONObject(item.id);
            if (o == null) o = new JSONObject();
            if (item.name != null && item.name.length() > 0) o.put("n", item.name);
            if (item.sub != null && item.sub.length() > 0) o.put("s", item.sub);
            if (item.coverUrl != null && item.coverUrl.length() > 0) o.put("c", item.coverUrl);
            if (item.count > 0) o.put("ct", item.count);
            else if (!o.has("ct")) o.put("ct", 0);
            if (item.extraId > 0) o.put("ex", item.extraId);
            meta.put(item.id, o);
            p.edit().putString(keyMeta(type), meta.toString()).commit();
        } catch (Exception ignored) {
        }
    }

    public static void replaceIds(Context context, int type, Set<String> ids) {
        JSONArray arr = new JSONArray();
        if (ids != null) {
            for (String id : ids) {
                if (id != null && id.length() > 0) arr.put(id);
            }
        }
        prefs(context).edit().putString(keyIds(type), arr.toString()).commit();
    }

    public static void pruneMeta(Context context, int type) {
        SharedPreferences p = prefs(context);
        Set<String> keep = ids(context, type);
        JSONObject meta = readMeta(p, type);
        JSONObject out = new JSONObject();
        java.util.Iterator<String> it = meta.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (keep.contains(k)) {
                try {
                    out.put(k, meta.get(k));
                } catch (Exception ignored) {
                }
            }
        }
        p.edit().putString(keyMeta(type), out.toString()).commit();
    }

    public static ArrayList<Item> collected(Context context, int type) {
        ArrayList<Item> out = new ArrayList<Item>();
        try {
            JSONObject meta = readMeta(prefs(context), type);
            for (String id : ids(context, type)) {
                JSONObject o = meta.optJSONObject(id);
                Item it = new Item();
                it.id = id;
                if (o != null) {
                    it.name = o.optString("n", "");
                    it.sub = o.optString("s", "");
                    it.coverUrl = o.optString("c", "");
                    it.count = o.optInt("ct", 0);
                    it.extraId = o.optLong("ex", 0);
                }
                out.add(it);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static JSONObject readMeta(SharedPreferences p, int type) {
        try {
            return new JSONObject(p.getString(keyMeta(type), "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }
}
