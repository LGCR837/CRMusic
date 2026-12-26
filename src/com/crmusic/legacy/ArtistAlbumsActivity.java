package com.crmusic.legacy;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.api.NeteaseApi;
import com.crmusic.legacy.util.ImageLoader;

import java.util.ArrayList;

public class ArtistAlbumsActivity extends BaseActivity {

    private static final int PAGE = 20;

    private long artistId;
    private String artistName;

    private ListView listView;
    private ProgressBar loadingBar;
    private TextView errorText;
    private TextView titleView;

    private final ArrayList<ApiClient.PlaylistItem> albums = new ArrayList<ApiClient.PlaylistItem>();
    private AlbumAdapter adapter;
    private com.crmusic.legacy.util.MiniPlayerBar miniBar;

    private int offset;
    private boolean hasMore = true;
    private boolean loading;
    private boolean firstLoaded;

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

        titleView.setText(getString(R.string.artist_albums)
                + (artistName != null && artistName.length() > 0 ? " · " + artistName : ""));

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });
        ((android.widget.ImageButton) findViewById(R.id.btn_back)).setColorFilter(
                new android.graphics.PorterDuffColorFilter(
                        com.crmusic.legacy.util.ThemeColors.get(this, R.attr.accent),
                        android.graphics.PorterDuff.Mode.SRC_IN));

        adapter = new AlbumAdapter();
        listView.setAdapter(adapter);
        miniBar = com.crmusic.legacy.util.MiniPlayerBar.install(this, listView);

        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int scrollState) {
            }

            @Override
            public void onScroll(AbsListView view, int first, int visible, int total) {
                if (first + visible >= total - 3) loadNextPage();
            }
        });
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < albums.size()) openAlbum(albums.get(position));
            }
        });

        if (artistId <= 0) {
            errorText.setText(R.string.artist_invalid_id);
            errorText.setVisibility(View.VISIBLE);
            return;
        }
        loadNextPage();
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

    private void loadNextPage() {
        if (loading || !hasMore) return;
        loading = true;
        if (!firstLoaded) {
            loadingBar.setVisibility(View.VISIBLE);
            com.crmusic.legacy.util.LoadingSpinner.startOn(loadingBar);
        }
        final int reqOffset = offset;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean[] more = new boolean[1];
                final ArrayList<ApiClient.PlaylistItem> res =
                        NeteaseApi.artistAlbums(artistId, PAGE, reqOffset, more);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        loading = false;
                        com.crmusic.legacy.util.LoadingSpinner.stopOn(loadingBar);
                        loadingBar.setVisibility(View.GONE);
                        if (res == null) {
                            if (!firstLoaded) {
                                errorText.setText(R.string.artist_load_failed);
                                errorText.setVisibility(View.VISIBLE);
                            }
                            hasMore = false;
                            return;
                        }
                        hasMore = more[0];
                        offset = reqOffset + res.size();
                        if (res.size() == 0) hasMore = false;
                        albums.addAll(res);
                        adapter.notifyDataSetChanged();
                        if (!firstLoaded) {
                            firstLoaded = true;
                            if (albums.size() == 0) {
                                com.crmusic.legacy.util.ListStatus.show(ArtistAlbumsActivity.this,
                                        R.drawable.ic_music, R.string.artist_empty_hint);
                                return;
                            }
                            listView.setVisibility(View.VISIBLE);
                        }
                    }
                });
            }
        }).start();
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

    private class AlbumAdapter extends BaseAdapter {
        private final LayoutInflater inflater = LayoutInflater.from(ArtistAlbumsActivity.this);
        private final ImageLoader imageLoader = ImageLoader.getInstance(ArtistAlbumsActivity.this);

        @Override
        public int getCount() { return albums.size(); }

        @Override
        public Object getItem(int position) { return albums.get(position); }

        @Override
        public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = inflater.inflate(R.layout.item_artist_album, parent, false);
                com.crmusic.legacy.util.ThemeDrawables.applyTree(v);
            }
            ApiClient.PlaylistItem a = albums.get(position);
            ImageView cover = (ImageView) v.findViewById(R.id.album_row_cover);
            TextView name = (TextView) v.findViewById(R.id.album_row_name);
            TextView sub = (TextView) v.findViewById(R.id.album_row_sub);
            name.setText(a.name);
            sub.setText(albumSub(a));
            ImageLoader.clearImage(cover);
            if (a.coverUrl != null && a.coverUrl.length() > 0) {
                imageLoader.loadImage(a.coverUrl, cover);
            }
            return v;
        }
    }

    private String albumSub(ApiClient.PlaylistItem album) {
        StringBuilder sb = new StringBuilder();
        try {
            long t = Long.parseLong(album.creator);
            if (t > 0) {
                java.util.Calendar c = java.util.Calendar.getInstance();
                c.setTimeInMillis(t);
                sb.append(c.get(java.util.Calendar.YEAR));
            }
        } catch (Throwable ignored) {
        }
        if (album.trackCount > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(album.trackCount).append(" 首");
        }
        return sb.toString();
    }
}
