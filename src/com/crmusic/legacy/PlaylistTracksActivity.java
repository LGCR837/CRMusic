package com.crmusic.legacy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.TextView;
import android.widget.Toast;

import com.crmusic.legacy.adapter.MusicCardAdapter;
import com.crmusic.legacy.model.MusicPlaylist;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.OrientationHelper;
import com.crmusic.legacy.util.ListStatus;
import com.crmusic.legacy.util.PlaylistDb;
import com.crmusic.legacy.util.SafeDialog;
import com.crmusic.legacy.util.SystemBarHelper;
import com.crmusic.legacy.util.ThemeColors;
import com.crmusic.legacy.util.ThemeDrawables;
import com.crmusic.legacy.util.ThemeManager;
import com.crmusic.legacy.util.UiScale;
import com.crmusic.legacy.widget.DragListView;

import java.util.ArrayList;

public class PlaylistTracksActivity extends BaseActivity {

    private long playlistId;
    private String playlistName = "";
    private DragListView list;
    private com.crmusic.legacy.util.MiniPlayerBar miniBar;
    private MusicCardAdapter adapter;
    private final ArrayList<Song> tracks = new ArrayList<Song>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        UiScale.apply(this);
        setContentView(R.layout.activity_playlist_tracks);
        OrientationHelper.apply(this);
        ThemeDrawables.watch(this);
        SystemBarHelper.setupSystemBars(this);

        playlistId = getIntent().getLongExtra("playlist_id", 0);
        MusicPlaylist pl = PlaylistDb.get(this).get(playlistId);
        if (pl == null) {
            finish();
            return;
        }
        playlistName = pl.name;

        TextView title = (TextView) findViewById(R.id.title_text);
        title.setText(playlistName);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        ((com.crmusic.legacy.widget.TransitionButton) findViewById(R.id.btn_back)).setColorFilter(
                new android.graphics.PorterDuffColorFilter(
                        ThemeColors.get(this, R.attr.accent), android.graphics.PorterDuff.Mode.SRC_IN));
        findViewById(R.id.btn_play_all).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!tracks.isEmpty()) playFrom(0);
            }
        });

        list = (DragListView) findViewById(R.id.track_list);
        tracks.addAll(pl.tracks);
        adapter = new MusicCardAdapter(this, tracks);
        list.setAdapter(adapter);
        miniBar = com.crmusic.legacy.util.MiniPlayerBar.install(this, list);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= tracks.size()) return;
                playFrom(position);
            }
        });
        list.setOnItemMoveListener(new DragListView.OnItemMoveListener() {
            @Override
            public void onItemMove(int from, int to) {
                if (from < 0 || to < 0 || from >= tracks.size() || to >= tracks.size()) return;
                Song moved = tracks.remove(from);
                tracks.add(to, moved);
                adapter.notifyDataSetChanged();
            }

            @Override
            public void onMoveFinished() {
                saveOrder();
            }

            @Override
            public void onItemHold(int position) {
                Song s = position >= 0 && position < tracks.size() ? tracks.get(position) : null;
                if (s != null) showTrackMenu(s);
            }
        });

        refreshEmpty();
    }

    private void refreshEmpty() {
        boolean empty = tracks.isEmpty();
        if (empty) ListStatus.show(this, R.drawable.ic_music, R.string.playlist_tracks_empty_hint);
        else ListStatus.hide(this);
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void saveOrder() {
        ArrayList<Long> ids = new ArrayList<Long>();
        for (int i = 0; i < tracks.size(); i++) ids.add(tracks.get(i).getId());
        PlaylistDb.get(this).setOrder(playlistId, ids);
        com.crmusic.legacy.sync.SyncManager.recordPlaylistChange(this, playlistId, false);
    }

    private void showTrackMenu(final Song s) {
        final String[] items = new String[]{
                getString(R.string.menu_remove_from_playlist),
                getString(R.string.more)
        };
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(s.getName())
                        .setItems(items, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                if (which == 0) {
                                    PlaylistDb.get(PlaylistTracksActivity.this)
                                            .removeSong(playlistId, s.getId());
                                    tracks.remove(s);
                                    adapter.notifyDataSetChanged();
                                    refreshEmpty();
                                    com.crmusic.legacy.sync.SyncManager
                                            .recordPlaylistChange(PlaylistTracksActivity.this,
                                                    playlistId, false);
                                    Toast.makeText(PlaylistTracksActivity.this,
                                            R.string.removed_from_playlist, Toast.LENGTH_SHORT).show();
                                } else {
                                    com.crmusic.legacy.util.SongMenuHelper
                                            .showMenu(PlaylistTracksActivity.this, s, s.getPlayUrl());
                                }
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, s.getName());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (miniBar != null) miniBar.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (miniBar != null) miniBar.onPause();
    }

    private void playFrom(int index) {
        if (tracks.isEmpty()) return;
        if (index < 0 || index >= tracks.size()) index = 0;
        Song cur = tracks.get(index);

        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("song_id", cur.getId());
        intent.putExtra("song_name", cur.getName());
        intent.putExtra("song_artist", cur.getOwnerName());
        intent.putExtra("cover_url", cur.getCoverUrl());
        intent.putExtra("play_url", cur.getPlayUrl());

        long[] ids = new long[tracks.size()];
        ArrayList<String> names = new ArrayList<String>();
        ArrayList<String> artists = new ArrayList<String>();
        ArrayList<String> covers = new ArrayList<String>();
        ArrayList<String> urls = new ArrayList<String>();
        for (int i = 0; i < tracks.size(); i++) {
            Song s = tracks.get(i);
            ids[i] = s.getId();
            names.add(s.getName() == null ? "" : s.getName());
            artists.add(s.getOwnerName() == null ? "" : s.getOwnerName());
            covers.add(s.getCoverUrl() == null ? "" : s.getCoverUrl());
            urls.add(s.getPlayUrl() == null ? "" : s.getPlayUrl());
        }
        intent.putExtra("song_ids", ids);
        intent.putStringArrayListExtra("song_names", names);
        intent.putStringArrayListExtra("song_artists", artists);
        intent.putStringArrayListExtra("cover_urls", covers);
        intent.putStringArrayListExtra("play_urls", urls);
        intent.putExtra("current_index", index);
        intent.putExtra("auto_play", true);
        startActivity(intent);
    }
}
