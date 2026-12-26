package com.crmusic.legacy.util;

import android.content.Context;
import android.content.SharedPreferences;

import com.crmusic.legacy.db.DatabaseHelper;
import com.crmusic.legacy.model.Song;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

public class FavoriteStore {
    private static final String PREFS = "crmusic_prefs";
    private static final String KEY_IDS = "favorites";
    private static final String KEY_META = "fav_meta";

    private FavoriteStore() {
    }

    public static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static Set<String> ids(Context context) {
        return PreferenceCompat.getStringSet(prefs(context), KEY_IDS);
    }

    public static boolean isFavorite(Context context, long songId) {
        Set<String> favs = ids(context);
        return favs != null && favs.contains(String.valueOf(songId));
    }

    private static final Object LOCK = new Object();

    public static boolean toggle(Context context, long songId, String name, String artist, String cover) {
        synchronized (LOCK) {
            SharedPreferences p = prefs(context);

            Set<String> favs = new java.util.LinkedHashSet<String>(ids(context));
            String key = String.valueOf(songId);
            boolean nowFav;
            if (favs.contains(key)) {
                favs.remove(key);
                nowFav = false;
            } else {
                favs.add(key);
                nowFav = true;
                putMeta(context, songId, name, artist, cover);
            }
            PreferenceCompat.putStringSet(p.edit(), KEY_IDS, favs).commit();
            return nowFav;
        }
    }

    public static void replaceIds(Context context, Set<String> ids) {
        synchronized (LOCK) {
            Set<String> ordered = new java.util.LinkedHashSet<String>(ids);
            PreferenceCompat.putStringSet(prefs(context).edit(), KEY_IDS, ordered).commit();
        }
    }

    public static void putMeta(Context context, long songId, String name, String artist, String cover) {
        if (songId <= 0) return;
        SharedPreferences p = prefs(context);
        JSONObject meta = readMeta(p);
        JSONObject item = meta.optJSONObject(String.valueOf(songId));
        if (item == null) item = new JSONObject();
        try {
            if (name != null && name.length() > 0) item.put("n", name);
            if (artist != null && artist.length() > 0) item.put("a", artist);
            if (cover != null && cover.length() > 0) item.put("c", cover);
        } catch (Exception ignored) {
        }
        if (item.length() == 0) return;
        try {
            meta.put(String.valueOf(songId), item);
            p.edit().putString(KEY_META, meta.toString()).commit();
        } catch (Exception ignored) {
        }
    }

    public static ArrayList<Song> songs(Context context) {
        ArrayList<Song> out = new ArrayList<Song>();
        Set<String> favIds = ids(context);
        if (favIds == null || favIds.isEmpty()) return out;
        JSONObject meta = readMeta(prefs(context));

        Set<String> missing = new HashSet<String>();
        Set<String> coverMissing = new HashSet<String>();
        for (String id : favIds) {
            if (id == null || id.length() == 0) continue;
            JSONObject item = meta.optJSONObject(id);
            Song s = null;
            if (item != null && item.optString("n", "").length() > 0) {
                s = new Song();
                s.setId(safeLong(id, 0));
                s.setName(item.optString("n", ""));
                s.setOwnerName(item.optString("a", ""));
                s.setCoverUrl(item.optString("c", ""));

                if (s.getCoverUrl() == null || s.getCoverUrl().length() == 0) coverMissing.add(id);
            } else {
                missing.add(id);
            }
            if (s != null) out.add(s);
        }

        if (!missing.isEmpty()) {
            ArrayList<Song> fromDb = DatabaseHelper.getInstance(context).getSongsByIds(missing);
            for (Song s : fromDb) {
                out.add(s);
                putMeta(context, s.getId(), s.getName(), s.getOwnerName(), s.getCoverUrl());
            }
        }

        if (!coverMissing.isEmpty()) {
            ArrayList<Song> dbCovers = DatabaseHelper.getInstance(context).getSongsByIds(coverMissing);
            for (Song dbSong : dbCovers) {
                String c = dbSong.getCoverUrl();
                if (c == null || c.length() == 0) continue;
                for (Song row : out) {
                    if (row.getId() == dbSong.getId()) {
                        row.setCoverUrl(c);
                        break;
                    }
                }
                JSONObject item = meta.optJSONObject(String.valueOf(dbSong.getId()));
                if (item != null) {
                    putMeta(context, dbSong.getId(), item.optString("n", ""), item.optString("a", ""), c);
                }
            }
        }
        return out;
    }

    private static JSONObject readMeta(SharedPreferences p) {
        try {
            String s = p.getString(KEY_META, "");
            if (s == null || s.length() == 0) return new JSONObject();
            return new JSONObject(s);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static long safeLong(String s, long def) {
        try {
            return Long.parseLong(s);
        } catch (Throwable t) {
            return def;
        }
    }

    public static void pruneMeta(Context context) {
        SharedPreferences p = prefs(context);
        Set<String> favIds = ids(context);
        JSONObject meta = readMeta(p);
        if (meta.length() == 0) return;
        JSONObject kept = new JSONObject();
        Iterator<String> it = meta.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (favIds != null && favIds.contains(k)) {
                try {
                    kept.put(k, meta.get(k));
                } catch (Exception ignored) {
                }
            }
        }
        try {
            p.edit().putString(KEY_META, kept.toString()).commit();
        } catch (Exception ignored) {
        }
    }
}
