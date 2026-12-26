package com.crmusic.legacy;

import com.crmusic.legacy.util.ThemeColors;
import com.crmusic.legacy.util.ListStatus;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import com.crmusic.legacy.util.ThemeManager;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.crmusic.legacy.adapter.DownloadCardAdapter;
import com.crmusic.legacy.util.CRDownloadManager;

import java.util.ArrayList;

public class DownloadActivity extends BaseActivity implements DownloadCardAdapter.OnItemActionListener {

    private ListView fileList;
    private com.crmusic.legacy.util.MiniPlayerBar miniBar;
    private DownloadCardAdapter adapter;
    private ArrayList<CRDownloadManager.DownloadedSong> songs;

    private final ArrayList<CRDownloadManager.DownloadedSong> allSongs =
            new ArrayList<CRDownloadManager.DownloadedSong>();
    private final java.util.ArrayList<String> allFolders = new java.util.ArrayList<String>();
    private String keyword = "";
    private com.crmusic.legacy.util.TitleSearchBar searchBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_downloads);
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        fileList = (ListView) findViewById(R.id.file_list);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });
        ((com.crmusic.legacy.widget.TransitionButton) findViewById(R.id.btn_back)).setColorFilter(
                new PorterDuffColorFilter(ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));

        ImageView btnMore = (ImageView) findViewById(R.id.btn_more);
        btnMore.setVisibility(View.VISIBLE);
        btnMore.setColorFilter(new PorterDuffColorFilter(ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));
        btnMore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {

                if (currentTab >= 1) addLocalFolder();
                else showMoreDialog();
            }
        });

        songs = new ArrayList<CRDownloadManager.DownloadedSong>();
        adapter = new DownloadCardAdapter(this, songs, this);
        folderPaths = new java.util.ArrayList<String>();
        folderAdapter = new android.widget.ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_1, folderPaths);
        fileList.setAdapter(adapter);
        miniBar = com.crmusic.legacy.util.MiniPlayerBar.install(this, fileList);

        searchBar = com.crmusic.legacy.util.TitleSearchBar.install(this,
                new com.crmusic.legacy.util.TitleSearchBar.Listener() {
                    @Override
                    public void onQueryChanged(String k) {
                        keyword = k == null ? "" : k;
                        applyFilter();
                    }
                });
        if (searchBar != null) searchBar.setTitle(getString(R.string.local_downloads));

        applyTabStyles();
        findViewById(R.id.tab_downloaded).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { switchTab(0); }
        });
        findViewById(R.id.tab_local).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { switchTab(1); }
        });

        fileList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {

                if (currentTab == 1 && currentFolder == null) {
                    if (position >= 0 && position < folderPaths.size()) {
                        currentFolder = folderPaths.get(position);
                        currentTab = 2;
                        loadSongs();
                    }
                    return;
                }
                CRDownloadManager.DownloadedSong song = adapter.getItem(position);
                if (song.mp3File != null && song.mp3File.exists() && song.mp3File.length() > 0) {
                    playSong(song);
                }
            }
        });
        fileList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {

                if (currentTab == 1 && currentFolder == null) {
                    if (position >= 0 && position < folderPaths.size()) {
                        showFolderMenu(folderPaths.get(position));
                    }
                    return true;
                }
                CRDownloadManager.DownloadedSong ds = adapter.getItem(position);
                if (ds == null || ds.songId <= 0) return true;

                com.crmusic.legacy.model.Song song = new com.crmusic.legacy.model.Song(
                        ds.songId, ds.name, ds.artist, "");
                com.crmusic.legacy.util.SongMenuHelper.showMenu(
                        DownloadActivity.this, song, null, new Runnable() {
                            @Override
                            public void run() {
                                loadSongs();
                            }
                        });
                return true;
            }
        });

    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeManager.refreshIfChanged(this);
        if (miniBar != null) miniBar.onResume();
        if (com.crmusic.legacy.util.CRDownloadManager.needsWritePermission(this)) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 100);
            return;
        }
        loadSongs();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (miniBar != null) miniBar.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        com.crmusic.legacy.util.SongMenuHelper.onPermissionResult(this, requestCode, grantResults);
        if (requestCode == 100) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadSongs();
            } else {
                new AlertDialog.Builder(this)
                    .setTitle("需要存储权限")
                    .setMessage("请在设置中手动开启存储权限，否则无法查看本地下载")
                    .setPositiveButton("去设置", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            Intent intent = new Intent("android.settings.APPLICATION_DETAILS_SETTINGS",
                                    Uri.parse("package:" + getPackageName()));
                            startActivity(intent);
                        }
                    })
                    .setNegativeButton("返回", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) { finish(); }
                    })
                    .setCancelable(false)
                    .show();
            }
        }
    }

    private int currentTab = 0;
    private static final int REQ_TREE = 9001;

    private java.util.ArrayList<String> folderPaths;
    private android.widget.ArrayAdapter<String> folderAdapter;

    private String currentFolder = null;

    private void applyTabStyles() {
        TextView a = (TextView) findViewById(R.id.tab_downloaded);
        TextView b = (TextView) findViewById(R.id.tab_local);
        if (a == null || b == null) return;
        int accent = ThemeColors.get(this, R.attr.accent);
        int secondary = ThemeColors.get(this, R.attr.textSecondary);
        a.setTextColor(currentTab == 0 ? accent : secondary);
        b.setTextColor(currentTab == 1 ? accent : secondary);
        a.setTypeface(null, currentTab == 0 ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        b.setTypeface(null, currentTab == 1 ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }

    private void switchTab(int tab) {
        if (currentTab == tab) return;
        currentTab = tab;
        applyTabStyles();
        loadSongs();
    }

    private void addLocalFolder() {
        if (!com.crmusic.legacy.util.DirPicker.canUseSystemPicker(this)) {
            showManualDirInput();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.add_local_folder)
                .setItems(new String[]{
                        getString(R.string.pick_from_fm),
                        getString(R.string.pick_by_manual)
                }, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            openTreePicker();
                        } else {
                            showManualDirInput();
                        }
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private void openTreePicker() {
        try {
            android.content.Intent i = new android.content.Intent(
                    android.content.Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, REQ_TREE);
        } catch (Throwable t) {
            showManualDirInput();
        }
    }

    private void showManualDirInput() {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint(R.string.enter_dir_path);
        input.setText(android.os.Environment.getExternalStorageDirectory().getAbsolutePath() + "/Music");
        new AlertDialog.Builder(this)
                .setTitle(R.string.pick_by_manual)
                .setView(input)
                .setPositiveButton(getString(R.string.confirm), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String path = input.getText().toString().trim();
                        if (path.length() == 0) return;
                        java.io.File dir = new java.io.File(path);
                        if (!dir.exists() || !dir.isDirectory()) {
                            Toast.makeText(DownloadActivity.this, R.string.path_invalid,
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        com.crmusic.legacy.util.LocalLibrary.addFolder(DownloadActivity.this, path);
                        Toast.makeText(DownloadActivity.this,
                                getString(R.string.add_local_folder) + ": " + path,
                                Toast.LENGTH_SHORT).show();
                        currentTab = 1;
                        applyTabStyles();
                        loadSongs();
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private String treeUriToPath(android.net.Uri uri) {
        try {
            String docId = android.provider.DocumentsContract.getTreeDocumentId(uri);
            if (docId == null) return null;
            String[] parts = docId.split(":");
            String type = parts[0];
            String rel = parts.length > 1 ? parts[1] : "";
            String root;
            if ("primary".equalsIgnoreCase(type)) {
                root = android.os.Environment.getExternalStorageDirectory().getAbsolutePath();
            } else {
                root = "/storage/" + type;
            }
            return rel.length() == 0 ? root : (root + "/" + rel);
        } catch (Throwable t) {
            return null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_TREE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            String path = treeUriToPath(data.getData());
            if (path == null) {
                Toast.makeText(this, "无法识别所选文件夹", Toast.LENGTH_LONG).show();
                return;
            }
            com.crmusic.legacy.util.LocalLibrary.addFolder(this, path);
            Toast.makeText(this, "已加入: " + path, Toast.LENGTH_SHORT).show();
            currentTab = 1;
            applyTabStyles();
            loadSongs();
        }
    }

    private void loadSongs() {
        songs.clear();
        folderPaths.clear();
        allSongs.clear();
        allFolders.clear();

        if (currentTab == 0) {

            allSongs.addAll(CRDownloadManager.listDownloadedSongs(this));
            fileList.setAdapter(adapter);
        } else if (currentTab == 1) {

            currentFolder = null;
            allFolders.addAll(com.crmusic.legacy.util.LocalLibrary.getFolders(this));
            fileList.setAdapter(folderAdapter);
        } else {

            java.util.ArrayList<com.crmusic.legacy.model.Song> locals =
                    com.crmusic.legacy.util.LocalLibrary.scanFolder(currentFolder);
            for (com.crmusic.legacy.model.Song s : locals) {
                CRDownloadManager.DownloadedSong d = new CRDownloadManager.DownloadedSong();
                d.songId = s.getId();
                d.name = s.getName() == null ? "" : s.getName();
                d.artist = "本地";
                String p = s.getSongUrl() != null && s.getSongUrl().startsWith("file://")
                        ? s.getSongUrl().substring(7) : null;
                if (p != null) d.mp3File = new java.io.File(p);
                if (s.getLyricsUrl() != null && s.getLyricsUrl().startsWith("file://")) {
                    d.lrcFile = new java.io.File(s.getLyricsUrl().substring(7));
                    d.hasLrc = true;
                }
                if (s.getCoverUrl() != null && s.getCoverUrl().startsWith("file://")) {
                    d.jpgFile = new java.io.File(s.getCoverUrl().substring(7));
                    d.hasCover = true;
                }
                d.complete = true;
                allSongs.add(d);
            }
            fileList.setAdapter(adapter);
        }

        applyFilter();
    }

    private void applyFilter() {
        String q = keyword == null ? "" : keyword.toLowerCase(java.util.Locale.US);
        boolean folderView = (currentTab == 1 && currentFolder == null);

        if (folderView) {
            folderPaths.clear();
            for (int i = 0; i < allFolders.size(); i++) {
                String p = allFolders.get(i);
                if (q.length() == 0
                        || (p != null && p.toLowerCase(java.util.Locale.US).indexOf(q) >= 0)) {
                    folderPaths.add(p);
                }
            }
            folderAdapter.notifyDataSetChanged();
        } else {
            songs.clear();
            for (int i = 0; i < allSongs.size(); i++) {
                CRDownloadManager.DownloadedSong d = allSongs.get(i);
                if (q.length() == 0 || matches(d, q)) songs.add(d);
            }
            adapter.updateData(songs);
        }

        boolean hasSource = folderView ? allFolders.size() > 0 : allSongs.size() > 0;
        boolean empty = folderView ? folderPaths.isEmpty() : songs.isEmpty();
        if (empty) {
            fileList.setVisibility(View.GONE);
            if (hasSource) {

                ListStatus.show(this, R.drawable.ic_search, R.string.no_result);
            } else {
                int text = currentTab == 0 ? R.string.empty_downloads : currentTab == 1
                        ? R.string.folder_list_empty_hint : R.string.folder_tracks_empty_hint;
                int icon = R.drawable.ic_music;
                if (currentTab == 2 && currentFolder != null) {
                    java.io.File folder = new java.io.File(currentFolder);
                    if (!folder.isDirectory() || !folder.canRead()) {
                        text = R.string.folder_unavailable_hint;
                        icon = R.drawable.ic_info;
                    }
                }
                ListStatus.show(this, icon, text);
            }
        } else {
            fileList.setVisibility(View.VISIBLE);
            ListStatus.hide(this);
        }
    }

    private static boolean matches(CRDownloadManager.DownloadedSong d, String q) {
        if (d == null) return false;
        if (d.name != null && d.name.toLowerCase(java.util.Locale.US).indexOf(q) >= 0) return true;
        return d.artist != null && d.artist.toLowerCase(java.util.Locale.US).indexOf(q) >= 0;
    }

    private boolean handleBack() {
        if (searchBar != null && searchBar.handleBack()) return true;

        if (currentTab == 2 && currentFolder != null) {
            currentTab = 1;
            currentFolder = null;
            applyTabStyles();
            loadSongs();
            return true;
        }
        return false;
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

    private void showFolderMenu(final String path) {
        new AlertDialog.Builder(this)
                .setTitle(path)
                .setItems(new String[]{getString(R.string.remove_folder)}, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        com.crmusic.legacy.util.LocalLibrary.removeFolder(DownloadActivity.this, path);
                        Toast.makeText(DownloadActivity.this,
                                getString(R.string.remove_folder) + ": " + path,
                                Toast.LENGTH_SHORT).show();
                        loadSongs();
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private void playSong(CRDownloadManager.DownloadedSong song) {

        boolean fileOk = song.mp3File != null && song.mp3File.exists() && song.mp3File.length() > 0;
        String playUrl = fileOk
                ? "file://" + song.mp3File.getAbsolutePath()
                : (song.songId > 0
                        ? new com.crmusic.legacy.model.Song(song.songId, "", "", "").getPlayUrl()
                        : "");
        String coverUrl = (song.jpgFile != null && song.jpgFile.exists())
                ? "file://" + song.jpgFile.getAbsolutePath() : "";

        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("song_id", song.songId);
        intent.putExtra("song_name", song.name);
        intent.putExtra("song_artist", song.artist);
        intent.putExtra("cover_url", coverUrl);
        intent.putExtra("play_url", playUrl);

        ArrayList<Long> songIds = new ArrayList<Long>();
        ArrayList<String> songNames = new ArrayList<String>();
        ArrayList<String> songArtists = new ArrayList<String>();
        ArrayList<String> coverUrls = new ArrayList<String>();
        ArrayList<String> playUrls = new ArrayList<String>();

        for (CRDownloadManager.DownloadedSong s : songs) {
            boolean ok = s.mp3File != null && s.mp3File.exists() && s.mp3File.length() > 0;
            String u;
            if (ok) {
                u = "file://" + s.mp3File.getAbsolutePath();
            } else if (s.songId > 0) {
                u = new com.crmusic.legacy.model.Song(s.songId, "", "", "").getPlayUrl();
            } else {
                continue;
            }
            songIds.add(s.songId);
            songNames.add(s.name);
            songArtists.add(s.artist);
            coverUrls.add((s.jpgFile != null && s.jpgFile.exists()) ? "file://" + s.jpgFile.getAbsolutePath() : "");
            playUrls.add(u);
        }

        long[] songIdArr = new long[songIds.size()];
        for (int i = 0; i < songIdArr.length; i++) songIdArr[i] = songIds.get(i);
        intent.putExtra("song_ids", songIdArr);
        intent.putStringArrayListExtra("song_names", songNames);
        intent.putStringArrayListExtra("song_artists", songArtists);
        intent.putStringArrayListExtra("cover_urls", coverUrls);
        intent.putStringArrayListExtra("play_urls", playUrls);

        for (int i = 0; i < songIds.size(); i++) {
            if (songIds.get(i) == song.songId) {
                intent.putExtra("current_index", i);
                break;
            }
        }

        startActivity(intent);
    }

    @Override
    public void onPlay(CRDownloadManager.DownloadedSong song) {
        playSong(song);
    }

    @Override
    public void onReDownload(CRDownloadManager.DownloadedSong song) {

        if (song.songId <= 0) {
            Toast.makeText(this, "无法获取到音源，可能无版权或已被下架", Toast.LENGTH_SHORT).show();
            return;
        }
        String url = new com.crmusic.legacy.model.Song(
                song.songId, song.name, song.artist, "").getPlayUrl();
        CRDownloadManager.downloadSongWithDialog(this, url, song.songId,
                song.name, song.artist, "");
    }

    @Override
    public void onDelete(CRDownloadManager.DownloadedSong song) {
        CRDownloadManager.deleteSong(this, song.songId);
        Toast.makeText(this, R.string.local_deleted, Toast.LENGTH_SHORT).show();
        loadSongs();
    }

    private void showMoreDialog() {
        String[] items = new String[]{
                getString(R.string.view_all_files),
                getString(R.string.add_local_folder)
        };
        android.content.DialogInterface.OnClickListener onClick = new android.content.DialogInterface.OnClickListener() {
            @Override
            public void onClick(android.content.DialogInterface dialog, int which) {
                switch (which) {
                    case 0:
                        startActivity(new Intent(DownloadActivity.this, FileListActivity.class));
                        break;
                    case 1:

                        addLocalFolder();
                        break;
                }
            }
        };

        try {
            android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
            builder.setItems(items, onClick);
            builder.show();
        } catch (Throwable t1) {
            try {
                android.app.AlertDialog.Builder retry = new android.app.AlertDialog.Builder(this, android.R.style.Theme_Holo_Light_Dialog);
                retry.setItems(items, onClick);
                retry.show();
            } catch (Throwable t2) {
                Toast.makeText(this, "无法打开菜单", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
