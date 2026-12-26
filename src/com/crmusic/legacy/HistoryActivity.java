package com.crmusic.legacy;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import com.crmusic.legacy.util.ThemeManager;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ListView;
import com.crmusic.legacy.util.ListStatus;
import android.widget.Toast;

import com.crmusic.legacy.adapter.MusicCardAdapter;
import com.crmusic.legacy.db.DatabaseHelper;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.ThemeColors;

import java.util.ArrayList;

public class HistoryActivity extends BaseActivity {
    private ListView historyList;
    private com.crmusic.legacy.util.MiniPlayerBar miniBar;
    private MusicCardAdapter adapter;
    private ArrayList<Song> historySongs;

    private final ArrayList<Song> allHistorySongs = new ArrayList<Song>();
    private boolean historyFailed;
    private String keyword = "";
    private com.crmusic.legacy.util.TitleSearchBar searchBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_history);
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        historyList = (ListView) findViewById(R.id.history_list);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });
        ((android.widget.ImageButton) findViewById(R.id.btn_back)).setColorFilter(
                new PorterDuffColorFilter(ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));

        historySongs = new ArrayList<Song>();
        adapter = new MusicCardAdapter(this, historySongs);
        historyList.setAdapter(adapter);
        miniBar = com.crmusic.legacy.util.MiniPlayerBar.install(this, historyList);

        searchBar = com.crmusic.legacy.util.TitleSearchBar.install(this,
                new com.crmusic.legacy.util.TitleSearchBar.Listener() {
                    @Override
                    public void onQueryChanged(String k) {
                        keyword = k == null ? "" : k;
                        applyFilter();
                    }
                });
        if (searchBar != null) searchBar.setTitle(getString(R.string.play_history));

        historyList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Song song = adapter.getItem(position);
                playSong(song);
            }
        });
        historyList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                Song song = adapter.getItem(position);
                if (song == null) return true;

                com.crmusic.legacy.util.SongMenuHelper.showMenu(
                        HistoryActivity.this, song, null, new Runnable() {
                            @Override
                            public void run() {
                                loadHistory();
                            }
                        });
                return true;
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        com.crmusic.legacy.util.SongMenuHelper.onPermissionResult(this, requestCode, grantResults);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeManager.refreshIfChanged(this);
        if (miniBar != null) miniBar.onResume();
        loadHistory();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (miniBar != null) miniBar.onPause();
    }

    private boolean handleBack() {
        return searchBar != null && searchBar.handleBack();
    }

    @Override
    public void onBackPressed() {
        if (handleBack()) return;
        super.onBackPressed();
    }

    @Override
    protected boolean onBackAction() {
        return handleBack();
    }

    private void loadHistory() {
        allHistorySongs.clear();
        historyFailed = false;
        try {
            allHistorySongs.addAll(DatabaseHelper.getInstance(this).getHistory());
        } catch (android.database.SQLException e) {
            historyFailed = true;
        }
        applyFilter();
    }

    private void applyFilter() {
        historySongs.clear();
        String q = keyword == null ? "" : keyword.toLowerCase(java.util.Locale.US);
        for (int i = 0; i < allHistorySongs.size(); i++) {
            Song s = allHistorySongs.get(i);
            if (q.length() == 0 || matches(s, q)) historySongs.add(s);
        }
        adapter.notifyDataSetChanged();

        if (historySongs.size() == 0) {
            if (allHistorySongs.size() == 0) {

                ListStatus.show(this, R.drawable.ic_music,
                        historyFailed ? R.string.local_list_read_failed : R.string.history_empty);
            } else {
                ListStatus.show(this, R.drawable.ic_search, R.string.no_result);
            }
            historyList.setVisibility(View.GONE);
        } else {
            ListStatus.hide(this);
            historyList.setVisibility(View.VISIBLE);
        }
    }

    private static boolean matches(Song s, String q) {
        if (s == null) return false;
        String name = s.getName();
        if (name != null && name.toLowerCase(java.util.Locale.US).indexOf(q) >= 0) return true;
        String artist = s.getOwnerName();
        return artist != null && artist.toLowerCase(java.util.Locale.US).indexOf(q) >= 0;
    }

    private void playSong(Song song) {

        String playUrl = song.getPlayUrl();
        if (playUrl != null && playUrl.startsWith("file://")) {
            String path = playUrl.substring(7);
            java.io.File f = new java.io.File(path);
            if (!f.exists() || f.length() == 0) {
                if (song.getId() > 0) {
                    playUrl = new com.crmusic.legacy.model.Song(
                            song.getId(), "", "", "").getPlayUrl();
                } else {
                    Toast.makeText(this, "文件不存在", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
        }

        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("song_id", song.getId());
        intent.putExtra("song_name", song.getName());
        intent.putExtra("song_artist", song.getOwnerName());
        intent.putExtra("cover_url", song.getCoverUrl());
        intent.putExtra("play_url", playUrl);

        ArrayList<Long> songIds = new ArrayList<Long>();
        ArrayList<String> songNames = new ArrayList<String>();
        ArrayList<String> songArtists = new ArrayList<String>();
        ArrayList<String> coverUrls = new ArrayList<String>();
        ArrayList<String> playUrls = new ArrayList<String>();

        for (Song s : historySongs) {
            String u = s.getPlayUrl();
            if (u != null && u.startsWith("file://")) {
                java.io.File f = new java.io.File(u.substring(7));
                if (!f.exists() || f.length() == 0) {
                    if (s.getId() <= 0) continue;
                    u = new com.crmusic.legacy.model.Song(s.getId(), "", "", "").getPlayUrl();
                }
            }
            songIds.add(s.getId());
            songNames.add(s.getName());
            songArtists.add(s.getOwnerName());
            coverUrls.add(s.getCoverUrl());
            playUrls.add(u);
        }

        long[] songIdArr = new long[songIds.size()];
        for (int i = 0; i < songIdArr.length; i++) songIdArr[i] = songIds.get(i);
        intent.putExtra("song_ids", songIdArr);
        intent.putStringArrayListExtra("song_names", songNames);
        intent.putStringArrayListExtra("song_artists", songArtists);
        intent.putStringArrayListExtra("cover_urls", coverUrls);
        intent.putStringArrayListExtra("play_urls", playUrls);

        for (int i = 0; i < songIdArr.length; i++) {
            if (songIdArr[i] == song.getId()) {
                intent.putExtra("current_index", i);
                break;
            }
        }

        intent.putExtra("auto_play", true);
        startActivity(intent);
    }
}
