package com.crmusic.legacy;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.api.NeteaseApi;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.ImageLoader;

import java.util.ArrayList;

public class ArtistSongsActivity extends BaseActivity {

    private long artistId;
    private String artistName;

    private ListView listView;
    private ProgressBar loadingBar;
    private TextView errorText;
    private TextView titleView;

    private final ArrayList<Song> songs = new ArrayList<Song>();
    private SongAdapter adapter;
    private com.crmusic.legacy.util.MiniPlayerBar miniBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.crmusic.legacy.util.ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_artist_more);
        com.crmusic.legacy.util.OrientationHelper.apply(this);
        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        artistId = getIntent().getLongExtra("artist_id", 0);
        artistName = getIntent().getStringExtra("artist_name");

        listView = (ListView) findViewById(R.id.more_list);
        loadingBar = (ProgressBar) findViewById(R.id.more_loading);
        errorText = (TextView) findViewById(R.id.more_error);
        titleView = (TextView) findViewById(R.id.more_title);
        com.crmusic.legacy.util.LoadingSpinner.apply(loadingBar);

        titleView.setText(getString(R.string.artist_hot_songs)
                + (artistName != null && artistName.length() > 0 ? " · " + artistName : ""));

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });
        ((android.widget.ImageButton) findViewById(R.id.btn_back)).setColorFilter(
                new android.graphics.PorterDuffColorFilter(
                        com.crmusic.legacy.util.ThemeColors.get(this, R.attr.accent),
                        android.graphics.PorterDuff.Mode.SRC_IN));

        adapter = new SongAdapter();
        listView.setAdapter(adapter);
        miniBar = com.crmusic.legacy.util.MiniPlayerBar.install(this, listView);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                playFrom(position);
            }
        });

        if (artistId <= 0) {
            errorText.setText(R.string.artist_invalid_id);
            errorText.setVisibility(View.VISIBLE);
            return;
        }
        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        com.crmusic.legacy.util.ThemeManager.refreshIfChanged(this);
        if (miniBar != null) miniBar.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (miniBar != null) miniBar.onPause();
    }

    private void load() {
        loadingBar.setVisibility(View.VISIBLE);
        com.crmusic.legacy.util.LoadingSpinner.startOn(loadingBar);
        errorText.setVisibility(View.GONE);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ArrayList<Song> res = NeteaseApi.artistTopSongs(artistId);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        com.crmusic.legacy.util.LoadingSpinner.stopOn(loadingBar);
                        loadingBar.setVisibility(View.GONE);
                        if (res == null) {
                            errorText.setText(R.string.artist_load_failed);
                            errorText.setVisibility(View.VISIBLE);
                            return;
                        }
                        songs.clear();
                        songs.addAll(res);
                        adapter.notifyDataSetChanged();
                        if (songs.size() == 0) {
                            com.crmusic.legacy.util.ListStatus.show(ArtistSongsActivity.this,
                                    R.drawable.ic_music, R.string.artist_empty_hint);
                            return;
                        }
                        listView.setVisibility(View.VISIBLE);
                    }
                });
            }
        }).start();
    }

    private void playFrom(int index) {
        if (songs.size() == 0) return;
        if (index < 0 || index >= songs.size()) index = 0;
        Song cur = songs.get(index);
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("song_id", cur.getId());
        intent.putExtra("song_name", cur.getName());
        intent.putExtra("song_artist", cur.getOwnerName());
        intent.putExtra("cover_url", cur.getCoverUrl());
        intent.putExtra("play_url", cur.getPlayUrl());

        ArrayList<Long> songIds = new ArrayList<Long>();
        ArrayList<String> songNames = new ArrayList<String>();
        ArrayList<String> songArtists = new ArrayList<String>();
        ArrayList<String> coverUrls = new ArrayList<String>();
        ArrayList<String> playUrls = new ArrayList<String>();
        for (Song s : songs) {
            songIds.add(s.getId());
            songNames.add(s.getName());
            songArtists.add(s.getOwnerName());
            coverUrls.add(s.getCoverUrl());
            playUrls.add(s.getPlayUrl());
        }
        long[] ids = new long[songIds.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = songIds.get(i);
        intent.putExtra("song_ids", ids);
        intent.putStringArrayListExtra("song_names", songNames);
        intent.putStringArrayListExtra("song_artists", songArtists);
        intent.putStringArrayListExtra("cover_urls", coverUrls);
        intent.putStringArrayListExtra("play_urls", playUrls);
        intent.putExtra("current_index", index);
        intent.putExtra("auto_play", true);
        startActivity(intent);
    }

    private class SongAdapter extends BaseAdapter {
        private final LayoutInflater inflater = LayoutInflater.from(ArtistSongsActivity.this);
        private final ImageLoader imageLoader = ImageLoader.getInstance(ArtistSongsActivity.this);

        @Override
        public int getCount() { return songs.size(); }

        @Override
        public Object getItem(int position) { return songs.get(position); }

        @Override
        public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = inflater.inflate(R.layout.item_artist_song, parent, false);
                com.crmusic.legacy.util.ThemeDrawables.applyTree(v);
            }
            Song s = songs.get(position);
            ImageView cover = (ImageView) v.findViewById(R.id.row_cover);
            TextView title = (TextView) v.findViewById(R.id.row_title);
            TextView sub = (TextView) v.findViewById(R.id.row_sub);
            title.setText(s.getName());
            sub.setText(s.getOwnerName());
            ImageLoader.clearImage(cover);
            if (s.getCoverUrl() != null && s.getCoverUrl().length() > 0) {
                imageLoader.loadImage(s.getCoverUrl(), cover);
            }
            return v;
        }
    }
}
