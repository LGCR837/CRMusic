package com.crmusic.legacy.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.crmusic.legacy.model.Song;

import java.util.ArrayList;
import java.util.List;

public class DatabaseHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "crmusic.db";
    private static final int DB_VERSION = 1;

    private static final String TABLE_HISTORY = "play_history";

    private static final int HISTORY_LIMIT = 50;
    private static final String COL_ID = "_id";
    private static final String COL_SONG_ID = "song_id";
    private static final String COL_NAME = "name";
    private static final String COL_ARTIST = "artist";
    private static final String COL_COVER_URL = "cover_url";
    private static final String COL_PLAY_URL = "play_url";
    private static final String COL_TIMESTAMP = "timestamp";

    private static DatabaseHelper instance;

    public static synchronized DatabaseHelper getInstance(Context context) {
        if (instance == null) {
            instance = new DatabaseHelper(context.getApplicationContext());
        }
        return instance;
    }

    private DatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_HISTORY + " (" +
                COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_SONG_ID + " INTEGER, " +
                COL_NAME + " TEXT, " +
                COL_ARTIST + " TEXT, " +
                COL_COVER_URL + " TEXT, " +
                COL_PLAY_URL + " TEXT, " +
                COL_TIMESTAMP + " INTEGER)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_HISTORY);
        onCreate(db);
    }

    @Override
    public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_song ON "
                    + TABLE_HISTORY + "(" + COL_SONG_ID + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_ts ON "
                    + TABLE_HISTORY + "(" + COL_TIMESTAMP + ")");

            db.execSQL("DELETE FROM " + TABLE_HISTORY + " WHERE " + COL_ID + " NOT IN " +
                    "(SELECT " + COL_ID + " FROM " + TABLE_HISTORY
                    + " ORDER BY " + COL_TIMESTAMP + " DESC LIMIT " + HISTORY_LIMIT + ")");
        } catch (Throwable ignored) {
        }
    }

    public void addHistory(Song song) {
        addHistory(song, null);
    }

    public void addHistoryAsync(final Song song, final String actualPlayUrl) {
        if (song == null) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    addHistory(song, actualPlayUrl);
                } catch (Throwable t) {

                }
            }
        }).start();
    }

    public void addHistory(Song song, String actualPlayUrl) {
        long ts = System.currentTimeMillis();
        SQLiteDatabase db = getWritableDatabase();

        String cover = song.getCoverUrl();
        if (cover == null || cover.length() == 0 || cover.startsWith("file://")) {
            Cursor c = db.query(TABLE_HISTORY, new String[]{COL_COVER_URL},
                    COL_SONG_ID + "=?", new String[]{String.valueOf(song.getId())}, null, null, null);
            if (c != null) {
                try {
                    if (c.moveToFirst()) {
                        String oldCover = c.getString(0);
                        if (oldCover != null && oldCover.length() > 0
                                && !oldCover.startsWith("file://")) cover = oldCover;
                    }
                } finally {
                    c.close();
                }
            }
        }

        db.beginTransaction();
        try {
            db.delete(TABLE_HISTORY, COL_SONG_ID + "=?", new String[]{String.valueOf(song.getId())});

            String playUrl = actualPlayUrl;
            if (playUrl == null || playUrl.length() == 0) {
                playUrl = song.getPlayUrl();
            }

            ContentValues values = new ContentValues();
            values.put(COL_SONG_ID, song.getId());
            values.put(COL_NAME, song.getName());
            values.put(COL_ARTIST, song.getOwnerName());
            values.put(COL_COVER_URL, cover != null ? cover : "");
            values.put(COL_PLAY_URL, playUrl);
            values.put(COL_TIMESTAMP, ts);
            db.insert(TABLE_HISTORY, null, values);

            db.execSQL("DELETE FROM " + TABLE_HISTORY + " WHERE " + COL_ID + " NOT IN " +
                    "(SELECT " + COL_ID + " FROM " + TABLE_HISTORY + " ORDER BY " + COL_TIMESTAMP + " DESC LIMIT " + HISTORY_LIMIT + ")");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }

        com.crmusic.legacy.sync.SyncManager.onPlayed(song, ts);
    }

    public static class HistoryRow {
        public Song song;
        public long timestamp;
    }

    public ArrayList<HistoryRow> getHistoryRows() {
        ArrayList<HistoryRow> list = new ArrayList<HistoryRow>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_HISTORY, null, null, null, null, null,
                COL_TIMESTAMP + " DESC", null);
        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    Song song = new Song();
                    song.setId(cursor.getLong(cursor.getColumnIndex(COL_SONG_ID)));
                    song.setName(cursor.getString(cursor.getColumnIndex(COL_NAME)));
                    song.setOwnerName(cursor.getString(cursor.getColumnIndex(COL_ARTIST)));
                    song.setCoverUrl(cursor.getString(cursor.getColumnIndex(COL_COVER_URL)));
                    song.setMediaUrl(cursor.getString(cursor.getColumnIndex(COL_PLAY_URL)));
                    HistoryRow row = new HistoryRow();
                    row.song = song;
                    row.timestamp = cursor.getLong(cursor.getColumnIndex(COL_TIMESTAMP));
                    list.add(row);
                }
            } finally {
                cursor.close();
            }
        }
        return list;
    }

    public void replaceHistory(List<HistoryRow> rows) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_HISTORY, null, null);
            int n = 0;
            for (HistoryRow row : rows) {
                if (row == null || row.song == null) continue;
                ContentValues v = new ContentValues();
                v.put(COL_SONG_ID, row.song.getId());
                v.put(COL_NAME, row.song.getName());
                v.put(COL_ARTIST, row.song.getOwnerName());
                v.put(COL_COVER_URL, row.song.getCoverUrl());
                v.put(COL_PLAY_URL, row.song.getPlayUrl());
                v.put(COL_TIMESTAMP, row.timestamp);
                db.insert(TABLE_HISTORY, null, v);
                if (++n >= HISTORY_LIMIT) break;
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public String getSongPlayUrl(long songId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_HISTORY, new String[]{COL_PLAY_URL},
                COL_SONG_ID + "=?", new String[]{String.valueOf(songId)},
                null, null, COL_TIMESTAMP + " DESC", "1");
        try {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } finally {
            if (cursor != null) cursor.close();
        }
        return null;
    }

    public ArrayList<Song> getHistory() {
        ArrayList<Song> list = new ArrayList<Song>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_HISTORY, null, null, null, null, null,
                COL_TIMESTAMP + " DESC", "200");

        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    Song song = new Song();
                    song.setId(cursor.getLong(cursor.getColumnIndex(COL_SONG_ID)));
                    song.setName(cursor.getString(cursor.getColumnIndex(COL_NAME)));
                    song.setOwnerName(cursor.getString(cursor.getColumnIndex(COL_ARTIST)));
                    song.setCoverUrl(cursor.getString(cursor.getColumnIndex(COL_COVER_URL)));
                    song.setMediaUrl(cursor.getString(cursor.getColumnIndex(COL_PLAY_URL)));
                    list.add(song);
                }
            } finally {
                cursor.close();
            }
        }
        return list;
    }

    public void clearHistory() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_HISTORY, null, null);
    }

    public boolean isInHistory(long songId) {
        Cursor c = null;
        try {
            SQLiteDatabase db = getReadableDatabase();
            c = db.query(TABLE_HISTORY, new String[]{COL_SONG_ID},
                    COL_SONG_ID + "=?", new String[]{String.valueOf(songId)},
                    null, null, null, "1");
            return c != null && c.moveToFirst();
        } catch (Throwable t) {
            return false;
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
    }

    public void deleteHistory(long songId) {
        try {
            SQLiteDatabase db = getWritableDatabase();
            db.delete(TABLE_HISTORY, COL_SONG_ID + "=?", new String[]{String.valueOf(songId)});
        } catch (Throwable ignored) {
        }
    }

    public ArrayList<Song> getSongsByIds(java.util.Set<String> ids) {
        ArrayList<Song> list = new ArrayList<Song>();
        if (ids == null || ids.isEmpty()) return list;
        SQLiteDatabase db = getReadableDatabase();
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (String id : ids) {
            if (id == null || id.length() == 0) continue;
            if (count > 0) sb.append(",");
            sb.append(id);
            count++;
        }
        if (count == 0) return list;
        Cursor cursor = db.query(TABLE_HISTORY, null,
                COL_SONG_ID + " IN (" + sb.toString() + ")",
                null, null, null, COL_TIMESTAMP + " DESC");
        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    Song song = new Song();
                    song.setId(cursor.getLong(cursor.getColumnIndex(COL_SONG_ID)));
                    song.setName(cursor.getString(cursor.getColumnIndex(COL_NAME)));
                    song.setOwnerName(cursor.getString(cursor.getColumnIndex(COL_ARTIST)));
                    song.setCoverUrl(cursor.getString(cursor.getColumnIndex(COL_COVER_URL)));
                    song.setMediaUrl(cursor.getString(cursor.getColumnIndex(COL_PLAY_URL)));
                    list.add(song);
                }
            } finally {
                cursor.close();
            }
        }
        return list;
    }

    public void closeDb() {
        if (instance != null) {
            SQLiteDatabase db = instance.getWritableDatabase();
            if (db != null && db.isOpen()) {
                db.close();
            }
        }
    }
}
