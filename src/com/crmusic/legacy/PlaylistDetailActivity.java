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
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.PlaylistStore;
import com.crmusic.legacy.util.ThemeColors;

public class PlaylistDetailActivity extends BaseActivity {
    private String playlistId;
    private String playlistName;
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
    private int playlistTrackCount;
    private boolean detailLoaded;
    private String plCoverUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_playlist_detail);
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        playlistId = getIntent().getStringExtra("playlist_id");
        playlistName = getIntent().getStringExtra("playlist_name");
        detailLoaded = false;

        coverView = (ImageView) findViewById(R.id.pl_detail_cover);
        nameView = (TextView) findViewById(R.id.pl_detail_name);
        subView = (TextView) findViewById(R.id.pl_detail_sub);
        collectBtn = (ImageView) findViewById(R.id.btn_collect_playlist);
        listView = (ListView) findViewById(R.id.pl_detail_list);
        loadingBar = (ProgressBar) findViewById(R.id.pl_detail_loading);
        errorText = (TextView) findViewById(R.id.pl_detail_error);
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
                com.crmusic.legacy.util.SongMenuHelper.showMenu(PlaylistDetailActivity.this, song, null);
                return true;
            }
        });

        collectBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { toggleCollect(); }
        });

        if (playlistName != null && playlistName.length() > 0) {
            nameView.setText(playlistName);
        }
        updateCollectText();
        loadDetail();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeManager.refreshIfChanged(this);
        if (miniBar != null) miniBar.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (miniBar != null) miniBar.onPause();
    }

    private void loadDetail() {
        if (playlistId == null || playlistId.length() == 0) {
            errorText.setText("歌单 id 无效");
            errorText.setVisibility(View.VISIBLE);
            return;
        }
        loadingBar.setVisibility(View.VISIBLE);
        com.crmusic.legacy.util.LoadingSpinner.startOn(loadingBar);
        errorText.setVisibility(View.GONE);

        new Thread(new Runnable() {
            @Override
            public void run() {
                final String[] meta = new String[4];
                final ArrayList<Song> result = ApiClient.fetchPlaylistDetail(playlistId, meta);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        com.crmusic.legacy.util.LoadingSpinner.stopOn(loadingBar);
                        loadingBar.setVisibility(View.GONE);
                        if (result == null) {
                            errorText.setText("歌单加载失败, 请稍后重试");
                            errorText.setVisibility(View.VISIBLE);
                            return;
                        }
                        detailLoaded = true;
                        allTracks.clear();
                        allTracks.addAll(result);

                        tracks.clear();
                        tracks.addAll(allTracks.subList(0, Math.min(PAGE_SIZE, allTracks.size())));
                        adapter.notifyDataSetChanged();
                        listView.setVisibility(View.VISIBLE);

                        if (meta[0] != null && meta[0].length() > 0) nameView.setText(meta[0]);
                        String creator = meta[1] != null ? meta[1] : "";
                        int realCount = 0;
                        try { realCount = Integer.parseInt(meta[3] != null ? meta[3] : "0"); } catch (Throwable ignored) {}
                        if (realCount <= 0) realCount = allTracks.size();
                        playlistTrackCount = realCount;

                        subView.setText((creator.length() > 0 ? creator + " - " : "")
                                + realCount + " 首");
                        if (meta[2] != null && meta[2].length() > 0) {
                            plCoverUrl = meta[2];
                            com.crmusic.legacy.util.ImageLoader.getInstance(PlaylistDetailActivity.this)
                                    .loadImage(meta[2], coverView);
                        }
                        if (meta[0] != null && meta[0].length() > 0) {
                            playlistName = meta[0];

                            PlaylistStore.putMeta(PlaylistDetailActivity.this, playlistId,
                                    meta[0], creator, meta[2], realCount);
                        }
                        updateCollectText();
                        updateLoadMoreFooter();
                        if (allTracks.size() == 0) {
                            listView.setVisibility(View.GONE);
                            if (realCount > 0) {
                                errorText.setText(R.string.playlist_tracks_unavailable_hint);
                                errorText.setVisibility(View.VISIBLE);
                            } else {
                                com.crmusic.legacy.util.ListStatus.show(PlaylistDetailActivity.this,
                                        R.drawable.ic_playlist, R.string.playlist_tracks_empty_hint);
                            }
                        }
                    }
                });
            }
        }).start();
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
        if (playlistId == null || playlistId.length() == 0) return;
        if (PlaylistStore.isCollected(this, playlistId)) {
            PlaylistStore.uncollect(this, playlistId);
            com.crmusic.legacy.sync.SyncManager.onPlaylistChanged(playlistId, false,
                    System.currentTimeMillis(), playlistName, plCoverUrl);
            Toast.makeText(this, R.string.playlist_uncollected, Toast.LENGTH_SHORT).show();
        } else {
            String creator = subView.getText().toString();

            int cnt = playlistTrackCount > 0 ? playlistTrackCount : allTracks.size();
            PlaylistStore.collect(this, playlistId,
                    playlistName != null ? playlistName : "",
                    creator, plCoverUrl, cnt);
            com.crmusic.legacy.sync.SyncManager.onPlaylistChanged(playlistId, true,
                    System.currentTimeMillis(), playlistName, plCoverUrl);
            Toast.makeText(this, R.string.playlist_collected, Toast.LENGTH_SHORT).show();
        }
        updateCollectText();
    }

    private void updateCollectText() {
        boolean collected = PlaylistStore.isCollected(this, playlistId);

        collectBtn.setImageResource(collected ? R.drawable.heart_solid : R.drawable.heart);
        collectBtn.setColorFilter(new PorterDuffColorFilter(
                ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));
        collectBtn.setContentDescription(collected ? "取消收藏歌单" : "收藏歌单");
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
