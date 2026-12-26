package com.crmusic.legacy.util;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import com.crmusic.legacy.PlayerActivity;
import com.crmusic.legacy.R;
import com.crmusic.legacy.api.NeteaseApi;
import com.crmusic.legacy.db.DatabaseHelper;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.player.MusicPlayerService;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Random;

public final class RoamEngine {

    private static final int RECENT_WINDOW = 24;

    private static final int RELAX_WINDOW = 5;
    private static final int BATCH_SIZE = 5;

    private static final int ARTIST_CAP = 2;

    private static final int TAIL_SIMI_MAX = 2;

    private static volatile boolean roaming;
    private static volatile long anchorSeed;
    private static volatile long session;
    private static volatile AnchorCache anchorCache;

    private static final Random rnd = new Random();

    private static final class AnchorCache {
        ArrayList<Song> simi;
        ArrayList<Song> albumTracks;
        ArrayList<Song> artistTop;
        HashSet<String> artistNames;
        boolean metaLoaded;
    }

    private static final class Cand {
        final Song song;
        final int score;
        final String source;

        Cand(Song song, int score, String source) {
            this.song = song;
            this.score = score;
            this.source = source;
        }
    }

    private RoamEngine() {
    }

    public static boolean isRoaming() {
        return roaming;
    }

    public static void stop() {
        roaming = false;
        session++;
        anchorCache = null;
    }

    public static void startFromMine(final Activity a) {
        if (a == null || a.isFinishing()) return;

        if (MusicPlayerService.hasPlayed()) {
            long id = MusicPlayerService.getCurrentSongId();
            if (id > 0) {
                Song cur = new Song();
                cur.setId(id);
                cur.setName(nz(MusicPlayerService.getCurrentSongName()));
                cur.setOwnerName(nz(MusicPlayerService.getCurrentSongArtist()));
                cur.setCoverUrl(nz(MusicPlayerService.getCurrentCoverUrl()));
                String url = MusicPlayerService.getCurrentPlayUrl();
                if (url != null && url.length() > 0) cur.setSongUrl(url);

                begin(id);
                ArrayList<Song> q = new ArrayList<Song>();
                q.add(cur);
                launch(a, q);
                ToastHelper.show(a, R.string.roam_started, Toast.LENGTH_SHORT);
                return;
            }
        }

        ToastHelper.show(a, R.string.roam_picking, Toast.LENGTH_SHORT);
        final Context app = a.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                Song seed = null;
                try {
                    ArrayList<Song> h = DatabaseHelper.getInstance(app).getHistory();
                    if (h != null && !h.isEmpty()) seed = firstPlayable(h);
                } catch (Throwable ignored) {
                }
                if (seed == null) {
                    try {
                        ArrayList<Song> f = FavoriteStore.songs(app);
                        if (f != null && !f.isEmpty()) {
                            ArrayList<Song> valid = new ArrayList<Song>();
                            for (int i = 0; i < f.size(); i++) {
                                if (f.get(i) != null && f.get(i).getId() > 0) valid.add(f.get(i));
                            }
                            if (!valid.isEmpty()) seed = valid.get(rnd.nextInt(valid.size()));
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (seed == null) {
                    ArrayList<Song> rec = NeteaseApi.recommendSongs();
                    if (rec != null && !rec.isEmpty()) seed = firstPlayable(rec);
                }
                if (seed == null) {
                    ToastHelper.show(app, R.string.roam_no_seed, Toast.LENGTH_SHORT);
                    return;
                }
                begin(seed.getId());
                ArrayList<Song> q = new ArrayList<Song>();
                q.add(seed);
                launch(a, q);
                ToastHelper.show(app, R.string.roam_started, Toast.LENGTH_SHORT);
            }
        }).start();
    }

    public static void startFromSong(final Activity a, final Song song) {
        if (a == null || a.isFinishing() || song == null || song.getId() <= 0) return;
        begin(song.getId());
        ArrayList<Song> q = new ArrayList<Song>();
        q.add(song);
        launch(a, q);
        ToastHelper.show(a, R.string.roam_started, Toast.LENGTH_SHORT);
    }

    public static ArrayList<Song> fetchNext(long tailSeed, Collection<Long> exclude) {
        if (!roaming) return null;
        final long mySession = session;
        final long anchor = anchorSeed;
        if (anchor <= 0) return null;

        AnchorCache cache = ensureAnchorCache(anchor, mySession);
        if (mySession != session || !roaming) return null;

        HashSet<Long> recent = tailWindow(exclude, RECENT_WINDOW);
        HashSet<Long> relaxSeen = tailWindow(exclude, RELAX_WINDOW);

        LinkedHashMap<Long, Cand> strict = new LinkedHashMap<Long, Cand>();
        LinkedHashMap<Long, Cand> relaxed = new LinkedHashMap<Long, Cand>();

        collect(strict, relaxed, cache.simi, 95, 2, "simi",
                cache.artistNames, anchor, recent, relaxSeen, 0);
        collect(strict, relaxed, cache.albumTracks, 90, 1, "album",
                cache.artistNames, anchor, recent, relaxSeen, 0);
        collect(strict, relaxed, cache.artistTop, 75, 1, "artist",
                cache.artistNames, anchor, recent, relaxSeen, 0);

        ArrayList<Song> out = new ArrayList<Song>();
        HashSet<Long> pickedIds = new HashSet<Long>();
        pick(strict, out, pickedIds, BATCH_SIZE, ARTIST_CAP);
        if (out.size() < BATCH_SIZE) pick(relaxed, out, pickedIds, BATCH_SIZE, ARTIST_CAP);

        if (out.size() < BATCH_SIZE) {
            pick(strict, out, pickedIds, BATCH_SIZE, 0);
            if (out.size() < BATCH_SIZE) pick(relaxed, out, pickedIds, BATCH_SIZE, 0);
        }

        if (out.size() < BATCH_SIZE && tailSeed > 0 && tailSeed != anchor
                && mySession == session && roaming) {
            ArrayList<Song> tailSimi = NeteaseApi.simiSong(tailSeed);
            if (tailSimi != null && mySession == session && roaming) {
                LinkedHashMap<Long, Cand> tStrict = new LinkedHashMap<Long, Cand>();
                LinkedHashMap<Long, Cand> tRelaxed = new LinkedHashMap<Long, Cand>();
                collect(tStrict, tRelaxed, tailSimi, 60, 2, "tail",
                        cache.artistNames, anchor, recent, relaxSeen, TAIL_SIMI_MAX);
                pick(tStrict, out, pickedIds, BATCH_SIZE, ARTIST_CAP);
                if (out.size() < BATCH_SIZE) pick(tRelaxed, out, pickedIds, BATCH_SIZE, ARTIST_CAP);
                if (out.size() < BATCH_SIZE) {
                    pick(tStrict, out, pickedIds, BATCH_SIZE, 0);
                    if (out.size() < BATCH_SIZE) pick(tRelaxed, out, pickedIds, BATCH_SIZE, 0);
                }
            }
        }
        if (mySession != session || !roaming) return null;

        spreadArtists(out);
        return out;
    }

    private static void begin(long seed) {
        session++;
        anchorSeed = seed;
        roaming = true;
        anchorCache = null;
    }

    private static AnchorCache ensureAnchorCache(long anchor, long mySession) {
        AnchorCache cached = anchorCache;
        if (cached != null) return cached;

        AnchorCache c = new AnchorCache();
        c.artistNames = new HashSet<String>();

        NeteaseApi.SongAnchorMeta meta = NeteaseApi.songAnchorMeta(anchor);
        if (mySession != session || !roaming) return c;
        if (meta != null) {
            c.metaLoaded = true;
            for (int i = 0; i < meta.artists.size(); i++) {
                NeteaseApi.ArtistRef ref = meta.artists.get(i);
                String nm = normName(ref.name);
                if (nm.length() > 0) c.artistNames.add(nm);
            }

            LinkedHashMap<Long, Song> top = new LinkedHashMap<Long, Song>();
            int maxArtists = Math.min(2, meta.artists.size());
            for (int i = 0; i < maxArtists; i++) {
                if (mySession != session || !roaming) return c;
                ArrayList<Song> ts = NeteaseApi.artistTopSongs(meta.artists.get(i).id);
                if (ts == null) continue;
                for (int j = 0; j < ts.size(); j++) {
                    Song s = ts.get(j);
                    if (s == null || s.getId() <= 0) continue;
                    Long key = Long.valueOf(s.getId());
                    if (!top.containsKey(key)) top.put(key, s);
                }
            }
            c.artistTop = new ArrayList<Song>(top.values());

            if (meta.albumId > 0 && mySession == session && roaming) {
                NeteaseApi.AlbumResult al = NeteaseApi.albumDetail(meta.albumId);
                if (al != null && al.tracks != null) {
                    ArrayList<Song> tr = new ArrayList<Song>();
                    for (int i = 0; i < al.tracks.size(); i++) {
                        Song s = al.tracks.get(i);
                        if (s == null || s.getId() <= 0 || s.getId() == anchor) continue;
                        tr.add(s);
                    }
                    c.albumTracks = tr;
                }
            }
        }
        if (mySession == session && roaming) {
            c.simi = NeteaseApi.simiSong(anchor);
        }
        if (c.metaLoaded && mySession == session && roaming) {
            anchorCache = c;
        }
        return c;
    }

    private static void collect(LinkedHashMap<Long, Cand> strict,
                                LinkedHashMap<Long, Cand> relaxed,
                                ArrayList<Song> src, int baseScore, int stepPenalty,
                                String source, HashSet<String> anchorArtists, long anchorId,
                                HashSet<Long> recent, HashSet<Long> relaxSeen, int maxCount) {
        if (src == null) return;
        for (int i = 0; i < src.size(); i++) {
            if (maxCount > 0 && i >= maxCount) break;
            Song s = src.get(i);
            if (s == null || s.getId() <= 0 || s.getId() == anchorId) continue;
            Long key = Long.valueOf(s.getId());
            if (strict.containsKey(key) || relaxed.containsKey(key)) continue;
            int score = baseScore - i * stepPenalty;
            if (matchesAnchorArtist(s, anchorArtists)) score += 10;
            if (recent.contains(key)) {
                if (relaxSeen.contains(key)) continue;
                relaxed.put(key, new Cand(s, score, source));
            } else {
                strict.put(key, new Cand(s, score, source));
            }
        }
    }

    private static void pick(LinkedHashMap<Long, Cand> pool, ArrayList<Song> out,
                             HashSet<Long> pickedIds, int max, int artistCap) {
        if (pool.isEmpty() || out.size() >= max) return;
        ArrayList<Cand> list = new ArrayList<Cand>(pool.values());
        Collections.sort(list, new Comparator<Cand>() {
            @Override
            public int compare(Cand a, Cand b) {
                return b.score - a.score;
            }
        });
        for (int i = 0; i < list.size() && out.size() < max; i++) {
            Cand c = list.get(i);
            Long id = Long.valueOf(c.song.getId());
            if (pickedIds.contains(id)) continue;
            if (artistCap > 0) {
                String ak = artistKey(c.song);
                int cnt = 0;
                for (int j = 0; j < out.size(); j++) {
                    if (ak.equals(artistKey(out.get(j)))) cnt++;
                }
                if (cnt >= artistCap) continue;
            }
            out.add(c.song);
            pickedIds.add(id);
        }
    }

    private static HashSet<Long> tailWindow(Collection<Long> exclude, int n) {
        HashSet<Long> out = new HashSet<Long>();
        if (exclude == null || n <= 0) return out;
        ArrayList<Long> list = new ArrayList<Long>(exclude);
        int start = Math.max(0, list.size() - n);
        for (int i = start; i < list.size(); i++) {
            Long id = list.get(i);
            if (id != null) out.add(id);
        }
        return out;
    }

    private static boolean matchesAnchorArtist(Song s, HashSet<String> anchorArtists) {
        if (anchorArtists == null || anchorArtists.isEmpty()) return false;
        String own = normName(s.getOwnerName());
        if (own.length() == 0) return false;
        for (String a : anchorArtists) {
            if (a.length() > 0 && own.indexOf(a) >= 0) return true;
        }
        return false;
    }

    private static String artistKey(Song s) {
        return normName(s == null ? null : s.getOwnerName());
    }

    private static String normName(String s) {
        return s == null ? "" : s.trim().toLowerCase();
    }

    private static void launch(final Activity a, final ArrayList<Song> queue) {
        if (queue == null || queue.isEmpty()) return;
        final long[] ids = new long[queue.size()];
        ArrayList<String> names = new ArrayList<String>();
        ArrayList<String> artists = new ArrayList<String>();
        ArrayList<String> covers = new ArrayList<String>();
        ArrayList<String> urls = new ArrayList<String>();
        for (int i = 0; i < queue.size(); i++) {
            Song s = queue.get(i);
            ids[i] = s.getId();
            names.add(nz(s.getName()));
            artists.add(nz(s.getOwnerName()));
            covers.add(nz(s.getCoverUrl()));
            urls.add(s.getPlayUrl());
        }

        final Intent it = new Intent(a, PlayerActivity.class);
        it.putExtra("song_id", ids[0]);
        it.putExtra("song_name", names.get(0));
        it.putExtra("song_artist", artists.get(0));
        it.putExtra("cover_url", covers.get(0));
        it.putExtra("play_url", urls.get(0));
        it.putExtra("song_ids", ids);
        it.putStringArrayListExtra("song_names", names);
        it.putStringArrayListExtra("song_artists", artists);
        it.putStringArrayListExtra("cover_urls", covers);
        it.putStringArrayListExtra("play_urls", urls);
        it.putExtra("current_index", 0);
        it.putExtra("auto_play", true);

        it.putExtra("roam", true);

        if (a.isFinishing()) return;
        a.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    a.startActivity(it);
                } catch (Throwable t) {
                    android.util.Log.w("CRMusic", "roam launch failed: " + t);
                }
            }
        });
    }

    private static void spreadArtists(ArrayList<Song> list) {
        for (int i = 1; i < list.size(); i++) {
            String prev = nz(list.get(i - 1).getOwnerName());
            if (!prev.equals(nz(list.get(i).getOwnerName()))) continue;
            for (int j = i + 1; j < list.size(); j++) {
                if (!prev.equals(nz(list.get(j).getOwnerName()))) {
                    Song tmp = list.get(i);
                    list.set(i, list.get(j));
                    list.set(j, tmp);
                    break;
                }
            }
        }
    }

    private static Song firstPlayable(ArrayList<Song> list) {
        for (int i = 0; i < list.size(); i++) {
            Song s = list.get(i);
            if (s != null && s.getId() > 0) return s;
        }
        return null;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
