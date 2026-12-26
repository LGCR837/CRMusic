package com.crmusic.legacy;

import java.util.ArrayList;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import com.crmusic.legacy.util.ThemeManager;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.crmusic.legacy.adapter.MusicCardAdapter;
import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.api.NeteaseApi;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.CollectionStore;
import com.crmusic.legacy.util.ThemeColors;

public class AlbumDetailActivity extends BaseActivity {
    private long albumId;
    private String albumName;
    private String albumArtist;
    private String albumCover;
    private ImageView coverView;
    private TextView nameView;
    private TextView subView;
    private ImageView collectBtn;
    private ListView listView;
    private com.crmusic.legacy.util.MiniPlayerBar miniBar;
    private ProgressBar loadingBar;
    private TextView errorText;
    private MusicCardAdapter adapter;
    private ArrayList<Song> tracks;
    private final ArrayList<Song> allTracks = new ArrayList<Song>();
    private static final int PAGE_SIZE = 30;
    private View loadMoreFooter;
    private boolean pageLoading;
    private int albumTrackCount;
    private long albumArtistId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_album_detail);
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        albumId = getIntent().getLongExtra("album_id", 0);
        albumName = getIntent().getStringExtra("album_name");
        albumArtist = getIntent().getStringExtra("album_artist");
        albumCover = getIntent().getStringExtra("album_cover");

        coverView = (ImageView) findViewById(R.id.alb_detail_cover);
        nameView = (TextView) findViewById(R.id.alb_detail_name);
        subView = (TextView) findViewById(R.id.alb_detail_sub);
        collectBtn = (ImageView) findViewById(R.id.btn_collect_album);
        listView = (ListView) findViewById(R.id.alb_detail_list);
        loadingBar = (ProgressBar) findViewById(R.id.alb_detail_loading);
        errorText = (TextView) findViewById(R.id.alb_detail_error);
        com.crmusic.legacy.util.LoadingSpinner.apply(loadingBar);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });
        ((android.widget.ImageButton) findViewById(R.id.btn_back)).setColorFilter(
                new PorterDuffColorFilter(ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));

        tracks = new ArrayList<Song>();
        adapter = new MusicCardAdapter(this, tracks);
        loadMoreFooter = getLayoutInflater().inflate(R.layout.item_load_more, listView, false);
        loadMoreFooter.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { loadNextPage(); }
        });
        listView.addFooterView(loadMoreFooter, null, false);
        loadMoreFooter.setVisibility(View.GONE);
        android.view.ViewGroup.LayoutParams initLp = loadMoreFooter.getLayoutParams();
        if (initLp != null) initLp.height = 1;
        listView.setAdapter(adapter);
        miniBar = com.crmusic.legacy.util.MiniPlayerBar.install(this, listView);

        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= tracks.size()) return;
                Song song = adapter.getItem(position);
                if (song == null) return;
                playSong(song, position);
            }
        });
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= tracks.size()) return true;
                Song song = adapter.getItem(position);
                if (song == null) return true;
                com.crmusic.legacy.util.SongMenuHelper.showMenu(AlbumDetailActivity.this, song, null);
                return true;
            }
        });

        collectBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { toggleCollect(); }
        });

        if (albumName != null && albumName.length() > 0) nameView.setText(albumName);
        if (albumArtist != null && albumArtist.length() > 0) subView.setText(albumArtist);
        if (albumCover != null && albumCover.length() > 0) {
            com.crmusic.legacy.util.ImageLoader.getInstance(this).loadImage(albumCover, coverView);
        }
        updateCollectIcon();
        if (albumId <= 0) {
            errorText.setText(R.string.album_invalid_id);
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
                final NeteaseApi.AlbumResult r = ApiClient.fetchAlbumDetail(albumId);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        com.crmusic.legacy.util.LoadingSpinner.stopOn(loadingBar);
                        loadingBar.setVisibility(View.GONE);
                        if (r == null) {
                            errorText.setText(R.string.album_load_failed);
                            errorText.setVisibility(View.VISIBLE);
                            return;
                        }
                        if (r.name != null && r.name.length() > 0) {
                            albumName = r.name;
                            nameView.setText(r.name);
                        }
                        if (r.artist != null && r.artist.length() > 0) albumArtist = r.artist;
                        albumArtistId = r.artistId;
                        albumTrackCount = r.trackCount > 0 ? r.trackCount : r.tracks.size();
                        if (r.cover != null && r.cover.length() > 0) {
                            albumCover = r.cover;
                            com.crmusic.legacy.util.ImageLoader.getInstance(AlbumDetailActivity.this)
                                    .loadImage(r.cover, coverView);
                        }
                        subView.setText(buildSub(r.publishTime, albumTrackCount));

                        allTracks.clear();
                        allTracks.addAll(r.tracks);
                        tracks.clear();
                        tracks.addAll(allTracks.subList(0, Math.min(PAGE_SIZE, allTracks.size())));
                        adapter.notifyDataSetChanged();
                        listView.setVisibility(View.VISIBLE);
                        updateLoadMoreFooter();
                        updateCollectIcon();

                        if (CollectionStore.isCollected(AlbumDetailActivity.this,
                                CollectionStore.ALBUM, String.valueOf(albumId))) {
                            CollectionStore.Item it = new CollectionStore.Item();
                            it.id = String.valueOf(albumId);
                            it.name = albumName;
                            it.sub = albumArtist;
                            it.coverUrl = albumCover;
                            it.count = albumTrackCount;
                            it.extraId = albumArtistId;
                            CollectionStore.putMeta(AlbumDetailActivity.this, CollectionStore.ALBUM, it);
                        }

                        if (allTracks.size() == 0) {
                            listView.setVisibility(View.GONE);
                            com.crmusic.legacy.util.ListStatus.show(AlbumDetailActivity.this,
                                    R.drawable.ic_music, R.string.album_tracks_empty_hint);
                        }
                    }
                });
            }
        }).start();
    }

    private String buildSub(long publishTimeMs, int count) {
        StringBuilder sb = new StringBuilder();
        if (albumArtist != null && albumArtist.length() > 0) sb.append(albumArtist);
        String year = yearOf(publishTimeMs);
        if (year.length() > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(year);
        }
        if (count > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(count).append(" 首");
        }
        return sb.toString();
    }

    private static String yearOf(long ms) {
        if (ms <= 0) return "";
        try {
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.setTimeInMillis(ms);
            return String.valueOf(c.get(java.util.Calendar.YEAR));
        } catch (Throwable t) {
            return "";
        }
    }

    private void loadNextPage() {
        if (pageLoading || tracks.size() >= allTracks.size()) return;
        pageLoading = true;
        int from = tracks.size();
        int to = Math.min(from + PAGE_SIZE, allTracks.size());
        tracks.addAll(allTracks.subList(from, to));
        adapter.notifyDataSetChanged();
        pageLoading = false;
        updateLoadMoreFooter();
    }

    private void updateLoadMoreFooter() {
        if (loadMoreFooter == null) return;
        boolean show = tracks.size() < allTracks.size();
        android.view.ViewGroup.LayoutParams lp = loadMoreFooter.getLayoutParams();
        if (lp != null) lp.height = show ? android.view.ViewGroup.LayoutParams.WRAP_CONTENT : 1;
        loadMoreFooter.setVisibility(show ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void toggleCollect() {
        if (albumId <= 0) return;
        String id = String.valueOf(albumId);
        boolean nowCollected;
        if (CollectionStore.isCollected(this, CollectionStore.ALBUM, id)) {
            CollectionStore.uncollect(this, CollectionStore.ALBUM, id);
            nowCollected = false;
            Toast.makeText(this, R.string.album_uncollected, Toast.LENGTH_SHORT).show();
        } else {
            CollectionStore.Item item = new CollectionStore.Item();
            item.id = id;
            item.name = albumName != null ? albumName : "";
            item.sub = albumArtist != null ? albumArtist : "";
            item.coverUrl = albumCover != null ? albumCover : "";
            item.count = albumTrackCount;
            item.extraId = albumArtistId;
            CollectionStore.collect(this, CollectionStore.ALBUM, item);
            nowCollected = true;
            Toast.makeText(this, R.string.album_collected, Toast.LENGTH_SHORT).show();
        }
        com.crmusic.legacy.sync.SyncManager.onCollectionChanged(CollectionStore.ALBUM, id,
                nowCollected, System.currentTimeMillis(), albumName, albumArtist, albumCover,
                albumTrackCount, String.valueOf(albumArtistId));
        updateCollectIcon();
    }

    private void updateCollectIcon() {
        boolean collected = albumId > 0
                && CollectionStore.isCollected(this, CollectionStore.ALBUM, String.valueOf(albumId));
        collectBtn.setImageResource(collected ? R.drawable.heart_solid : R.drawable.heart);
        collectBtn.setColorFilter(new PorterDuffColorFilter(
                ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));
        collectBtn.setContentDescription(getString(collected ? R.string.album_uncollect : R.string.album_collect));
    }

    private void playSong(Song song, int index) {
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

        for (Song s : allTracks) {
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
}
