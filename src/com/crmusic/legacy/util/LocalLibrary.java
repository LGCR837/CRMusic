package com.crmusic.legacy.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.crmusic.legacy.model.Song;

import org.json.JSONArray;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

public final class LocalLibrary {

    private static final String TAG = "CRMusic-Local";
    private static final String PREF = "crmusic_prefs";
    private static final String KEY_FOLDERS = "local_folders";

    private static final long ID_BASE = 1000000000L;

    private static final String[] AUDIO_EXT = {
            ".mp3", ".flac", ".wav", ".m4a", ".aac", ".ogg", ".opus", ".wma", ".ape"
    };
    private static final String[] IMAGE_EXT = {".jpg", ".jpeg", ".png", ".webp"};

    private LocalLibrary() {
    }

    public static ArrayList<String> getFolders(Context ctx) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            String raw = prefs(ctx).getString(KEY_FOLDERS, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String p = arr.optString(i, "");
                if (p != null && p.length() > 0) out.add(p);
            }
        } catch (Throwable t) {
            Log.w(TAG, "getFolders failed: " + t);
        }
        return out;
    }

    public static void addFolder(Context ctx, String path) {
        if (path == null || path.length() == 0) return;
        ArrayList<String> list = getFolders(ctx);
        for (String p : list) {
            if (p.equals(path)) return;
        }
        list.add(path);
        saveFolders(ctx, list);
    }

    public static void removeFolder(Context ctx, String path) {
        ArrayList<String> list = getFolders(ctx);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).equals(path)) list.remove(i);
        }
        saveFolders(ctx, list);
    }

    private static void saveFolders(Context ctx, ArrayList<String> list) {
        JSONArray arr = new JSONArray();
        for (String p : list) arr.put(p);
        prefs(ctx).edit().putString(KEY_FOLDERS, arr.toString()).commit();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static ArrayList<Song> scanAll(Context ctx) {
        ArrayList<Song> out = new ArrayList<Song>();
        HashSet<Long> seen = new HashSet<Long>();
        for (String dir : getFolders(ctx)) {
            ArrayList<Song> one = scanFolder(dir);
            for (Song s : one) {
                if (s == null) continue;
                if (seen.add(s.getId())) out.add(s);
            }
        }
        Collections.sort(out, new Comparator<Song>() {
            @Override
            public int compare(Song a, Song b) {
                String x = a.getName() == null ? "" : a.getName();
                String y = b.getName() == null ? "" : b.getName();
                return x.compareToIgnoreCase(y);
            }
        });
        return out;
    }

    public static ArrayList<Song> scanFolder(String dirPath) {
        ArrayList<Song> out = new ArrayList<Song>();
        if (dirPath == null) return out;
        File dir = new File(dirPath);
        if (!dir.exists() || !dir.isDirectory()) return out;
        File[] files;
        try {
            files = dir.listFiles();
        } catch (Throwable t) {
            return out;
        }
        if (files == null) return out;
        Arrays.sort(files, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        for (File f : files) {
            if (f == null || !f.isFile()) continue;
            if (!isAudio(f.getName())) continue;
            Song s = toSong(f);
            if (s != null) out.add(s);
        }
        return out;
    }

    public static boolean isAudio(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase();
        for (String ext : AUDIO_EXT) {
            if (lower.endsWith(ext)) return true;
        }
        return false;
    }

    public static Song toSong(File f) {
        if (f == null) return null;
        String path = f.getAbsolutePath();
        Song s = new Song();
        s.setId(idForPath(path));
        s.setName(stripExt(f.getName()));
        s.setOwnerName("本地");
        s.setSongUrl("file://" + path);
        s.setLyricsUrl("");
        s.setDuration("");

        File lrc = findSibling(f, new String[]{".lrc", ".LRC", ".txt"});
        if (lrc != null) s.setLyricsUrl("file://" + lrc.getAbsolutePath());

        File img = findSibling(f, IMAGE_EXT);
        if (img != null) s.setCoverUrl("file://" + img.getAbsolutePath());
        return s;
    }

    private static File findSibling(File audio, String[] exts) {
        try {
            String base = stripExt(audio.getName());
            File dir = audio.getParentFile();
            if (dir == null) return null;
            for (String ext : exts) {
                File cand = new File(dir, base + ext);
                if (cand.exists() && cand.isFile() && cand.length() > 0) return cand;
            }

            File[] all = dir.listFiles();
            if (all == null) return null;
            for (File f : all) {
                if (f == null || !f.isFile()) continue;
                String n = stripExt(f.getName());
                if (!n.equalsIgnoreCase(base)) continue;
                String lower = f.getName().toLowerCase();
                for (String ext : exts) {
                    if (lower.endsWith(ext.toLowerCase())) return f;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static String stripExt(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    public static long idForPath(String path) {
        if (path == null) return -1;
        long h = path.hashCode() & 0x7FFFFFFFL;
        return -(h % ID_BASE) - 1;
    }

    public static boolean isLocalId(long id) {
        return id < 0;
    }

    public static String readLyric(Context ctx, long id) {
        try {
            String path = pathOfId(ctx, id);
            if (path == null) return null;
            File audio = new File(path);
            File lrc = findSibling(audio, new String[]{".lrc", ".LRC", ".txt"});
            if (lrc == null || !lrc.exists()) return null;
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(new java.io.FileInputStream(lrc), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            try {
                String line;
                while ((line = r.readLine()) != null) sb.append(line).append('\n');
            } finally {
                try {
                    r.close();
                } catch (Throwable ignored) {
                }
            }
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    public static String pathOfId(Context ctx, long id) {
        if (!isLocalId(id)) return null;
        for (String dir : getFolders(ctx)) {
            File d = new File(dir);
            File[] files;
            try {
                files = d.listFiles();
            } catch (Throwable t) {
                continue;
            }
            if (files == null) continue;
            for (File f : files) {
                if (f == null || !f.isFile() || !isAudio(f.getName())) continue;
                if (idForPath(f.getAbsolutePath()) == id) return f.getAbsolutePath();
            }
        }
        return null;
    }
}
