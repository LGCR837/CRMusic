package com.crmusic.legacy;

import java.util.ArrayList;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import com.crmusic.legacy.util.ThemeManager;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.api.NeteaseApi;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.CollectionStore;
import com.crmusic.legacy.util.ImageLoader;
import com.crmusic.legacy.util.ThemeColors;

public class ArtistDetailActivity extends BaseActivity {
    private static final int DEFAULT_SONGS = 5;
    private static final int DEFAULT_ALBUMS = 6;
    private static final int FETCH_ALBUMS = 20;

    private long artistId;
    private String artistName;
    private String artistCover;

    private ListView listView;
    private ProgressBar loadingBar;
    private TextView errorText;
    private TextView titleView;
    private com.crmusic.legacy.util.MiniPlayerBar miniBar;

    private ImageView headerCover;
    private ImageView collectBtn;
    private TextView headerName;
    private TextView headerAlias;
    private TextView headerMeta;

    private NeteaseApi.ArtistResult data;
    private final ArrayList<Row> rows = new ArrayList<Row>();
    private RowAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_artist_detail);
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        artistId = getIntent().getLongExtra("artist_id", 0);
        artistName = getIntent().getStringExtra("artist_name");
        artistCover = getIntent().getStringExtra("artist_cover");

        listView = (ListView) findViewById(R.id.artist_sections);
        loadingBar = (ProgressBar) findViewById(R.id.art_loading);
        errorText = (TextView) findViewById(R.id.art_error);
        titleView = (TextView) findViewById(R.id.art_title);
        com.crmusic.legacy.util.LoadingSpinner.apply(loadingBar);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });
        ((android.widget.ImageButton) findViewById(R.id.btn_back)).setColorFilter(
                new PorterDuffColorFilter(ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));

        LayoutInflater inflater = getLayoutInflater();
        View header = inflater.inflate(R.layout.item_artist_header, listView, false);
        com.crmusic.legacy.util.ThemeDrawables.applyTree(header);
        headerCover = (ImageView) header.findViewById(R.id.art_header_cover);
        headerName = (TextView) header.findViewById(R.id.art_header_name);
        headerAlias = (TextView) header.findViewById(R.id.art_header_alias);
        headerMeta = (TextView) header.findViewById(R.id.art_header_meta);
        collectBtn = (ImageView) header.findViewById(R.id.art_header_collect);
        if (headerCover instanceof com.crmusic.legacy.widget.RoundedImageView) {
            ((com.crmusic.legacy.widget.RoundedImageView) headerCover).setCircle(true);
        }
        listView.addHeaderView(header, null, false);

        adapter = new RowAdapter();
        listView.setAdapter(adapter);
        miniBar = com.crmusic.legacy.util.MiniPlayerBar.install(this, listView);

        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                int index = position - listView.getHeaderViewsCount();
                if (index < 0 || index >= rows.size()) return;
                Row r = rows.get(index);
                if (r.type == Row.SONG) {
                    playFromTop(r.index);
                } else if (r.type == Row.ALBUM) {
                    openAlbum(r.album);
                } else if (r.type == Row.MORE) {

                    if (r.moreKind == 1) openAllSongs();
                    else openAllAlbums();
                }
            }
        });

        collectBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { toggleCollect(); }
        });

        if (artistName != null && artistName.length() > 0) {
            titleView.setText(artistName);
            headerName.setText(artistName);
        }
        if (artistCover != null && artistCover.length() > 0) {
            ImageLoader.getInstance(this).loadImage(artistCover, headerCover);
        }
        updateCollectIcon();

        if (artistId <= 0) {
            errorText.setText(R.string.artist_invalid_id);
            errorText.setVisibility(View.VISIBLE);
            return;
        }
        loadDetail();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeManager.refreshIfChanged(this);
        if (miniBar != null) miniBar.onResume();
        updateCollectIcon();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (miniBar != null) miniBar.onPause();
    }

    private void loadDetail() {
        loadingBar.setVisibility(View.VISIBLE);
        com.crmusic.legacy.util.LoadingSpinner.startOn(loadingBar);
        errorText.setVisibility(View.GONE);

        new Thread(new Runnable() {
            @Override
            public void run() {
                final NeteaseApi.ArtistResult r = ApiClient.fetchArtistDetail(artistId, FETCH_ALBUMS);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        com.crmusic.legacy.util.LoadingSpinner.stopOn(loadingBar);
                        loadingBar.setVisibility(View.GONE);
                        if (r == null) {
                            errorText.setText(R.string.artist_load_failed);
                            errorText.setVisibility(View.VISIBLE);
                            return;
                        }
                        data = r;
                        applyHeader();
                        rebuildRows();
                        listView.setVisibility(View.VISIBLE);
                        if (rows.size() == 0) {
                            listView.setVisibility(View.GONE);
                            com.crmusic.legacy.util.ListStatus.show(ArtistDetailActivity.this,
                                    R.drawable.ic_music, R.string.artist_empty_hint);
                        }
                    }
                });
            }
        }).start();
    }

    private void applyHeader() {
        if (data == null) return;
        if (data.name != null && data.name.length() > 0) {
            artistName = data.name;
            headerName.setText(data.name);
            titleView.setText(data.name);
        }
        if (data.cover != null && data.cover.length() > 0) {
            artistCover = data.cover;
            ImageLoader.getInstance(this).loadImage(data.cover, headerCover);
        }
        headerAlias.setText(data.alias != null ? data.alias : "");
        headerAlias.setVisibility(data.alias != null && data.alias.length() > 0 ? View.VISIBLE : View.GONE);

        StringBuilder sb = new StringBuilder();
        if (data.albumSize > 0) sb.append(data.albumSize).append(" 张专辑");
        if (data.musicSize > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(data.musicSize).append(" 首歌");
        }
        headerMeta.setText(sb.toString());

        if (CollectionStore.isCollected(this, CollectionStore.ARTIST, String.valueOf(artistId))) {
            CollectionStore.Item it = new CollectionStore.Item();
            it.id = String.valueOf(artistId);
            it.name = artistName;
            it.sub = data.alias;
            it.coverUrl = artistCover;
            it.count = data.albumSize;
            CollectionStore.putMeta(this, CollectionStore.ARTIST, it);
        }
    }

    private void rebuildRows() {
        rows.clear();
        if (data != null) {
            if (data.topSongs.size() > 0) {
                rows.add(Row.section(getString(R.string.artist_hot_songs)));
                int limit = Math.min(DEFAULT_SONGS, data.topSongs.size());
                for (int i = 0; i < limit; i++) {
                    rows.add(Row.song(data.topSongs.get(i), i));
                }
                if (data.topSongs.size() > DEFAULT_SONGS) {
                    rows.add(Row.more(getString(R.string.action_see_all), 1));
                }
            }
            if (data.albums.size() > 0) {
                rows.add(Row.section(getString(R.string.artist_albums)));
                int limit = Math.min(DEFAULT_ALBUMS, data.albums.size());
                for (int i = 0; i < limit; i++) {
                    rows.add(Row.album(data.albums.get(i)));
                }
                if (data.albums.size() > DEFAULT_ALBUMS) {
                    rows.add(Row.more(getString(R.string.action_see_all), 2));
                }
            }
            if (data.briefDesc != null && data.briefDesc.trim().length() > 0) {
                rows.add(Row.section(getString(R.string.artist_intro)));
                rows.add(Row.desc(data.briefDesc.trim()));
            }
        }
        adapter.notifyDataSetChanged();
    }

    private void playFromTop(int index) {
        if (data == null || data.topSongs.size() == 0) return;
        if (index < 0 || index >= data.topSongs.size()) index = 0;
        playQueue(data.topSongs, index);
    }

    private void playQueue(ArrayList<Song> queue, int index) {
        Song song = queue.get(index);
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("song_id", song.getId());
        intent.putExtra("song_name", song.getName());
        intent.putExtra("song_artist", song.getOwnerName());
        intent.putExtra("cover_url", song.getCoverUrl());
        intent.putExtra("play_url", song.getPlayUrl());

        ArrayList<Long> songIds = new ArrayList<Long>();
        ArrayList<String> songNames = new ArrayList<String>();
        ArrayList<String> songArtists = new ArrayList<String>();
        ArrayList<String> coverUrls = new ArrayList<String>();
        ArrayList<String> playUrls = new ArrayList<String>();
        for (Song s : queue) {
            songIds.add(s.getId());
            songNames.add(s.getName());
            songArtists.add(s.getOwnerName());
            coverUrls.add(s.getCoverUrl());
            playUrls.add(s.getPlayUrl());
        }
        long[] songIdArr = new long[songIds.size()];
        for (int i = 0; i < songIdArr.length; i++) songIdArr[i] = songIds.get(i);
        intent.putExtra("song_ids", songIdArr);
        intent.putStringArrayListExtra("song_names", songNames);
        intent.putStringArrayListExtra("song_artists", songArtists);
        intent.putStringArrayListExtra("cover_urls", coverUrls);
        intent.putStringArrayListExtra("play_urls", playUrls);
        intent.putExtra("current_index", index);
        intent.putExtra("auto_play", true);
        startActivity(intent);
    }

    private void openAllSongs() {
        if (artistId <= 0) return;
        Intent it = new Intent(this, ArtistSongsActivity.class);
        it.putExtra("artist_id", artistId);
        it.putExtra("artist_name", artistName);
        startActivity(it);
    }

    private void openAllAlbums() {
        if (artistId <= 0) return;
        Intent it = new Intent(this, ArtistAlbumsActivity.class);
        it.putExtra("artist_id", artistId);
        it.putExtra("artist_name", artistName);
        startActivity(it);
    }

    private void openAlbum(ApiClient.PlaylistItem album) {
        if (album == null || album.id == null || album.id.length() == 0) return;
        long id = 0;
        try {
            id = Long.parseLong(album.id);
        } catch (Throwable ignored) {
        }
        if (id <= 0) return;
        Intent it = new Intent(this, AlbumDetailActivity.class);
        it.putExtra("album_id", id);
        it.putExtra("album_name", album.name);
        it.putExtra("album_artist", artistName);
        it.putExtra("album_cover", album.coverUrl);
        startActivity(it);
    }

    private void toggleCollect() {
        if (artistId <= 0) return;
        String id = String.valueOf(artistId);
        boolean nowCollected;
        String alias = data != null && data.alias != null ? data.alias : "";
        int albumSize = data != null ? data.albumSize : 0;
        if (CollectionStore.isCollected(this, CollectionStore.ARTIST, id)) {
            CollectionStore.uncollect(this, CollectionStore.ARTIST, id);
            nowCollected = false;
            Toast.makeText(this, R.string.artist_uncollected, Toast.LENGTH_SHORT).show();
        } else {
            CollectionStore.Item item = new CollectionStore.Item();
            item.id = id;
            item.name = artistName != null ? artistName : "";
            item.sub = alias;
            item.coverUrl = artistCover != null ? artistCover : "";
            item.count = albumSize;
            CollectionStore.collect(this, CollectionStore.ARTIST, item);
            nowCollected = true;
            Toast.makeText(this, R.string.artist_collected, Toast.LENGTH_SHORT).show();
        }
        com.crmusic.legacy.sync.SyncManager.onCollectionChanged(CollectionStore.ARTIST, id,
                nowCollected, System.currentTimeMillis(), artistName, alias, artistCover,
                albumSize, "");
        updateCollectIcon();
    }

    private void updateCollectIcon() {
        boolean collected = artistId > 0
                && CollectionStore.isCollected(this, CollectionStore.ARTIST, String.valueOf(artistId));
        collectBtn.setImageResource(collected ? R.drawable.heart_solid : R.drawable.heart);
        collectBtn.setColorFilter(new PorterDuffColorFilter(
                ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));
        collectBtn.setContentDescription(getString(collected ? R.string.artist_uncollect : R.string.artist_collect));
    }

    private static class Row {
        static final int SECTION = 0;
        static final int SONG = 1;
        static final int ALBUM = 2;
        static final int MORE = 3;
        static final int DESC = 4;

        int type;
        String text;
        Song song;
        int index;
        ApiClient.PlaylistItem album;
        int moreKind;

        static Row section(String t) {
            Row r = new Row();
            r.type = SECTION;
            r.text = t;
            return r;
        }

        static Row song(Song s, int idx) {
            Row r = new Row();
            r.type = SONG;
            r.song = s;
            r.index = idx;
            return r;
        }

        static Row album(ApiClient.PlaylistItem p) {
            Row r = new Row();
            r.type = ALBUM;
            r.album = p;
            return r;
        }

        static Row more(String t, int kind) {
            Row r = new Row();
            r.type = MORE;
            r.text = t;
            r.moreKind = kind;
            return r;
        }

        static Row desc(String t) {
            Row r = new Row();
            r.type = DESC;
            r.text = t;
            return r;
        }
    }

    private class RowAdapter extends BaseAdapter {
        private final LayoutInflater inflater = LayoutInflater.from(ArtistDetailActivity.this);
        private final ImageLoader imageLoader = ImageLoader.getInstance(ArtistDetailActivity.this);

        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public Row getItem(int position) {
            return rows.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 5;
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).type;
        }

        @Override
        public boolean isEnabled(int position) {

            int t = rows.get(position).type;
            return t != Row.SECTION && t != Row.DESC;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Row row = rows.get(position);
            View v = convertView;
            if (v == null) {
                switch (row.type) {
                    case Row.SECTION:
                        v = inflater.inflate(R.layout.item_section_title, parent, false);
                        break;
                    case Row.SONG:
                        v = inflater.inflate(R.layout.item_artist_song, parent, false);
                        break;
                    case Row.ALBUM:
                        v = inflater.inflate(R.layout.item_artist_album, parent, false);
                        break;
                    case Row.MORE:
                        v = inflater.inflate(R.layout.item_action_more, parent, false);
                        break;
                    default:
                        v = inflater.inflate(R.layout.item_artist_desc, parent, false);
                        break;
                }
                com.crmusic.legacy.util.ThemeDrawables.applyTree(v);
            }

            if (row.type == Row.SECTION) {
                ((TextView) v).setText(row.text);
            } else if (row.type == Row.SONG) {
                ImageView cover = (ImageView) v.findViewById(R.id.row_cover);
                TextView title = (TextView) v.findViewById(R.id.row_title);
                TextView sub = (TextView) v.findViewById(R.id.row_sub);
                title.setText(row.song.getName());
                sub.setText(row.song.getOwnerName());
                ImageLoader.clearImage(cover);
                if (row.song.getCoverUrl() != null && row.song.getCoverUrl().length() > 0) {
                    imageLoader.loadImage(row.song.getCoverUrl(), cover);
                }
            } else if (row.type == Row.ALBUM) {
                ImageView cover = (ImageView) v.findViewById(R.id.album_row_cover);
                TextView name = (TextView) v.findViewById(R.id.album_row_name);
                TextView sub = (TextView) v.findViewById(R.id.album_row_sub);
                name.setText(row.album.name);
                sub.setText(albumSub(row.album));
                ImageLoader.clearImage(cover);
                if (row.album.coverUrl != null && row.album.coverUrl.length() > 0) {
                    imageLoader.loadImage(row.album.coverUrl, cover);
                }
            } else if (row.type == Row.MORE) {
                ((TextView) v).setText(row.text);
            } else {
                ((TextView) v).setText(row.text);
            }
            return v;
        }
    }

    private String albumSub(ApiClient.PlaylistItem album) {
        StringBuilder sb = new StringBuilder();
        String year = yearOf(album.creator);
        if (year.length() > 0) sb.append(year);
        if (album.trackCount > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(album.trackCount).append(" 首");
        }
        return sb.toString();
    }

    private static String yearOf(String ms) {
        try {
            long t = Long.parseLong(ms);
            if (t <= 0) return "";
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.setTimeInMillis(t);
            return String.valueOf(c.get(java.util.Calendar.YEAR));
        } catch (Throwable e) {
            return "";
        }
    }
}
