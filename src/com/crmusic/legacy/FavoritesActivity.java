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
import android.widget.ListView;
import android.widget.TextView;

import com.crmusic.legacy.adapter.ArtistAdapter;
import com.crmusic.legacy.adapter.MusicCardAdapter;
import com.crmusic.legacy.adapter.PlaylistAdapter;
import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.CollectionStore;
import com.crmusic.legacy.util.ListStatus;
import com.crmusic.legacy.util.PlaylistStore;
import com.crmusic.legacy.util.ThemeColors;

public class FavoritesActivity extends BaseActivity {
    private static final int TAB_SONG = 0;
    private static final int TAB_ALBUM = 1;
    private static final int TAB_ARTIST = 2;
    private static final int TAB_PLAYLIST = 3;

    private ListView songList, albumList, artistList, playlistList;
    private com.crmusic.legacy.widget.SwipePager pager;
    private com.crmusic.legacy.util.MiniPlayerBar miniBar;

    private MusicCardAdapter adapter;
    private ArrayList<Song> favoriteSongs;

    private PlaylistAdapter albumAdapter;
    private final ArrayList<ApiClient.PlaylistItem> albumItems = new ArrayList<ApiClient.PlaylistItem>();

    private ArtistAdapter artistAdapter;
    private final ArrayList<ApiClient.ArtistItem> artistItems = new ArrayList<ApiClient.ArtistItem>();

    private PlaylistAdapter playlistAdapter;
    private final ArrayList<ApiClient.PlaylistItem> playlistItems = new ArrayList<ApiClient.PlaylistItem>();
    private final ArrayList<PlaylistStore.PlaylistMeta> collectedCache =
            new ArrayList<PlaylistStore.PlaylistMeta>();

    private TextView tabSong, tabAlbum, tabArtist, tabPlaylist;
    private int currentTab = TAB_SONG;

    private final ArrayList<Song> allSongs = new ArrayList<Song>();
    private final ArrayList<ApiClient.PlaylistItem> allAlbumItems =
            new ArrayList<ApiClient.PlaylistItem>();
    private final ArrayList<ApiClient.ArtistItem> allArtistItems =
            new ArrayList<ApiClient.ArtistItem>();
    private final ArrayList<PlaylistStore.PlaylistMeta> allPlaylistMetas =
            new ArrayList<PlaylistStore.PlaylistMeta>();

    private String keyword = "";
    private boolean songsFailed;
    private com.crmusic.legacy.util.TitleSearchBar searchBar;

    private View emptySongs, emptyAlbums, emptyArtists, emptyPlaylists;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_favorites);
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        songList = (ListView) findViewById(R.id.favorite_songs_list);
        albumList = (ListView) findViewById(R.id.favorite_albums_list);
        artistList = (ListView) findViewById(R.id.favorite_artists_list);
        playlistList = (ListView) findViewById(R.id.favorite_playlists_list);
        pager = (com.crmusic.legacy.widget.SwipePager) findViewById(R.id.favorites_pager);
        emptySongs = findViewById(R.id.empty_fav_songs);
        emptyAlbums = findViewById(R.id.empty_fav_albums);
        emptyArtists = findViewById(R.id.empty_fav_artists);
        emptyPlaylists = findViewById(R.id.empty_fav_playlists);
        tabSong = (TextView) findViewById(R.id.tab_single);
        tabAlbum = (TextView) findViewById(R.id.tab_album);
        tabArtist = (TextView) findViewById(R.id.tab_artist);
        tabPlaylist = (TextView) findViewById(R.id.tab_playlist);

        setupTabs();

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });
        ((android.widget.ImageButton) findViewById(R.id.btn_back)).setColorFilter(
                new PorterDuffColorFilter(ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));

        favoriteSongs = new ArrayList<Song>();
        adapter = new MusicCardAdapter(this, favoriteSongs);
        songList.setAdapter(adapter);

        albumAdapter = new PlaylistAdapter(this, albumItems);
        albumList.setAdapter(albumAdapter);

        artistAdapter = new ArtistAdapter(this, artistItems);
        artistList.setAdapter(artistAdapter);

        playlistAdapter = new PlaylistAdapter(this, playlistItems);
        playlistList.setAdapter(playlistAdapter);

        if (pager != null) {
            pager.setOnPageChangedListener(new com.crmusic.legacy.widget.SwipePager.OnPageChanged() {
                @Override
                public void onPageChanged(int index) {
                    onPageSettled(index);
                }
            });
        }
        miniBar = com.crmusic.legacy.util.MiniPlayerBar.install(this, songList);

        searchBar = com.crmusic.legacy.util.TitleSearchBar.install(this,
                new com.crmusic.legacy.util.TitleSearchBar.Listener() {
                    @Override
                    public void onQueryChanged(String k) {
                        keyword = k == null ? "" : k;
                        applyFilter();
                    }
                });
        if (searchBar != null) searchBar.setTitle(getString(R.string.favorites));

        songList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Song song = adapter.getItem(position);
                if (song != null) playSong(song);
            }
        });
        songList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                Song song = adapter.getItem(position);
                if (song == null) return true;
                com.crmusic.legacy.util.SongMenuHelper.showMenu(FavoritesActivity.this, song, null);
                return true;
            }
        });

        albumList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= albumItems.size()) return;
                ApiClient.PlaylistItem p = albumItems.get(position);
                long albumId = 0;
                try {
                    albumId = Long.parseLong(p.id);
                } catch (Throwable ignored) {
                }
                if (albumId <= 0) return;
                Intent it = new Intent(FavoritesActivity.this, AlbumDetailActivity.class);
                it.putExtra("album_id", albumId);
                it.putExtra("album_name", p.name);
                it.putExtra("album_artist", p.creator);
                it.putExtra("album_cover", p.coverUrl);
                startActivity(it);
            }
        });

        artistList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= artistItems.size()) return;
                ApiClient.ArtistItem a = artistItems.get(position);
                if (a.id <= 0) return;
                Intent it = new Intent(FavoritesActivity.this, ArtistDetailActivity.class);
                it.putExtra("artist_id", a.id);
                it.putExtra("artist_name", a.name);
                it.putExtra("artist_cover", a.coverUrl);
                startActivity(it);
            }
        });

        playlistList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= collectedCache.size()) return;
                PlaylistStore.PlaylistMeta m = collectedCache.get(position);
                if (m == null) return;
                Intent it = new Intent(FavoritesActivity.this, PlaylistDetailActivity.class);
                it.putExtra("playlist_id", m.id);
                it.putExtra("playlist_name", m.name);
                startActivity(it);
            }
        });

    }

    private void onPageSettled(int index) {
        if (index == currentTab) return;
        currentTab = index;
        applyTabStyle();
        loadTab(index);
    }

    private void setupTabs() {
        tabSong.setOnClickListener(new View.OnClickListener() {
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
    }

    private void switchTab(int tab) {
        if (currentTab == tab) return;
        currentTab = tab;
        applyTabStyle();
        if (pager != null) pager.setCurrentItem(tab, true);
        loadTab(tab);
    }

    private void applyTabStyle() {
        int accent = ThemeColors.get(this, R.attr.accent, 0xFF3D2855);
        int normal = ThemeColors.get(this, R.attr.textSecondary, 0xFF6A5080);
        TextView[] tabs = new TextView[] { tabSong, tabAlbum, tabArtist, tabPlaylist };
        for (int i = 0; i < tabs.length; i++) {
            boolean on = i == currentTab;
            tabs[i].setTextColor(on ? accent : normal);
            tabs[i].getPaint().setFakeBoldText(on);
        }
    }

    private void loadTab(int tab) {
        if (tab == TAB_ALBUM) loadAlbumTab();
        else if (tab == TAB_ARTIST) loadArtistTab();
        else if (tab == TAB_PLAYLIST) loadPlaylistTab();
        else loadFavorites();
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
        loadTab(currentTab);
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

    private void loadFavorites() {
        allSongs.clear();
        songsFailed = false;
        try {
            allSongs.addAll(com.crmusic.legacy.util.FavoriteStore.songs(this));
        } catch (Exception e) {
            songsFailed = true;
        }
        applyFilter();
    }

    private void loadAlbumTab() {
        ArrayList<CollectionStore.Item> list = CollectionStore.collected(this, CollectionStore.ALBUM);
        allAlbumItems.clear();
        for (CollectionStore.Item it : list) {
            ApiClient.PlaylistItem p = new ApiClient.PlaylistItem();
            p.id = it.id;
            p.name = it.name != null ? it.name : "";
            p.creator = it.sub != null ? it.sub : "";
            p.trackCount = it.count;
            p.coverUrl = it.coverUrl;
            allAlbumItems.add(p);
        }
        applyFilter();
    }

    private void loadArtistTab() {
        ArrayList<CollectionStore.Item> list = CollectionStore.collected(this, CollectionStore.ARTIST);
        allArtistItems.clear();
        for (CollectionStore.Item it : list) {
            ApiClient.ArtistItem a = new ApiClient.ArtistItem();
            try {
                a.id = Long.parseLong(it.id);
            } catch (Throwable ignored) {
                a.id = 0;
            }
            a.name = it.name != null ? it.name : "";
            a.alias = it.sub != null ? it.sub : "";
            a.coverUrl = it.coverUrl;
            a.albumSize = it.count;
            allArtistItems.add(a);
        }
        applyFilter();
    }

    private void loadPlaylistTab() {
        allPlaylistMetas.clear();
        allPlaylistMetas.addAll(PlaylistStore.collected(this));
        applyFilter();
    }

    private void applyFilter() {
        if (currentTab == TAB_ALBUM) applyAlbumFilter();
        else if (currentTab == TAB_ARTIST) applyArtistFilter();
        else if (currentTab == TAB_PLAYLIST) applyPlaylistFilter();
        else applySongFilter();
    }

    private void applySongFilter() {
        favoriteSongs.clear();
        String q = lower(keyword);
        for (int i = 0; i < allSongs.size(); i++) {
            Song s = allSongs.get(i);
            if (q.length() == 0 || match(s.getName(), q) || match(s.getOwnerName(), q)) {
                favoriteSongs.add(s);
            }
        }
        adapter.notifyDataSetChanged();
        if (favoriteSongs.size() == 0) {
            if (allSongs.size() == 0) {
                ListStatus.showIn(emptySongs, R.drawable.ic_music,
                        songsFailed ? R.string.local_list_read_failed
                                : R.string.favorite_songs_empty_hint);
            } else {
                ListStatus.showIn(emptySongs, R.drawable.ic_search, R.string.no_result);
            }
        } else {
            ListStatus.hideIn(emptySongs);
        }
    }

    private void applyAlbumFilter() {
        albumItems.clear();
        String q = lower(keyword);
        for (int i = 0; i < allAlbumItems.size(); i++) {
            ApiClient.PlaylistItem p = allAlbumItems.get(i);
            if (q.length() == 0 || match(p.name, q) || match(p.creator, q)) albumItems.add(p);
        }
        albumAdapter.notifyDataSetChanged();
        if (albumItems.size() == 0) {
            if (allAlbumItems.size() == 0) {
                ListStatus.showIn(emptyAlbums, R.drawable.ic_music, R.string.favorite_albums_empty_hint);
            } else {
                ListStatus.showIn(emptyAlbums, R.drawable.ic_search, R.string.no_result);
            }
        } else {
            ListStatus.hideIn(emptyAlbums);
        }
    }

    private void applyArtistFilter() {
        artistItems.clear();
        String q = lower(keyword);
        for (int i = 0; i < allArtistItems.size(); i++) {
            ApiClient.ArtistItem a = allArtistItems.get(i);
            if (q.length() == 0 || match(a.name, q) || match(a.alias, q)) artistItems.add(a);
        }
        artistAdapter.notifyDataSetChanged();
        if (artistItems.size() == 0) {
            if (allArtistItems.size() == 0) {
                ListStatus.showIn(emptyArtists, R.drawable.ic_music, R.string.favorite_artists_empty_hint);
            } else {
                ListStatus.showIn(emptyArtists, R.drawable.ic_search, R.string.no_result);
            }
        } else {
            ListStatus.hideIn(emptyArtists);
        }
    }

    private void applyPlaylistFilter() {
        playlistItems.clear();
        collectedCache.clear();
        String q = lower(keyword);
        for (int i = 0; i < allPlaylistMetas.size(); i++) {
            PlaylistStore.PlaylistMeta m = allPlaylistMetas.get(i);
            if (q.length() > 0 && !match(m.name, q) && !match(m.creator, q)) continue;
            collectedCache.add(m);
            ApiClient.PlaylistItem p = new ApiClient.PlaylistItem();
            p.id = m.id;
            p.name = m.name != null ? m.name : "";
            p.creator = m.creator != null ? m.creator : "";
            p.trackCount = m.trackCount;
            p.coverUrl = m.coverUrl;
            playlistItems.add(p);
        }
        playlistAdapter.notifyDataSetChanged();
        if (playlistItems.size() == 0) {
            if (allPlaylistMetas.size() == 0) {
                ListStatus.showIn(emptyPlaylists, R.drawable.ic_music, R.string.favorite_playlists_empty_hint);
            } else {
                ListStatus.showIn(emptyPlaylists, R.drawable.ic_search, R.string.no_result);
            }
        } else {
            ListStatus.hideIn(emptyPlaylists);
        }
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(java.util.Locale.US);
    }

    private static boolean match(String text, String q) {
        return text != null && text.toLowerCase(java.util.Locale.US).indexOf(q) >= 0;
    }

    private void playSong(Song song) {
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

        for (Song s : favoriteSongs) {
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

        for (int i = 0; i < favoriteSongs.size(); i++) {
            if (favoriteSongs.get(i).getId() == song.getId()) {
                intent.putExtra("current_index", i);
                break;
            }
        }

        intent.putExtra("auto_play", true);
        startActivity(intent);
    }
}
