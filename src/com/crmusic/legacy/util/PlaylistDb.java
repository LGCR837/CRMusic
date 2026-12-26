package com.crmusic.legacy.util;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.crmusic.legacy.model.MusicPlaylist;
import com.crmusic.legacy.model.Song;

import java.util.ArrayList;
import java.util.HashMap;

public final class PlaylistDb extends SQLiteOpenHelper {

    private static final String DB = "crmusic_playlist.db";
    private static final int VER = 1;
    private static final String T_PL = "playlist";
    private static final String T_TR = "playlist_track";

    private static PlaylistDb instance;

    public static synchronized PlaylistDb get(Context c) {
        if (instance == null) instance = new PlaylistDb(c.getApplicationContext());
        return instance;
    }

    private PlaylistDb(Context c) {
        super(c, DB, null, VER);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + T_PL + " ("
                + "_id INTEGER PRIMARY KEY,"
                + "name TEXT,cover TEXT,created INTEGER,updated INTEGER)");
        db.execSQL("CREATE TABLE IF NOT EXISTS " + T_TR + " ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "playlist_id INTEGER,song_id INTEGER,ord INTEGER,"
                + "name TEXT,artist TEXT,cover TEXT)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_tr_pl ON " + T_TR + "(playlist_id,ord)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {

        onCreate(db);
    }

    public ArrayList<MusicPlaylist> list() {
        ArrayList<MusicPlaylist> out = new ArrayList<MusicPlaylist>();
        Cursor c = null;
        try {
            c = getReadableDatabase().query(T_PL, null, null, null, null, null, "updated DESC");
            while (c.moveToNext()) out.add(readPlaylist(c));
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
        return out;
    }

    public MusicPlaylist get(long id) {
        Cursor c = null;
        try {
            c = getReadableDatabase().query(T_PL, null, "_id=?",
                    new String[]{String.valueOf(id)}, null, null, null);
            if (!c.moveToNext()) return null;
            MusicPlaylist pl = readPlaylist(c);
            pl.tracks = tracks(id);
            return pl;
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
    }

    public ArrayList<Song> tracks(long playlistId) {
        ArrayList<Song> out = new ArrayList<Song>();
        Cursor c = null;
        try {
            c = getReadableDatabase().query(T_TR, null, "playlist_id=?",
                    new String[]{String.valueOf(playlistId)}, null, null, "ord ASC");
            while (c.moveToNext()) {
                Song s = new Song();
                s.setId(c.getLong(c.getColumnIndex("song_id")));
                s.setName(c.getString(c.getColumnIndex("name")));
                s.setOwnerName(c.getString(c.getColumnIndex("artist")));
                s.setCoverUrl(c.getString(c.getColumnIndex("cover")));
                out.add(s);
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
        return out;
    }

    private MusicPlaylist readPlaylist(Cursor c) {
        MusicPlaylist pl = new MusicPlaylist();
        pl.id = c.getLong(c.getColumnIndex("_id"));
        pl.name = nz(c.getString(c.getColumnIndex("name")));
        pl.cover = nz(c.getString(c.getColumnIndex("cover")));
        pl.created = c.getLong(c.getColumnIndex("created"));
        pl.updated = c.getLong(c.getColumnIndex("updated"));
        return pl;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    public long create(String name) {
        long id = System.currentTimeMillis();
        long now = id;
        ContentValues v = new ContentValues();
        v.put("_id", id);
        v.put("name", nz(name));
        v.put("cover", "");
        v.put("created", now);
        v.put("updated", now);
        try {
            getWritableDatabase().insert(T_PL, null, v);
        } catch (Throwable ignored) {
        }
        return id;
    }

    public void rename(long id, String name) {
        try {
            ContentValues v = new ContentValues();
            v.put("name", nz(name));
            v.put("updated", System.currentTimeMillis());
            getWritableDatabase().update(T_PL, v, "_id=?", new String[]{String.valueOf(id)});
        } catch (Throwable ignored) {
        }
    }

    public void delete(long id) {
        try {
            SQLiteDatabase db = getWritableDatabase();
            db.delete(T_TR, "playlist_id=?", new String[]{String.valueOf(id)});
            db.delete(T_PL, "_id=?", new String[]{String.valueOf(id)});
        } catch (Throwable ignored) {
        }
    }

    public boolean addSong(long playlistId, Song s) {
        if (s == null) return false;
        try {
            SQLiteDatabase db = getWritableDatabase();
            Cursor c = db.query(T_TR, new String[]{"_id"}, "playlist_id=? AND song_id=?",
                    new String[]{String.valueOf(playlistId), String.valueOf(s.getId())},
                    null, null, null);
            boolean exists = c != null && c.moveToNext();
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
            if (exists) return false;

            int ord = nextOrd(db, playlistId);
            ContentValues v = new ContentValues();
            v.put("playlist_id", playlistId);
            v.put("song_id", s.getId());
            v.put("ord", ord);
            v.put("name", nz(s.getName()));
            v.put("artist", nz(s.getOwnerName()));
            v.put("cover", nz(s.getCoverUrl()));
            db.insert(T_TR, null, v);
            touch(playlistId);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private int nextOrd(SQLiteDatabase db, long playlistId) {
        Cursor c = null;
        try {
            c = db.rawQuery("SELECT COALESCE(MAX(ord),-1)+1 FROM " + T_TR + " WHERE playlist_id=?",
                    new String[]{String.valueOf(playlistId)});
            if (c.moveToNext()) return c.getInt(0);
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
        return 0;
    }

    public void removeSong(long playlistId, long songId) {
        try {
            getWritableDatabase().delete(T_TR, "playlist_id=? AND song_id=?",
                    new String[]{String.valueOf(playlistId), String.valueOf(songId)});
            touch(playlistId);
        } catch (Throwable ignored) {
        }
    }

    public void setOrder(long playlistId, ArrayList<Long> songIds) {
        if (songIds == null) return;
        SQLiteDatabase db = null;
        try {
            db = getWritableDatabase();
            db.beginTransaction();
            for (int i = 0; i < songIds.size(); i++) {
                ContentValues v = new ContentValues();
                v.put("ord", i);
                db.update(T_TR, v, "playlist_id=? AND song_id=?",
                        new String[]{String.valueOf(playlistId), String.valueOf(songIds.get(i))});
            }
            db.setTransactionSuccessful();
        } catch (Throwable ignored) {
        } finally {
            if (db != null) {
                try { db.endTransaction(); } catch (Throwable ignored) {}
            }
        }
        touch(playlistId);
    }

    public void touch(long playlistId) {
        try {
            ContentValues v = new ContentValues();
            v.put("updated", System.currentTimeMillis());
            getWritableDatabase().update(T_PL, v, "_id=?", new String[]{String.valueOf(playlistId)});
        } catch (Throwable ignored) {
        }
    }

    public void setCover(long playlistId, String cover) {
        try {
            ContentValues v = new ContentValues();
            v.put("cover", nz(cover));
            v.put("updated", System.currentTimeMillis());
            getWritableDatabase().update(T_PL, v, "_id=?", new String[]{String.valueOf(playlistId)});
        } catch (Throwable ignored) {
        }
    }

    public void applyRemote(long id, String name, String cover, long ts, String tracksCsv) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            MusicPlaylist local = get(id);
            if (local != null && local.updated > ts) return;
            String[] args = {String.valueOf(id)};
            ContentValues v = new ContentValues();
            v.put("name", nz(name));
            if (cover != null && cover.length() > 0) v.put("cover", cover);
            v.put("updated", ts);
            if (local == null) {
                v.put("_id", id);
                v.put("created", ts);
                db.insertOrThrow(T_PL, null, v);
            } else {
                db.update(T_PL, v, "_id=?", args);
            }

            ArrayList<Song> old = local == null ? new ArrayList<Song>() : local.tracks;
            ArrayList<Song> merged = mergeRemoteTracks(old, tracksCsv);
            db.delete(T_TR, "playlist_id=? AND song_id>=0", args);
            for (int i = 0; i < merged.size(); i++) {
                Song song = merged.get(i);
                ContentValues t = new ContentValues();
                t.put("ord", i);
                if (song.getId() < 0) {
                    db.update(T_TR, t, "playlist_id=? AND song_id=?",
                            new String[]{args[0], String.valueOf(song.getId())});
                } else {
                    t.put("playlist_id", id);
                    t.put("song_id", song.getId());
                    t.put("name", nz(song.getName()));
                    t.put("artist", nz(song.getOwnerName()));
                    t.put("cover", nz(song.getCoverUrl()));
                    db.insertOrThrow(T_TR, null, t);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    static ArrayList<Song> mergeRemoteTracks(ArrayList<Song> old, String tracksCsv) {
        HashMap<Long, Song> meta = new HashMap<Long, Song>();
        for (Song song : old) meta.put(song.getId(), song);
        ArrayList<Song> remote = new ArrayList<Song>();
        for (String raw : nz(tracksCsv).split(",")) {
            long sid;
            try { sid = Long.parseLong(raw.trim()); } catch (NumberFormatException e) { continue; }
            if (sid <= 0) continue;
            Song known = meta.get(sid);
            remote.add(known == null ? new Song(sid, "", "", "") : known);
        }

        ArrayList<Song> merged = new ArrayList<Song>();
        int next = 0;
        for (Song song : old) {
            if (song.getId() < 0) merged.add(song);
            else if (next < remote.size()) merged.add(remote.get(next++));
        }
        while (next < remote.size()) merged.add(remote.get(next++));
        return merged;
    }

    public static String toCsv(ArrayList<Song> tracks) {
        if (tracks == null || tracks.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tracks.size(); i++) {
            long id = tracks.get(i).getId();
            if (id <= 0) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(id);
        }
        return sb.toString();
    }
}
