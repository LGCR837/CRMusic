package com.crmusic.legacy;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PorterDuff;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.crmusic.legacy.adapter.ArtistAdapter;
import com.crmusic.legacy.adapter.MusicCardAdapter;
import com.crmusic.legacy.adapter.PlaylistAdapter;
import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.db.DatabaseHelper;
import com.crmusic.legacy.model.SearchResult;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.ListStatus;
import com.crmusic.legacy.util.LoadingSpinner;
import com.crmusic.legacy.util.MiniPlayerBar;
import com.crmusic.legacy.util.ThemeColors;
import com.crmusic.legacy.util.ThemeManager;

import java.util.ArrayList;

public class SearchActivity extends BaseActivity {
    private static final int TAB_SONG = 0;
    private static final int TAB_ALBUM = 1;
    private static final int TAB_ARTIST = 2;
    private static final int TAB_PLAYLIST = 3;
    private static final int TAB_COUNT = 4;

    private static final int RECENT_LIMIT = 10;
    private static final int PAGE_SIZE = 20;

    private final ArrayList<String> recent = new ArrayList<String>();
    private LinearLayout recentRows;
    private View recentPanel;
    private EditText searchInput;
    private ListView songList, albumList, artistList, playlistList;
    private com.crmusic.legacy.widget.SwipePager pager;
    private MiniPlayerBar miniBar;
    private ProgressBar loadingBar;
    private TextView errorText;
    private TextView tabSingle, tabAlbum, tabArtist, tabPlaylist;
    private TextView songFooter, albumFooter, artistFooter, playlistFooter;
    private int currentTab = TAB_SONG;
    private String currentKeyword;

    private MusicCardAdapter songAdapter;
    private PlaylistAdapter albumAdapter;
    private ArtistAdapter artistAdapter;
    private PlaylistAdapter playlistAdapter;

    private final ArrayList<Song> songs = new ArrayList<Song>();
    private final ArrayList<ApiClient.PlaylistItem> albums = new ArrayList<ApiClient.PlaylistItem>();
    private final ArrayList<ApiClient.ArtistItem> artists = new ArrayList<ApiClient.ArtistItem>();
    private final ArrayList<ApiClient.PlaylistItem> playlists = new ArrayList<ApiClient.PlaylistItem>();

    private static class Page {
        boolean started, loading, hasMore;
        int next;
        String error;
    }

    private final Page[] pages = new Page[TAB_COUNT];

    @Override
    protected void onCreate(Bundle saved) {
        ThemeManager.apply(this);
        super.onCreate(saved);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_search);
        com.crmusic.legacy.util.OrientationHelper.apply(this);
        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        for (int i = 0; i < TAB_COUNT; i++) pages[i] = new Page();

        searchInput = (EditText) findViewById(R.id.search_input_field);
        final ImageView searchButton = (ImageView) findViewById(R.id.search_btn);
        int accent = ThemeColors.get(this, R.attr.accent);
        searchButton.setColorFilter((accent & 0x00FFFFFF) | 0xCC000000, PorterDuff.Mode.SRC_IN);
        ImageView back = (ImageView) findViewById(R.id.btn_back);
        back.setColorFilter(accent, PorterDuff.Mode.SRC_IN);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });

        songList = (ListView) findViewById(R.id.song_list);
        albumList = (ListView) findViewById(R.id.album_list);
        artistList = (ListView) findViewById(R.id.artist_list);
        playlistList = (ListView) findViewById(R.id.playlist_list);
        pager = (com.crmusic.legacy.widget.SwipePager) findViewById(R.id.search_pager);
        loadingBar = (ProgressBar) findViewById(R.id.loading_bar);
        LoadingSpinner.apply(loadingBar);
        errorText = (TextView) findViewById(R.id.error_text);

        tabSingle = (TextView) findViewById(R.id.tab_single);
        tabAlbum = (TextView) findViewById(R.id.tab_album);
        tabArtist = (TextView) findViewById(R.id.tab_artist);
        tabPlaylist = (TextView) findViewById(R.id.tab_playlist);

        recentRows = (LinearLayout) findViewById(R.id.search_recent_rows);
        recentPanel = findViewById(R.id.search_recent_panel);
        SharedPreferences prefs = getSharedPreferences("recent_searches", MODE_PRIVATE);
        for (int i = 0; i < RECENT_LIMIT; i++) {
            String value = prefs.getString("term" + i, null);
            if (value != null) recent.add(value);
        }
        rebuildRecentRows();

        songAdapter = new MusicCardAdapter(this, songs);
        albumAdapter = new PlaylistAdapter(this, albums);
        artistAdapter = new ArtistAdapter(this, artists);
        playlistAdapter = new PlaylistAdapter(this, playlists);

        songFooter = makeFooter(songList, TAB_SONG);
        albumFooter = makeFooter(albumList, TAB_ALBUM);
        artistFooter = makeFooter(artistList, TAB_ARTIST);
        playlistFooter = makeFooter(playlistList, TAB_PLAYLIST);

        songList.setAdapter(songAdapter);
        albumList.setAdapter(albumAdapter);
        artistList.setAdapter(artistAdapter);
        playlistList.setAdapter(playlistAdapter);

        currentTab = saved != null ? saved.getInt("tab", TAB_SONG) : TAB_SONG;
        if (currentTab < 0 || currentTab >= TAB_COUNT) currentTab = TAB_SONG;
        if (pager != null) {
            pager.setCurrentItem(currentTab, false);
            pager.setOnPageChangedListener(new com.crmusic.legacy.widget.SwipePager.OnPageChanged() {
                public void onPageChanged(int index) {
                    onTabSettled(index);
                }
            });
        }
        miniBar = MiniPlayerBar.install(this, songList);

        tabSingle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { switchTab(TAB_SONG); }
        });
        tabAlbum.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { switchTab(TAB_ALBUM); }
        });
        tabArtist.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { switchTab(TAB_ARTIST); }
        });
        tabPlaylist.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { switchTab(TAB_PLAYLIST); }
        });
        applyTabStyle();

        songList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < songs.size()) playSong(songs.get(position));
            }
        });
        songList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < songs.size())
                    com.crmusic.legacy.util.SongMenuHelper.showMenu(SearchActivity.this, songs.get(position), null);
                return true;
            }
        });
        playlistList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= playlists.size()) return;
                ApiClient.PlaylistItem p = playlists.get(position);
                if (p.id == null || p.id.length() == 0) return;
                Intent intent = new Intent(SearchActivity.this, PlaylistDetailActivity.class);
                intent.putExtra("playlist_id", p.id);
                intent.putExtra("playlist_name", p.name);
                startActivity(intent);
            }
        });

        albumList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= albums.size()) return;
                ApiClient.PlaylistItem p = albums.get(position);
                long albumId = 0;
                try {
                    albumId = Long.parseLong(p.id);
                } catch (Throwable ignored) {
                }
                if (albumId <= 0) return;
                Intent intent = new Intent(SearchActivity.this, AlbumDetailActivity.class);
                intent.putExtra("album_id", albumId);
                intent.putExtra("album_name", p.name);
                intent.putExtra("album_artist", p.creator);
                intent.putExtra("album_cover", p.coverUrl);
                startActivity(intent);
            }
        });
        artistList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= artists.size()) return;
                ApiClient.ArtistItem a = artists.get(position);
                if (a.id <= 0) return;
                Intent intent = new Intent(SearchActivity.this, ArtistDetailActivity.class);
                intent.putExtra("artist_id", a.id);
                intent.putExtra("artist_name", a.name);
                intent.putExtra("artist_cover", a.coverUrl);
                startActivity(intent);
            }
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.toString().trim().length() == 0 && currentKeyword != null) reset(null);
                if (currentKeyword == null) render();
            }
            public void afterTextChanged(Editable s) {}
        });
        searchButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String keyword = searchInput.getText().toString().trim();
                if (keyword.length() > 0) submit(keyword);
            }
        });
        searchInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int action, android.view.KeyEvent event) {
                if (event == null || event.getAction() == android.view.KeyEvent.ACTION_DOWN) searchButton.performClick();
                return true;
            }
        });

        String keyword = saved == null ? getIntent().getStringExtra("keyword") : saved.getString("keyword");
        if (keyword != null && keyword.trim().length() > 0) {
            keyword = keyword.trim();
            searchInput.setText(keyword);
            if (saved == null) submit(keyword);
            else { reset(keyword); request(currentTab, false); }
        } else render();
    }

    private void saveRecent() {
        SharedPreferences.Editor edit = getSharedPreferences("recent_searches", MODE_PRIVATE).edit().clear();
        for (int i = 0; i < recent.size(); i++) edit.putString("term" + i, recent.get(i));
        edit.commit();
        rebuildRecentRows();
    }

    private void rebuildRecentRows() {
        recentRows.removeAllViews();
        for (final String keyword : recent) {
            View row = getLayoutInflater().inflate(R.layout.item_recent_search, recentRows, false);
            TextView term = (TextView) row.findViewById(R.id.recent_keyword);
            term.setText(keyword);
            term.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    searchInput.setText(keyword);
                    searchInput.setSelection(keyword.length());
                    submit(keyword);
                }
            });
            View delete = row.findViewById(R.id.delete_recent);
            delete.setContentDescription(getString(R.string.search_recent_delete, keyword));
            delete.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { recent.remove(keyword); saveRecent(); render(); }
            });
            recentRows.addView(row);
        }
    }

    private void submit(String keyword) {
        recent.remove(keyword);
        recent.add(0, keyword);
        if (recent.size() > RECENT_LIMIT) recent.remove(RECENT_LIMIT);
        saveRecent();
        if (!keyword.equals(currentKeyword)) reset(keyword);
        else clearTab(currentTab);
        request(currentTab, false);
    }

    private void reset(String keyword) {
        currentKeyword = keyword;
        for (int i = 0; i < TAB_COUNT; i++) clearTab(i);
    }

    private void clearTab(int tab) {
        pages[tab] = new Page();
        if (tab == TAB_SONG) { songs.clear(); songAdapter.notifyDataSetChanged(); }
        else if (tab == TAB_ALBUM) { albums.clear(); albumAdapter.notifyDataSetChanged(); }
        else if (tab == TAB_ARTIST) { artists.clear(); artistAdapter.notifyDataSetChanged(); }
        else { playlists.clear(); playlistAdapter.notifyDataSetChanged(); }
    }

    private void switchTab(int tab) {
        if (currentTab == tab) return;
        currentTab = tab;
        applyTabStyle();
        if (pager != null) pager.setCurrentItem(tab, true);
        ensureLoaded(tab);
        render();
    }

    private void onTabSettled(int index) {
        if (index == currentTab) return;
        currentTab = index;
        applyTabStyle();
        ensureLoaded(index);
        render();
    }

    private void ensureLoaded(int tab) {
        if (currentKeyword == null) return;
        if (!pages[tab].started) request(tab, false);
    }

    private void applyTabStyle() {
        int accent = ThemeColors.get(this, R.attr.accent);
        int normal = ThemeColors.get(this, R.attr.textSecondary);
        TextView[] tabs = {tabSingle, tabAlbum, tabArtist, tabPlaylist};
        for (int i = 0; i < tabs.length; i++) {
            if (tabs[i] == null) continue;
            tabs[i].setTextColor(i == currentTab ? accent : normal);
            tabs[i].getPaint().setFakeBoldText(i == currentTab);
        }
    }

    private void request(final int tab, final boolean more) {
        final Page page = pages[tab];
        final String keyword = currentKeyword;
        if (keyword == null) return;
        page.started = page.loading = true;
        page.error = null;
        render();

        if (tab == TAB_PLAYLIST) {
            final int number = more ? page.next : 1;
            new Thread(new Runnable() {
                public void run() {
                    final ArrayList<ApiClient.PlaylistItem> items =
                            ApiClient.searchPlaylists(keyword, PAGE_SIZE, number);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (page != pages[TAB_PLAYLIST] || isFinishing()) return;
                            if (items == null) page.error = getString(R.string.error_network);
                            else {
                                playlists.addAll(items);
                                playlistAdapter.notifyDataSetChanged();
                                page.hasMore = items.size() >= PAGE_SIZE;
                                page.next = number + 1;
                            }
                            finishRequest(tab, page, more);
                        }
                    });
                }
            }).start();
            return;
        }

        if (tab == TAB_ALBUM) {
            final int number = more ? page.next : 1;
            new Thread(new Runnable() {
                public void run() {
                    final ArrayList<ApiClient.PlaylistItem> items =
                            ApiClient.searchAlbums(keyword, PAGE_SIZE, number);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (page != pages[TAB_ALBUM] || isFinishing()) return;
                            if (items == null) page.error = getString(R.string.error_network);
                            else {
                                albums.addAll(items);
                                albumAdapter.notifyDataSetChanged();
                                page.hasMore = items.size() >= PAGE_SIZE;
                                page.next = number + 1;
                            }
                            finishRequest(tab, page, more);
                        }
                    });
                }
            }).start();
            return;
        }

        if (tab == TAB_ARTIST) {
            final int number = more ? page.next : 1;
            new Thread(new Runnable() {
                public void run() {
                    final ArrayList<ApiClient.ArtistItem> items =
                            ApiClient.searchArtists(keyword, PAGE_SIZE, number);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (page != pages[TAB_ARTIST] || isFinishing()) return;
                            if (items == null) page.error = getString(R.string.error_network);
                            else {
                                artists.addAll(items);
                                artistAdapter.notifyDataSetChanged();
                                page.hasMore = items.size() >= PAGE_SIZE;
                                page.next = number + 1;
                            }
                            finishRequest(tab, page, more);
                        }
                    });
                }
            }).start();
            return;
        }

        ApiClient.search(keyword, 30, more ? page.next : 0, new ApiClient.ApiCallback() {
            public void onSuccess(final SearchResult result) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (page != pages[TAB_SONG] || isFinishing()) return;
                        songs.addAll(result.getItems());
                        songAdapter.notifyDataSetChanged();
                        page.hasMore = result.isHasMore() && result.getNextOffset() >= 0;
                        page.next = result.getNextOffset();
                        finishRequest(tab, page, more);
                    }
                });
            }
            public void onError(final String error) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (page != pages[TAB_SONG] || isFinishing()) return;
                        page.error = error == null ? getString(R.string.error_network) : error;
                        finishRequest(tab, page, more);
                    }
                });
            }
        });
    }

    private void finishRequest(int tab, Page page, boolean more) {
        page.loading = false;
        if (currentTab != tab) return;
        if (more && page.error != null) Toast.makeText(this, page.error, Toast.LENGTH_SHORT).show();
        render();
    }

    private void render() {
        Page page = pages[currentTab];
        boolean initial = currentKeyword == null;
        boolean hasItems = !initial && countOf(currentTab) > 0;
        boolean loading = !initial && !hasItems && page.loading;
        boolean failed = !initial && !hasItems && page.error != null;
        boolean history = initial && !recent.isEmpty() && searchInput.getText().toString().trim().length() == 0;

        recentPanel.setVisibility(history ? View.VISIBLE : View.GONE);
        loadingBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (loading) LoadingSpinner.startOn(loadingBar); else LoadingSpinner.stopOn(loadingBar);
        if (failed) errorText.setText(page.error);
        errorText.setVisibility(failed ? View.VISIBLE : View.GONE);
        if (!hasItems && !history && !loading && !failed)
            ListStatus.show(this, R.drawable.ic_search, initial ? R.string.search_initial_hint : R.string.no_result);
        else ListStatus.hide(this);

        if (pager != null) pager.setVisibility(hasItems ? View.VISIBLE : View.GONE);
        applyFooter(songFooter, TAB_SONG);
        applyFooter(albumFooter, TAB_ALBUM);
        applyFooter(artistFooter, TAB_ARTIST);
        applyFooter(playlistFooter, TAB_PLAYLIST);
    }

    private int countOf(int tab) {
        if (tab == TAB_SONG) return songs.size();
        if (tab == TAB_ALBUM) return albums.size();
        if (tab == TAB_ARTIST) return artists.size();
        return playlists.size();
    }

    private TextView makeFooter(ListView list, final int tab) {
        TextView f = (TextView) LayoutInflater.from(this).inflate(R.layout.item_load_more, list, false);
        f.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Page page = pages[tab];
                if (page.hasMore && !page.loading) request(tab, true);
            }
        });
        list.addFooterView(f, null, false);
        return f;
    }

    private void applyFooter(TextView f, int tab) {
        if (f == null) return;
        Page page = pages[tab];
        boolean show = countOf(tab) > 0 && page.hasMore;
        f.setText(page.loading ? R.string.load_more_loading : R.string.load_more);
        android.view.ViewGroup.LayoutParams lp = f.getLayoutParams();
        if (lp != null) lp.height = show ? android.view.ViewGroup.LayoutParams.WRAP_CONTENT : 1;
        f.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("keyword", currentKeyword);
        out.putInt("tab", currentTab);
    }

    @Override
    protected void onDestroy() {
        for (int i = 0; i < TAB_COUNT; i++) pages[i] = new Page();
        super.onDestroy();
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
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (miniBar != null) miniBar.onPause();
    }

    private void playSong(Song song) {
        String playUrl = song.getPlayUrl();
        DatabaseHelper.getInstance(this).addHistoryAsync(song, playUrl);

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

        for (Song s : songs) {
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

        for (int i = 0; i < songs.size(); i++) {
            if (songs.get(i).getId() == song.getId()) {
                intent.putExtra("current_index", i);
                break;
            }
        }

        startActivity(intent);
    }
}
