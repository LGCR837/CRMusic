package com.crmusic.legacy;

import com.crmusic.legacy.util.Sdk;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import com.crmusic.legacy.util.CoverPalette;
import android.graphics.Bitmap;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.os.Bundle;
import com.crmusic.legacy.util.ThemeManager;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.crmusic.legacy.adapter.MusicCardAdapter;
import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.db.DatabaseHelper;
import com.crmusic.legacy.model.SearchResult;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.player.MusicPlayerService;
import com.crmusic.legacy.util.CRDownloadManager;
import com.crmusic.legacy.util.ImageLoader;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends BaseActivity {
    private EditText searchInput;
    private android.widget.ImageView searchButton;
    private LinearLayout btnHistory;
    private LinearLayout btnFavorites;
    private LinearLayout btnDownloads;
    private LinearLayout btnSettings;
    private ListView plazaList;
    private ProgressBar loadingBar;
    private TextView errorText;
    private MusicCardAdapter adapter;
    private ArrayList<Song> plazaSongs;
    private int plazaNextOffset;
    private boolean plazaHasMore = false;
    private boolean loadingMore;
    private View loadMoreFooter;

    private boolean hotMode;
    private boolean noneMode;

    private LinearLayout nowPlayingCard;
    private ImageView nowPlayingCover;
    private TextView nowPlayingTitle;
    private TextView nowPlayingArtist;
    private LinearLayout classicCard;
    private ImageView classicCover;
    private TextView classicTitle;
    private TextView classicArtist;
    private View plazaHeader;
    private int plazaPaddingTopBase;

    private boolean roundHome;
    private int roundSidePad;
    private int roundTop;

    private com.crmusic.legacy.widget.MiniGradientDrawable miniBg;
    private final android.os.Handler miniGlowHandler = new android.os.Handler();
    private float miniGlowPhase;
    private long miniGlowLast;
    private final Runnable miniGlowTick = new Runnable() {
        @Override
        public void run() {
            if (miniBg == null) return;
            if (!com.crmusic.legacy.player.MusicPlayerService.isPlayingNow()) {

                miniGlowLast = android.os.SystemClock.elapsedRealtime();
                miniGlowHandler.postDelayed(this, 200);
                return;
            }
            long now = android.os.SystemClock.elapsedRealtime();
            long dt = now - miniGlowLast;
            miniGlowLast = now;
            if (dt <= 0 || dt > 500) dt = 60;
            miniGlowPhase += com.crmusic.legacy.widget.MiniGradientDrawable.glowStep(dt);
            if (miniGlowPhase > 1f) miniGlowPhase -= 1f;
            miniBg.setGlowPhase(miniGlowPhase);
            miniGlowHandler.postDelayed(this, 60);
        }
    };

    private ImageView miniToggle;

    private long miniToggleLockUntil;
    private final android.os.Handler miniStateHandler = new android.os.Handler();
    private final Runnable miniStateTick = new Runnable() {
        @Override
        public void run() {
            syncMiniToggleIcon();
            miniStateHandler.postDelayed(this, 500);
        }
    };

    private float pullStartY;
    private boolean isPulling;

    private void confirmExit() {
        confirmExitDialog(getString(R.string.exit_confirm));
    }

    private void confirmQuitApp() {
        confirmExitDialog(getString(R.string.quit_app_confirm));
    }

    private void confirmExitDialog(CharSequence message) {
        final CharSequence msg = message;
        com.crmusic.legacy.util.SafeDialog.showWith(this,
                new com.crmusic.legacy.util.SafeDialog.Configurer() {
                    @Override
                    public void configure(android.app.AlertDialog.Builder b) {
                        b.setTitle(R.string.exit);
                        b.setMessage(msg);
                        b.setPositiveButton(R.string.exit, new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                doExit();
                            }
                        });
                        b.setNegativeButton(R.string.cancel, null);
                    }
                }, getString(R.string.exit));
    }

    private void doExit() {
        try {
            com.crmusic.legacy.util.RoamEngine.stop();
            stopService(new Intent(this, com.crmusic.legacy.player.MusicPlayerService.class));
        } catch (Throwable ignored) {
        }

        com.crmusic.legacy.player.MusicPlayerService.clearPlaybackState();

        final int pid = android.os.Process.myPid();
        try {
            if (Sdk.VER >= 21) {
                finishAndRemoveTask();
            } else if (Sdk.VER >= 16) {
                finishAffinity();
            }
        } catch (Throwable ignored) {
        }
        if (Sdk.VER >= 16) {

            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    android.os.Process.killProcess(pid);
                }
            }, 300);
        } else {

            android.os.Process.killProcess(pid);
        }
    }

    static boolean backDisabled(android.content.Context c) {
        return c.getSharedPreferences("crmusic_prefs", android.content.Context.MODE_PRIVATE)
                .getBoolean("disable_back", false);
    }

    @Override
    public void onBackPressed() {
        if (backDisabled(this)) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected boolean onBackAction() {
        return backDisabled(this);
    }

    private int currentTab = com.crmusic.legacy.util.BottomNav.TAB_HOME;

    private void switchTab(int tab) {
        switchTab(tab, true);
    }

    private void switchTab(int tab, boolean smooth) {

        if (tab < com.crmusic.legacy.util.BottomNav.TAB_HOME) {
            tab = com.crmusic.legacy.util.BottomNav.TAB_HOME;
        }
        if (tab > com.crmusic.legacy.util.BottomNav.TAB_MINE) {
            tab = com.crmusic.legacy.util.BottomNav.TAB_MINE;
        }
        currentTab = tab;
        com.crmusic.legacy.widget.SwipePager pager =
                (com.crmusic.legacy.widget.SwipePager) findViewById(R.id.swipe_pager);
        if (pager != null) {
            pager.setCurrentItem(tab, smooth);
        }
        com.crmusic.legacy.util.BottomNav.setSelected(this, tab);
        applyTabFocus(tab);
    }

    private void applyTabFocus(int tab) {
        try {
            if (!com.crmusic.legacy.util.KeyMode.isKeyUi(this)) return;
            android.view.ViewGroup home = (android.view.ViewGroup) findViewById(R.id.plaza_list);
            android.view.ViewGroup mine = (android.view.ViewGroup) findViewById(R.id.page_mine);
            boolean homeOn = tab == com.crmusic.legacy.util.BottomNav.TAB_HOME;
            if (home != null) {
                home.setFocusable(homeOn);
                home.setDescendantFocusability(homeOn
                        ? android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS
                        : android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            }
            if (mine != null) {
                mine.setFocusable(false);
                mine.setDescendantFocusability(homeOn
                        ? android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        : android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null) {
            try {
                currentTab = savedInstanceState.getInt("shell_tab", currentTab);
            } catch (Throwable ignored) {

            }
        }

        handleOpenAudio(getIntent());
        com.crmusic.legacy.util.UiScale.apply(this);
        com.crmusic.legacy.api.ApiClient.init(this);
        setContentView(R.layout.activity_main);
        setupRoundHomeMetrics();
        applyRoundMineTitle();
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);

        com.crmusic.legacy.util.ShellTabs.init(this);

        com.crmusic.legacy.widget.SwipePager pager =
                (com.crmusic.legacy.widget.SwipePager) findViewById(R.id.swipe_pager);
        if (pager != null) {
            pager.setOnPageChangedListener(new com.crmusic.legacy.widget.SwipePager.OnPageChanged() {
                @Override
                public void onPageChanged(int index) {
                    currentTab = index;
                    com.crmusic.legacy.util.BottomNav.setSelected(MainActivity.this, index);
                    applyTabFocus(index);
                }
            });
        }
        com.crmusic.legacy.util.BottomNav.bind(this, currentTab,
                new com.crmusic.legacy.util.BottomNav.OnTabSelected() {
                    @Override
                    public void onTabSelected(int tab) { switchTab(tab); }
                });
        switchTab(currentTab, false);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        com.crmusic.legacy.CrashRecorder rec = com.crmusic.legacy.CrashRecorder.getInstance();
        if (rec != null) rec.maybeShowCrashDialog(this);

        plazaList = (ListView) findViewById(R.id.plaza_list);

        LayoutInflater inflater = LayoutInflater.from(this);
        View header = inflater.inflate(R.layout.header_main, plazaList, false);
        plazaHeader = header;
        applyRoundHomeHeader(header);
        plazaPaddingTopBase = plazaList.getPaddingTop();

        plazaList.addHeaderView(header, null, false);

        loadMoreFooter = inflater.inflate(R.layout.item_load_more, plazaList, false);
        loadMoreFooter.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadMorePlaza();
            }
        });
        plazaList.addFooterView(loadMoreFooter, null, false);

        loadMoreFooter.setVisibility(View.GONE);
        android.view.ViewGroup.LayoutParams initLp = loadMoreFooter.getLayoutParams();
        if (initLp != null) initLp.height = 1;

        searchInput = (EditText) header.findViewById(R.id.search_input);
        searchButton = (android.widget.ImageView) header.findViewById(R.id.search_button);

        int accentFilter = com.crmusic.legacy.util.ThemeColors.get(this, R.attr.accent);
        accentFilter = (accentFilter & 0x00FFFFFF) | 0xCC000000;
        searchButton.setColorFilter(new android.graphics.PorterDuffColorFilter(
                accentFilter, android.graphics.PorterDuff.Mode.SRC_IN));
        btnHistory = (LinearLayout) findViewById(R.id.btn_history);
        btnFavorites = (LinearLayout) findViewById(R.id.btn_favorites);
        LinearLayout btnPlaylists = (LinearLayout) findViewById(R.id.btn_playlists);
        btnDownloads = (LinearLayout) findViewById(R.id.btn_downloads);
        btnSettings = (LinearLayout) findViewById(R.id.row_settings);

        final android.widget.ImageView btnExit = (android.widget.ImageView) header.findViewById(R.id.btn_exit);
        if (btnExit != null) {
            boolean showExit = getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                    .getBoolean("exit_button", false);
            btnExit.setVisibility(showExit ? View.VISIBLE : View.GONE);

            btnExit.setColorFilter(new android.graphics.PorterDuffColorFilter(
                    com.crmusic.legacy.util.ThemeColors.get(this, R.attr.accent, 0xFF3D2855),
                    android.graphics.PorterDuff.Mode.SRC_IN));
            btnExit.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { confirmExit(); }
            });
        }

        nowPlayingCard = (LinearLayout) findViewById(R.id.now_playing_card);
        nowPlayingCover = (ImageView) findViewById(R.id.now_playing_cover);
        nowPlayingTitle = (TextView) findViewById(R.id.now_playing_title);
        nowPlayingArtist = (TextView) findViewById(R.id.now_playing_artist);
        classicCard = (LinearLayout) header.findViewById(R.id.now_playing_classic_card);
        classicCover = (ImageView) header.findViewById(R.id.now_playing_classic_cover);
        classicTitle = (TextView) header.findViewById(R.id.now_playing_classic_title);
        classicArtist = (TextView) header.findViewById(R.id.now_playing_classic_artist);
        if (classicCard != null) {
            classicCard.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { openPlayer(); }
            });
        }
        setupMiniPlayer();
        applyMineBottomInset();

        Animation fadeAnim = AnimationUtils.loadAnimation(this, R.anim.fade_in);
        btnHistory.startAnimation(fadeAnim);
        btnFavorites.startAnimation(fadeAnim);
        btnDownloads.startAnimation(fadeAnim);
        btnSettings.startAnimation(fadeAnim);

        loadingBar = (ProgressBar) header.findViewById(R.id.loading_bar);
        com.crmusic.legacy.util.LoadingSpinner.apply(loadingBar);
        errorText = (TextView) header.findViewById(R.id.error_text);

        plazaSongs = new ArrayList<Song>();
        adapter = new MusicCardAdapter(this, plazaSongs);

        applyHomeMode();
        plazaList.setAdapter(adapter);

        searchButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String keyword = searchInput.getText().toString().trim();
                Intent intent = new Intent(MainActivity.this, SearchActivity.class);
                if (keyword.length() > 0) intent.putExtra("keyword", keyword);
                startActivity(intent);
            }
        });

        searchInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                searchButton.performClick();
                return true;
            }
        });

        btnHistory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, HistoryActivity.class));
            }
        });
        btnFavorites.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, FavoritesActivity.class));
            }
        });
        if (btnPlaylists != null) {
            btnPlaylists.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, PlaylistsActivity.class));
                }
            });
        }
        btnDownloads.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, DownloadActivity.class));
            }
        });
        android.widget.LinearLayout btnRoam =
                (android.widget.LinearLayout) findViewById(R.id.btn_roam);
        if (btnRoam != null) {
            btnRoam.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    com.crmusic.legacy.util.RoamEngine.startFromMine(MainActivity.this);
                }
            });
        }
        View btnQuitApp = findViewById(R.id.btn_quit_app);
        if (btnQuitApp != null) {
            btnQuitApp.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmQuitApp();
                }
            });
        }
        btnSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });

        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        String updateMode = prefs.getString("auto_update_mode", "startup");
        if ("startup".equals(updateMode)) {
            checkAutoUpdate();
        }

        nowPlayingCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPlayer();
            }
        });

        plazaList.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position < 1 || position - 1 >= adapter.getCount()) return;
                Song song = adapter.getItem(position - 1);
                if (song == null) return;
                playSong(song);
            }
        });
        plazaList.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position < 1) return true;
                if (position - 1 >= adapter.getCount()) return true;
                Song song = adapter.getItem(position - 1);
                if (song == null || song.getId() == 0) return true;
                com.crmusic.legacy.util.SongMenuHelper.showMenu(MainActivity.this, song, null);
                return true;
            }
        });

        setupPullToRefresh();
        requestStoragePermission();
        requestNotificationPermission();
        setupKeyNavigation();
        loadPlaza();
    }

    private void setupKeyNavigation() {
        if (plazaList == null) return;
        com.crmusic.legacy.util.FocusUtil.setListKeyListener(plazaList,
                new android.view.View.OnKeyListener() {
                    @Override
                    public boolean onKey(View v, int keyCode, android.view.KeyEvent e) {
                        if (e == null || e.getAction() != android.view.KeyEvent.ACTION_DOWN) {
                            return false;
                        }
                        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) {
                            int pos = plazaList.getSelectedItemPosition();
                            if (pos <= plazaList.getHeaderViewsCount()) {
                                View t = searchInput != null ? searchInput : searchButton;
                                if (t != null && t.getVisibility() == View.VISIBLE) {
                                    t.requestFocus();
                                    return true;
                                }
                            }
                        } else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) {
                            int songs = adapter != null ? adapter.getCount() : 0;
                            int pos = plazaList.getSelectedItemPosition();
                            if (songs <= 0 || pos >= songs) {
                                View t = null;
                                if (nowPlayingCard != null
                                        && nowPlayingCard.getVisibility() == View.VISIBLE
                                        && miniToggle != null) {
                                    t = miniToggle;
                                }
                                if (t == null) t = findViewById(R.id.nav_home);
                                if (t != null && t.getVisibility() == View.VISIBLE) {
                                    t.requestFocus();
                                    return true;
                                }
                            }
                        }
                        return false;
                    }
                });
        View.OnKeyListener downToList = new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, android.view.KeyEvent e) {
                if (e != null && e.getAction() == android.view.KeyEvent.ACTION_DOWN
                        && keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) {
                    plazaList.requestFocus();
                    if (adapter != null && adapter.getCount() > 0) {
                        plazaList.setSelection(1);
                    }
                    return true;
                }
                return false;
            }
        };
        if (searchInput != null) searchInput.setOnKeyListener(downToList);
        if (searchButton != null) searchButton.setOnKeyListener(downToList);
        applyTabFocus(currentTab);
        com.crmusic.legacy.util.FocusUtil.applyToActivity(this);
        getWindow().getDecorView().post(new Runnable() {
            @Override
            public void run() {
                com.crmusic.legacy.util.FocusUtil.applyToActivity(MainActivity.this);
                applyTabFocus(currentTab);
                if (com.crmusic.legacy.util.KeyMode.isKeyUi(MainActivity.this)
                        && getCurrentFocus() == null) {
                    if (currentTab == com.crmusic.legacy.util.BottomNav.TAB_HOME) {
                        plazaList.requestFocus();
                    } else {
                        View mineRoot = findViewById(R.id.page_mine);
                        if (mineRoot == null
                                || !com.crmusic.legacy.util.FocusUtil.focusFirst(mineRoot)) {
                            com.crmusic.legacy.util.FocusUtil.ensureFocus(MainActivity.this);
                        }
                    }
                }
            }
        });
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();

        com.crmusic.legacy.util.ImageLoader.trimMemory();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        try {
            outState.putInt("shell_tab", currentTab);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopMiniGlow();
        if (miniBg != null) {
            miniBg.release();
            miniBg = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopMiniGlow();
        miniStateHandler.removeCallbacks(miniStateTick);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeManager.refreshIfChanged(this);
        applyMiniBarStyle();
        updateNowPlayingCard();
        showMiniCard();
        miniStateHandler.removeCallbacks(miniStateTick);
        miniStateHandler.post(miniStateTick);
        requestStoragePermission();

        boolean wasHot = hotMode;
        boolean wasNone = noneMode;
        applyHomeMode();
        if (wasHot != hotMode || wasNone != noneMode) {
            loadPlaza();
        }
        handleDeepLink(getIntent());
    }

    private void handleDeepLink(android.content.Intent intent) {
        if (intent == null || intent.getData() == null) return;
        android.net.Uri uri = intent.getData();
        if (!"crmusic".equals(uri.getScheme())) return;
        if (!"song".equals(uri.getHost())) return;
        String path = uri.getPath();
        long songId = 0;
        try {
            if (path != null && path.length() > 1) {
                songId = Long.parseLong(path.substring(1));
            }
        } catch (Throwable ignored) {
        }
        if (songId <= 0) return;

        String handledKey = "deeplink_handled_" + songId;
        if (intent.getBooleanExtra(handledKey, false)) return;
        intent.putExtra(handledKey, true);

        final long fSongId = songId;
        final android.content.Context ctx = this;
        new Thread(new Runnable() {
            @Override
            public void run() {

                String[] info = null;
                try {
                    info = com.crmusic.legacy.api.ApiClient.fetchSongInfo(fSongId);
                } catch (Throwable ignored) {
                }
                final String name = (info != null && info[0] != null && info[0].length() > 0)
                        ? info[0] : ("歌曲 " + fSongId);
                final String artist = info != null ? info[1] : "";
                final String cover = info != null ? info[2] : "";

                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {

                        String playUrl = com.crmusic.legacy.api.ApiClient.getBaseUrl()
                                + "/v1/music/url/?id=" + fSongId;
                        try {
                            playUrl = com.crmusic.legacy.util.AudioQuality.applyBr(playUrl,
                                    com.crmusic.legacy.util.AudioQuality.getPlay(ctx));
                        } catch (Throwable ignored) {
                        }
                        android.content.Intent it = new android.content.Intent(ctx, PlayerActivity.class);
                        it.putExtra("song_id", fSongId);
                        it.putExtra("song_name", name);
                        it.putExtra("song_artist", artist);
                        it.putExtra("cover_url", cover);
                        it.putExtra("play_url", playUrl);
                        it.putExtra("song_ids", new long[]{fSongId});
                        it.putStringArrayListExtra("song_names",
                                new java.util.ArrayList<String>(java.util.Collections.singletonList(name)));
                        it.putStringArrayListExtra("song_artists",
                                new java.util.ArrayList<String>(java.util.Collections.singletonList(artist)));
                        it.putStringArrayListExtra("cover_urls",
                                new java.util.ArrayList<String>(java.util.Collections.singletonList(cover)));
                        it.putStringArrayListExtra("play_urls",
                                new java.util.ArrayList<String>(java.util.Collections.singletonList(playUrl)));
                        it.putExtra("current_index", 0);
                        it.putExtra("auto_play", true);
                        startActivity(it);
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOpenAudio(intent);
    }

    private void handleOpenAudio(android.content.Intent intent) {
        try {
            if (intent == null || !android.content.Intent.ACTION_VIEW.equals(intent.getAction())) return;
            android.net.Uri data = intent.getData();
            if (data == null) return;

            String scheme = data.getScheme();
            if ("crmusic".equals(scheme)) return;
            String path = resolveAudioPath(data);
            if (path == null) {
                android.widget.Toast.makeText(this, "无法读取该文件",
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            java.io.File f = new java.io.File(path);
            if (!f.exists()) {
                android.widget.Toast.makeText(this, "文件不存在", android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            com.crmusic.legacy.model.Song s = com.crmusic.legacy.util.LocalLibrary.toSong(f);
            if (s == null) return;

            String name = s.getName() == null ? "" : s.getName();
            String artist = s.getOwnerName() == null ? "" : s.getOwnerName();
            String cover = s.getCoverUrl() == null ? "" : s.getCoverUrl();
            String playUrl = s.getSongUrl();

            android.content.Intent it = new android.content.Intent(this, PlayerActivity.class);
            it.putExtra("song_id", s.getId());
            it.putExtra("song_name", name);
            it.putExtra("song_artist", artist);
            it.putExtra("cover_url", cover);
            it.putExtra("play_url", playUrl);
            it.putExtra("song_ids", new long[]{s.getId()});
            it.putStringArrayListExtra("song_names",
                    new java.util.ArrayList<String>(java.util.Collections.singletonList(name)));
            it.putStringArrayListExtra("song_artists",
                    new java.util.ArrayList<String>(java.util.Collections.singletonList(artist)));
            it.putStringArrayListExtra("cover_urls",
                    new java.util.ArrayList<String>(java.util.Collections.singletonList(cover)));
            it.putStringArrayListExtra("play_urls",
                    new java.util.ArrayList<String>(java.util.Collections.singletonList(playUrl)));
            it.putExtra("current_index", 0);
            it.putExtra("auto_play", true);
            startActivity(it);
        } catch (Throwable t) {
            android.util.Log.w("CRMusic", "handleOpenAudio failed: " + t);
        }
    }

    private String resolveAudioPath(android.net.Uri uri) {
        try {
            if ("file".equals(uri.getScheme())) return uri.getPath();
            android.database.Cursor c = getContentResolver().query(uri,
                    new String[]{android.provider.MediaStore.MediaColumns.DATA}, null, null, null);
            if (c != null) {
                try {
                    if (c.moveToFirst()) {
                        int idx = c.getColumnIndex(android.provider.MediaStore.MediaColumns.DATA);
                        if (idx >= 0) {
                            String p = c.getString(idx);
                            if (p != null && p.length() > 0) return p;
                        }
                    }
                } finally {
                    c.close();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static final int REQ_STORAGE = 100;
    private static final int REQ_NOTIFY = 101;
    private boolean notifyPermissionAsked = false;
    private static final int MAX_STORAGE_REQUEST = 2;
    private int storageRequestCount = 0;
    private boolean storageDialogShown = false;

    private void requestNotificationPermission() {
        if (Sdk.VER < 33) return;
        if (notifyPermissionAsked) return;
        notifyPermissionAsked = true;
        try {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED) return;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
        } catch (Throwable ignored) {
        }
    }

    private void requestStoragePermission() {

        if (!com.crmusic.legacy.util.CRDownloadManager.needsWritePermission(this)) return;

        if (shouldShowRequestPermissionRationale(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            if (storageDialogShown) return;
            storageDialogShown = true;
            new AlertDialog.Builder(this)
                .setTitle("需要存储权限")
                .setMessage("用于读取本地下载的歌曲文件，否则无法显示下载列表和播放本地歌曲")
                .setPositiveButton("授权", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
                    }
                })
                .setNegativeButton("跳过", null)
                .show();
        } else {
            if (storageRequestCount >= MAX_STORAGE_REQUEST) return;
            storageRequestCount++;
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
        }
    }

    private void checkAutoUpdate() {
        checkAutoUpdateInternal(this, false);
    }

    public static void checkAutoUpdateInternal(final Activity host, final boolean force) {
        checkAutoUpdateInternal(host, force, false);
    }

    public static void checkUpdateManually(final Activity host) {
        Toast.makeText(host, R.string.checking_update, Toast.LENGTH_SHORT).show();
        checkAutoUpdateInternal(host, false, true);
    }

    private static void checkAutoUpdateInternal(final Activity host, final boolean force,
                                                final boolean manual) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection conn = null;
                try {
                    String updateUrl = com.crmusic.legacy.api.ApiClient.forceHttps(ApiClient.getStartUrl() + "/update.json");
                    URL url = new URL(updateUrl);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(10000);
                    conn.setRequestProperty("User-Agent", ApiClient.getUserAgent());
                    final int code = conn.getResponseCode();
                    if (code != 200) {
                        if (force) {
                            host.runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    Toast.makeText(host,
                                            "拉取 update.json 失败(HTTP " + code + ")", Toast.LENGTH_LONG).show();
                                }
                            });
                        }
                        return;
                    }

                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) sb.append(line);
                    reader.close();

                    JSONObject json = new JSONObject(sb.toString());
                    final String version = json.optString("version", "");
                    final String title = json.optString("title", "");
                    final String message = json.optString("message", "");
                    final String apk = json.optString("apk", "");

                    String apkUrlRaw = json.optString("apk_url", "");
                    final String apkUrlFinal;
                    if (apkUrlRaw.startsWith("http://") || apkUrlRaw.startsWith("https://")) {
                        apkUrlFinal = apkUrlRaw;
                    } else if (apkUrlRaw.length() > 0) {
                        apkUrlFinal = ApiClient.forceHttps(
                                ApiClient.getStartUrl() + "/" + apkUrlRaw);
                    } else {
                        apkUrlFinal = ApiClient.getStartUrl() + "/" + apk;
                    }

                    int serverCode = json.optInt("code", 0);
                    int localCode = localVersionCode(host);
                    String localVersion = localVersionName(host);
                    boolean hasUpdate;
                    if (force) {
                        hasUpdate = true;
                    } else if (serverCode > 0 && localCode > 0) {
                        hasUpdate = serverCode > localCode;
                    } else {
                        hasUpdate = com.crmusic.legacy.util.VersionCompat.isNewer(version, localVersion);
                    }

                    final JSONArray anns = json.optJSONArray("announcements");
                    if (hasUpdate) {
                        final boolean fHas = hasUpdate;
                        final String fApkUrl = apkUrlFinal;
                        host.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (host.isFinishing()) return;
                                showUpdateDialogThenAnnouncement(host, version, title, message, apk,
                                        fHas, fApkUrl, anns);
                            }
                        });
                    } else if (force) {
                        host.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {

                                Toast.makeText(host, "已是最新版本", Toast.LENGTH_SHORT).show();
                            }
                        });
                    } else if (manual) {

                        host.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(host, R.string.already_latest, Toast.LENGTH_SHORT).show();
                            }
                        });
                    } else {

                        host.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (host.isFinishing()) return;
                                showAnnouncements(host, anns);
                            }
                        });
                    }
                } catch (Exception e) {
                    if (manual) {
                        host.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(host, R.string.update_error, Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        }).start();
    }

    private static void showUpdateDialogThenAnnouncement(final Activity host, final String version,
                                                         String title, String message, final String apk,
                                                         final boolean hasUpdate, final String apkUrl,
                                                         final JSONArray announcements) {
        try {
            buildUpdateDialog(host, title, message, apkUrl, 0, new Runnable() {
                @Override
                public void run() { showAnnouncements(host, announcements); }
            }).show();
        } catch (Throwable t1) {
            try {
                buildUpdateDialog(host, title, message, apkUrl,
                        android.R.style.Theme_Holo_Light_Dialog, new Runnable() {
                    @Override
                    public void run() { showAnnouncements(host, announcements); }
                }).show();
            } catch (Throwable t2) {
                Toast.makeText(host, "无法打开更新提示", Toast.LENGTH_SHORT).show();
                showAnnouncements(host, announcements);
            }
        }
    }

    private static final String PREF_ACK_ANNOUNCEMENT = "announcement_ack_id";

    private static void showAnnouncements(final Activity host, final JSONArray anns) {
        showAnnouncementsInternal(host, anns, false);
    }

    private static void showAnnouncementsInternal(final Activity host, final JSONArray anns,
                                                  final boolean history) {
        if (anns == null || anns.length() == 0) return;
        try {
            final SharedPreferences prefs = host.getSharedPreferences("crmusic_prefs", Context.MODE_PRIVATE);
            final int acked = prefs.getInt(PREF_ACK_ANNOUNCEMENT, 0);

            final ArrayList<JSONObject> list = new ArrayList<JSONObject>();
            int maxId = 0;
            for (int i = 0; i < anns.length(); i++) {
                JSONObject a = anns.optJSONObject(i);
                if (a == null) continue;
                int id = a.optInt("id", 0);
                String content = a.optString("content", "");
                if (id <= 0 || content.length() == 0) continue;
                if (!history && id <= acked) continue;
                list.add(a);
                if (id > maxId) maxId = id;
            }
            if (list.size() == 0) return;

            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < list.size(); i++) {
                JSONObject a = list.get(i);
                if (i > 0) sb.append("\n\n");
                sb.append(a.optString("content", ""));
                String date = a.optString("date", "");
                if (date.length() > 0) sb.append("\n").append(date);
            }

            final int finalMaxId = maxId;
            final AlertDialog.Builder b;
            if (history) {

                b = new AlertDialog.Builder(host)
                        .setTitle(R.string.announcement_history)
                        .setMessage(sb.toString())
                        .setPositiveButton(R.string.announcement_close, null);
            } else {

                b = new AlertDialog.Builder(host)
                        .setTitle(R.string.announcement_title)
                        .setNegativeButton(R.string.announcement_later, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {

                            }
                        })
                        .setPositiveButton(R.string.announcement_ack, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                prefs.edit().putInt(PREF_ACK_ANNOUNCEMENT, finalMaxId).commit();
                            }
                        })
                        .setNeutralButton(R.string.announcement_history, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {

                                prefs.edit().putInt(PREF_ACK_ANNOUNCEMENT, finalMaxId).commit();
                                showAnnouncementsInternal(host, anns, true);
                            }
                        });
            }
            try {
                b.setMessage(sb.toString()).show();
            } catch (Throwable t) {

                Toast.makeText(host,
                        host.getString(R.string.announcement_title) + ": " + sb.substring(0,
                                Math.min(sb.length(), 300)),
                        Toast.LENGTH_LONG).show();
                if (!history) prefs.edit().putInt(PREF_ACK_ANNOUNCEMENT, finalMaxId).commit();
            }
        } catch (Throwable ignored) {
        }
    }

    public static void showAnnouncementHistory(final Activity host) {
        Toast.makeText(host, "正在拉取公告…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String annsRaw = null;
                HttpURLConnection conn = null;
                try {
                    String url = com.crmusic.legacy.api.ApiClient.forceHttps(
                            com.crmusic.legacy.api.ApiClient.getStartUrl() + "/update.json");
                    conn = (HttpURLConnection) new URL(url).openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(10000);
                    conn.setRequestProperty("User-Agent", com.crmusic.legacy.api.ApiClient.getUserAgent());
                    if (conn.getResponseCode() == 200) {
                        BufferedReader reader = new BufferedReader(
                                new InputStreamReader(conn.getInputStream(), "UTF-8"));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) sb.append(line);
                        reader.close();
                        JSONObject json = new JSONObject(sb.toString());
                        JSONArray arr = json.optJSONArray("announcements");
                        if (arr != null && arr.length() > 0) annsRaw = arr.toString();
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }
                if (annsRaw == null) {
                    host.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(host, "公告拉取失败, 请检查网络", Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }
                JSONArray anns;
                try { anns = new JSONArray(annsRaw); } catch (Throwable t) { return; }
                final JSONArray fAnns = anns;
                host.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        showAnnouncementsInternal(host, fAnns, true);
                    }
                });
            }
        }).start();
    }

    private static String localVersionName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "";
        }
    }

    private static int localVersionCode(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        com.crmusic.legacy.util.SongMenuHelper.onPermissionResult(this, requestCode, grantResults);
        if (requestCode == REQ_STORAGE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadPlaza();
            }

        }
    }

    private void setupMiniPlayer() {
        if (nowPlayingCard == null) return;
        int bg = com.crmusic.legacy.util.ThemeColors.get(this, R.attr.cardBg);
        int edge = com.crmusic.legacy.util.ThemeColors.get(this, R.attr.divider);
        miniBg = new com.crmusic.legacy.widget.MiniGradientDrawable(bg, edge);
        miniBg.setThemeColors(bg, edge, ThemeManager.isDarkMode(this));
        miniToggle = (ImageView) findViewById(R.id.mini_toggle);
        applyMiniBarStyle();

        if (miniToggle != null) {
            miniToggle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {

                    miniToggleLockUntil = android.os.SystemClock.elapsedRealtime() + 900;
                    applyMiniToggleIcon(!isMiniTogglePlaying());
                    com.crmusic.legacy.player.MusicPlayerService.requestToggle(MainActivity.this);
                    miniStateHandler.postDelayed(new Runnable() {
                        @Override
                        public void run() { syncMiniToggleIcon(); }
                    }, 400);
                }
            });
            syncMiniToggleIcon();
        }

        if (plazaList != null) {
            plazaList.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
                private int lastFirst;

                @Override
                public void onScrollStateChanged(android.widget.AbsListView view, int scrollState) {
                }

                @Override
                public void onScroll(android.widget.AbsListView view, int firstVisible,
                                     int visibleCount, int total) {
                    if (firstVisible > lastFirst) hideMiniCard();
                    else if (firstVisible < lastFirst) showMiniCard();
                    lastFirst = firstVisible;
                }
            });
        }
    }

    private void buildMiniBackground() {
        if (nowPlayingCard == null || miniBg == null) return;
        int style = com.crmusic.legacy.util.MiniBarStyle.get(this);
        miniBg.setRounded(com.crmusic.legacy.util.MiniBarStyle.isRounded(style));

        int pl = nowPlayingCard.getPaddingLeft();
        int pt = nowPlayingCard.getPaddingTop();
        int pr = nowPlayingCard.getPaddingRight();
        int pb = nowPlayingCard.getPaddingBottom();
        android.graphics.drawable.Drawable cardBgDrawable = miniBg;
        if (Sdk.VER >= 21) {
            float radius = com.crmusic.legacy.util.MiniBarStyle.isRounded(style)
                    ? getResources().getDimension(R.dimen.mini_player_height) / 2f : 0f;
            android.graphics.drawable.GradientDrawable mask =
                    new android.graphics.drawable.GradientDrawable();
            mask.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            mask.setCornerRadius(radius);
            mask.setColor(0xFFFFFFFF);
            miniBg.setPressFeedbackEnabled(false);
            cardBgDrawable = com.crmusic.legacy.util.ThemeDrawables.rippleOver(
                    miniBg, com.crmusic.legacy.util.ThemeColors.get(this, R.attr.ripple), mask);
        }
        nowPlayingCard.setBackgroundDrawable(cardBgDrawable);
        nowPlayingCard.setPadding(pl, pt, pr, pb);
        com.crmusic.legacy.util.FocusUtil.reapply(nowPlayingCard, this);
    }

    private void applyMiniBarStyle() {
        if (nowPlayingCard == null) return;
        int style = com.crmusic.legacy.util.MiniBarStyle.get(this);
        android.view.ViewGroup.LayoutParams raw = nowPlayingCard.getLayoutParams();
        if (!(raw instanceof android.widget.FrameLayout.LayoutParams)) return;
        android.widget.FrameLayout.LayoutParams lp =
                (android.widget.FrameLayout.LayoutParams) raw;
        int cardH = (int) getResources().getDimension(R.dimen.mini_player_height);
        lp.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.FILL_HORIZONTAL;
        lp.width = android.widget.FrameLayout.LayoutParams.MATCH_PARENT;
        lp.height = cardH;
        int side = (style == com.crmusic.legacy.util.MiniBarStyle.TIGHT) ? 0 : dp(16);
        lp.leftMargin = side;
        lp.rightMargin = side;
        lp.topMargin = 0;
        lp.bottomMargin = (style == com.crmusic.legacy.util.MiniBarStyle.TIGHT)
                ? (int) getResources().getDimension(R.dimen.bottom_nav_height)
                : (int) getResources().getDimension(R.dimen.mini_player_bottom);
        nowPlayingCard.setLayoutParams(lp);

        if (com.crmusic.legacy.util.MiniBarStyle.isTop(style)) {
            miniHidden = false;
            nowPlayingCard.setVisibility(View.GONE);
            if (Sdk.VER >= 11) {
                nowPlayingCard.animate().cancel();
                nowPlayingCard.setTranslationY(0f);
                nowPlayingCard.setAlpha(1f);
            }
        }
        buildMiniBackground();
        applyPlazaBottomInset();
        applyMineBottomInset();
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private boolean miniHidden;

    private void hideMiniCard() {
        if (!com.crmusic.legacy.util.MiniBarStyle.autoHide(
                com.crmusic.legacy.util.MiniBarStyle.get(this))) return;
        if (miniHidden || Sdk.VER < 12) return;
        if (nowPlayingCard == null || nowPlayingCard.getVisibility() != View.VISIBLE) return;
        miniHidden = true;

        float distance = getResources().getDimension(R.dimen.mini_player_height);
        android.view.ViewGroup.LayoutParams raw = nowPlayingCard.getLayoutParams();
        if (raw instanceof android.widget.FrameLayout.LayoutParams) {
            distance += ((android.widget.FrameLayout.LayoutParams) raw).bottomMargin;
        }
        nowPlayingCard.animate().translationY(distance).alpha(0f).setDuration(280).start();
    }

    private void showMiniCard() {
        if (!miniHidden) return;
        miniHidden = false;
        if (nowPlayingCard == null || nowPlayingCard.getVisibility() != View.VISIBLE) return;
        if (Sdk.VER >= 12) {
            nowPlayingCard.animate().translationY(0f).alpha(1f).setDuration(280).start();
        }
    }

    private void setupRoundHomeMetrics() {
        roundHome = false;
        roundSidePad = 0;
        roundTop = 0;
        if (!com.crmusic.legacy.util.UiForm.isRound(this)) return;
        try {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int w = dm.widthPixels, h = dm.heightPixels;
            float d = dm.density;
            int circle = Math.min(w, h);
            roundHome = true;

            roundSidePad = (int) Math.max(getResources().getDimension(R.dimen.list_padding_h), circle * 0.12f);
            roundTop = (int) Math.max(10 * d, circle * 0.06f);
        } catch (Throwable ignored) {
            roundHome = false;
        }
    }

    private void applyRoundHomeHeader(View header) {
        if (!roundHome || header == null) return;
        try {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            float d = dm.density;
            View logo = header.findViewById(R.id.logo_text);
            if (logo instanceof TextView) {
                ((TextView) logo).setTextSize(19f);
                try {
                    View row = (View) logo.getParent();
                    if (row instanceof android.widget.LinearLayout) {
                        android.widget.LinearLayout rowLl = (android.widget.LinearLayout) row;
                        rowLl.setOrientation(android.widget.LinearLayout.VERTICAL);
                        rowLl.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                        if (rowLl.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
                            android.view.ViewGroup.MarginLayoutParams lp =
                                    (android.view.ViewGroup.MarginLayoutParams) rowLl.getLayoutParams();
                            lp.topMargin = roundTop;
                            lp.bottomMargin = Math.round(10 * d);
                            rowLl.setLayoutParams(lp);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            header.setPadding(roundSidePad, 0, roundSidePad, header.getPaddingBottom());

            View searchInput = header.findViewById(R.id.search_input);
            if (searchInput != null) {
                View pill = null;
                try {
                    pill = (View) searchInput.getParent();
                } catch (Throwable ignored) {
                }
                if (pill != null && pill.getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams) {
                    android.widget.LinearLayout.LayoutParams lp =
                            (android.widget.LinearLayout.LayoutParams) pill.getLayoutParams();
                    lp.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
                    lp.height = Math.round(40 * d);
                    lp.weight = 0f;
                    lp.leftMargin = 0;
                    lp.rightMargin = 0;
                    lp.topMargin = Math.round(6 * d);
                    pill.setLayoutParams(lp);
                }
                searchInput.setPadding(Math.round(12 * d), searchInput.getPaddingTop(),
                        Math.round(38 * d), searchInput.getPaddingBottom());
            }
            View searchBtn = header.findViewById(R.id.search_button);
            if (searchBtn != null && searchBtn.getLayoutParams() != null) {
                android.view.ViewGroup.LayoutParams lp = searchBtn.getLayoutParams();
                int sz = Math.round(36 * d);
                lp.width = sz;
                lp.height = sz;
                searchBtn.setLayoutParams(lp);
                int p = Math.round(8 * d);
                searchBtn.setPadding(p, p, p, p);
            }
            View label = header.findViewById(R.id.plaza_label);
            if (label != null && label.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
                android.view.ViewGroup.MarginLayoutParams lp =
                        (android.view.ViewGroup.MarginLayoutParams) label.getLayoutParams();
                lp.bottomMargin = Math.round(8 * d);
                label.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {
        }
    }

    private void applyRoundMineTitle() {
        if (!roundHome) return;
        try {
            View content = findViewById(R.id.mine_content);
            if (!(content instanceof android.view.ViewGroup)) return;
            android.view.ViewGroup vg = (android.view.ViewGroup) content;
            if (vg.getChildCount() == 0) return;
            View first = vg.getChildAt(0);
            if (!(first instanceof TextView)) return;
            TextView tv = (TextView) first;
            tv.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            tv.setPadding(0, roundTop, 0, tv.getPaddingBottom());
            if (tv.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
                android.view.ViewGroup.MarginLayoutParams lp =
                        (android.view.ViewGroup.MarginLayoutParams) tv.getLayoutParams();
                lp.topMargin = 0;
                tv.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {
        }
    }

    private void applyPlazaBottomInset() {
        if (plazaList == null) return;
        int style = com.crmusic.legacy.util.MiniBarStyle.get(this);
        int pad = (int) getResources().getDimension(R.dimen.bottom_nav_height);
        if (com.crmusic.legacy.player.MusicPlayerService.hasPlayed()
                && !com.crmusic.legacy.util.MiniBarStyle.isTop(style)) {
            pad += (int) getResources().getDimension(R.dimen.mini_player_height);
            if (style == com.crmusic.legacy.util.MiniBarStyle.TIGHT) {
                pad += (int) getResources().getDimension(R.dimen.bottom_nav_height);
            } else {
                pad += (int) getResources().getDimension(R.dimen.mini_player_margin);
            }
        }
        pad += (int) (8 * getResources().getDisplayMetrics().density);
        plazaList.setPadding(plazaList.getPaddingLeft(), plazaList.getPaddingTop(),
                plazaList.getPaddingRight(), pad);
    }

    private void applyMineBottomInset() {
        View content = findViewById(R.id.mine_content);
        if (content == null) return;
        int style = com.crmusic.legacy.util.MiniBarStyle.get(this);
        int pad = (int) getResources().getDimension(R.dimen.nav_list_padding);
        if (com.crmusic.legacy.player.MusicPlayerService.hasPlayed()
                && !com.crmusic.legacy.util.MiniBarStyle.isTop(style)) {
            pad += (int) getResources().getDimension(R.dimen.mini_player_height);
            if (style == com.crmusic.legacy.util.MiniBarStyle.TIGHT) {
                pad += (int) getResources().getDimension(R.dimen.bottom_nav_height);
            } else {
                pad += (int) getResources().getDimension(R.dimen.mini_player_margin);
            }
        }
        content.setPadding(content.getPaddingLeft(), content.getPaddingTop(),
                content.getPaddingRight(), pad);
    }

    private boolean isMiniTogglePlaying() {
        Object tag = miniToggle == null ? null : miniToggle.getTag();
        return tag instanceof Boolean && ((Boolean) tag).booleanValue();
    }

    private void syncMiniToggleIcon() {
        if (miniToggle == null) return;
        if (android.os.SystemClock.elapsedRealtime() < miniToggleLockUntil) return;
        boolean playing = com.crmusic.legacy.player.MusicPlayerService.isPlayingNow();
        if (miniToggle.getTag() != null && playing == isMiniTogglePlaying()) return;
        applyMiniToggleIcon(playing);
    }

    private void applyMiniToggleIcon(boolean playing) {
        if (miniToggle == null) return;
        miniToggle.setTag(Boolean.valueOf(playing));
        miniToggle.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);

        miniToggle.setColorFilter(
                com.crmusic.legacy.util.ThemeColors.get(this, R.attr.textPrimary),
                android.graphics.PorterDuff.Mode.SRC_IN);
    }

    private void updateNowPlayingCard() {
        boolean classic = com.crmusic.legacy.util.MiniBarStyle.isTop(
                com.crmusic.legacy.util.MiniBarStyle.get(this));
        boolean hasSong = MusicPlayerService.hasPlayed();

        if (classic) {
            nowPlayingCard.setVisibility(View.GONE);
            stopMiniGlow();
            if (classicCard != null) {
                classicCard.setVisibility(hasSong ? View.VISIBLE : View.GONE);
                if (hasSong) {
                    classicTitle.setText(MusicPlayerService.getCurrentSongName());
                    classicArtist.setText(MusicPlayerService.getCurrentSongArtist());
                    String coverUrl = MusicPlayerService.getCurrentCoverUrl();
                    classicCover.setImageBitmap(null);
                    if (coverUrl != null && coverUrl.length() > 0) {
                        ImageLoader.getInstance(this).loadImage(coverUrl, classicCover);
                    }
                }
            }
            applyPlazaBottomInset();
            applyMineBottomInset();
            return;
        }

        if (classicCard != null) classicCard.setVisibility(View.GONE);
        if (hasSong) {
            nowPlayingCard.setVisibility(View.VISIBLE);
            nowPlayingTitle.setText(MusicPlayerService.getCurrentSongName());
            nowPlayingArtist.setText(MusicPlayerService.getCurrentSongArtist());
            String coverUrl = MusicPlayerService.getCurrentCoverUrl();
            ImageLoader.clearImage(nowPlayingCover);
            if (miniBg != null) {
                miniBg.setCover(null);
                miniBg.setPalette(null);
            }
            if (coverUrl != null && coverUrl.length() > 0) {
                int px = (int) (getResources().getDimension(R.dimen.mini_player_height));
                ImageLoader.getInstance(this).loadImage(coverUrl, nowPlayingCover, px,
                        new Runnable() {
                            @Override
                            public void run() { applyMiniCover(); }
                        });
            }
            updateMiniGlow();
            syncMiniToggleIcon();
        } else {
            nowPlayingCard.setVisibility(View.GONE);
            stopMiniGlow();
        }
        applyPlazaBottomInset();
        applyMineBottomInset();
    }

    private void applyMiniCover() {
        if (miniBg == null) return;
        if (com.crmusic.legacy.util.MiniBarStyle.isTop(
                com.crmusic.legacy.util.MiniBarStyle.get(this))) return;
        Bitmap bmp = null;
        try {
            android.graphics.drawable.Drawable d = nowPlayingCover.getDrawable();
            if (d instanceof android.graphics.drawable.BitmapDrawable) {
                bmp = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
            }
        } catch (Throwable ignored) {
        }
        if (bmp == null || bmp.isRecycled()) return;
        if (com.crmusic.legacy.util.MiniBarStyle.isDynamicColor(this)) {
            miniBg.setPalette(CoverPalette.extract(bmp));
        } else {
            miniBg.setPalette(null);
        }
        miniBg.setCover(bmp);
    }

    private void updateMiniGlow() {
        boolean on = ThemeManager.isAmbientBlobsOn(this)
                && !com.crmusic.legacy.util.MiniBarStyle.isTop(
                        com.crmusic.legacy.util.MiniBarStyle.get(this));
        if (miniBg != null) miniBg.setGlowEnabled(on);
        if (on && nowPlayingCard != null
                && nowPlayingCard.getVisibility() == View.VISIBLE) {
            miniGlowLast = android.os.SystemClock.elapsedRealtime();
            miniGlowHandler.removeCallbacks(miniGlowTick);
            miniGlowHandler.postDelayed(miniGlowTick, 60);
        } else {
            stopMiniGlow();
        }
    }

    private void stopMiniGlow() {
        miniGlowHandler.removeCallbacks(miniGlowTick);
    }

    private void openPlayer() {
        if (!MusicPlayerService.hasPlayed()) return;
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("song_id", MusicPlayerService.getCurrentSongId());
        intent.putExtra("song_name", MusicPlayerService.getCurrentSongName());
        intent.putExtra("song_artist", MusicPlayerService.getCurrentSongArtist());
        intent.putExtra("cover_url", MusicPlayerService.getCurrentCoverUrl());
        intent.putExtra("play_url", MusicPlayerService.getCurrentPlayUrl());
        long[] songIdArr = new long[MusicPlayerService.getSongIds().size()];
        for (int i = 0; i < songIdArr.length; i++) songIdArr[i] = MusicPlayerService.getSongIds().get(i);
        intent.putExtra("song_ids", songIdArr);
        intent.putStringArrayListExtra("song_names", MusicPlayerService.getSongNames());
        intent.putStringArrayListExtra("song_artists", MusicPlayerService.getSongArtists());
        intent.putStringArrayListExtra("cover_urls", MusicPlayerService.getCoverUrls());
        intent.putStringArrayListExtra("play_urls", MusicPlayerService.getPlayUrls());
        intent.putExtra("current_index", MusicPlayerService.getStaticCurrentIndex());

        intent.putExtra("auto_play", false);

        intent.putExtra("roam", com.crmusic.legacy.util.RoamEngine.isRoaming());
        startActivity(intent);
    }

    private void setupPullToRefresh() {
        plazaList.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        pullStartY = event.getY();
                        isPulling = false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        float dy = event.getY() - pullStartY;
                        if (plazaList.getFirstVisiblePosition() == 0
                                && plazaList.getChildCount() > 0
                                && plazaList.getChildAt(0).getTop() >= 0
                                && dy > 250 && !isPulling) {
                            isPulling = true;
                            triggerRefresh();
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        isPulling = false;
                        break;
                }
                return false;
            }
        });
    }

    private void triggerRefresh() {
        Toast.makeText(this, "正在刷新...", Toast.LENGTH_SHORT).show();
        loadPlaza();
    }

    private void setPlazaLoading(boolean show) {
        if (show) {
            loadingBar.setVisibility(View.VISIBLE);
            com.crmusic.legacy.util.LoadingSpinner.startOn(loadingBar);
        } else {
            loadingBar.setVisibility(View.GONE);
            com.crmusic.legacy.util.LoadingSpinner.stopOn(loadingBar);
        }
    }

    private void applyHomeMode() {
        String mode = getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                .getString("home_mode", "plaza");
        hotMode = "hot".equals(mode);
        noneMode = "none".equals(mode);
        TextView label = findViewById(R.id.plaza_label);
        if (label != null) {
            if (noneMode) {
                label.setVisibility(View.GONE);
            } else {
                label.setVisibility(View.VISIBLE);
                label.setText(hotMode ? R.string.home_mode_hot : R.string.plaza);
            }
        }
        updateLoadMoreFooter();
    }

    private void loadHot() {
        setPlazaLoading(true);
        errorText.setVisibility(View.GONE);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ArrayList<Song> res = ApiClient.fetchHotSongs();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setPlazaLoading(false);
                        plazaSongs.clear();
                        if (res != null) plazaSongs.addAll(res);
                        plazaHasMore = false;
                        plazaNextOffset = -1;
                        loadingMore = false;
                        adapter.notifyDataSetChanged();
                        updateLoadMoreFooter();
                        rememberHomeCovers();
                        if (plazaSongs.size() == 0) {
                            errorText.setText(buildNetErrorText("热搜加载失败, 请稍后重试"));
                            errorText.setVisibility(View.VISIBLE);
                        }
                    }
                });
            }
        }).start();
    }

    private void loadPlaza() {
        if (noneMode) {

            plazaSongs.clear();
            adapter.notifyDataSetChanged();
            setPlazaLoading(false);
            errorText.setVisibility(View.GONE);
            plazaHasMore = false;
            updateLoadMoreFooter();
            return;
        }
        if (hotMode) { loadHot(); return; }
        setPlazaLoading(true);
        errorText.setVisibility(View.GONE);

        ApiClient.loadPlaza(30, 0, new ApiClient.ApiCallback() {
            @Override
            public void onSuccess(SearchResult result) {
                final SearchResult res = result;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        plazaSongs.clear();
                        plazaSongs.addAll(res.getItems());
                        plazaNextOffset = res.getNextOffset() >= 0 ? res.getNextOffset() : plazaSongs.size();
                        plazaHasMore = res.isHasMore();
                        loadingMore = false;
                        setPlazaLoading(false);
                        updateLoadMoreFooter();
                        rememberHomeCovers();
                    }
                });
            }

            @Override
            public void onError(final String error) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setPlazaLoading(false);
                        errorText.setText(buildNetErrorText(getString(R.string.error_network)));
                        errorText.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    private CharSequence buildNetErrorText(String head) {
        String detail = com.crmusic.legacy.api.ApiClient.getLastNetError();
        if (detail == null || detail.length() == 0) return head;
        String full = head + "\n" + detail;
        SpannableString sp = new SpannableString(full);
        sp.setSpan(new RelativeSizeSpan(0.82f), head.length() + 1, full.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sp;
    }

    private void rememberHomeCovers() {
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < plazaSongs.size() && i < 30; i++) {
                Song s = plazaSongs.get(i);
                if (s == null) continue;
                String c = s.getCoverUrl();
                if (c == null || c.length() == 0) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(c);
            }
            getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                    .edit().putString("home_cover_urls", sb.toString()).commit();
        } catch (Throwable ignored) {
        }
    }

    private void loadMorePlaza() {
        if (loadingMore || !plazaHasMore) return;
        loadingMore = true;
        setLoadMoreLoading(true);
        ApiClient.loadPlaza(30, plazaNextOffset, new ApiClient.ApiCallback() {
            @Override
            public void onSuccess(SearchResult result) {
                final SearchResult res = result;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        loadingMore = false;
                        setLoadMoreLoading(false);
                        plazaSongs.addAll(res.getItems());
                        plazaNextOffset = res.getNextOffset() >= 0 ? res.getNextOffset() : plazaSongs.size();
                        plazaHasMore = res.isHasMore();
                        updateLoadMoreFooter();
                    }
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        loadingMore = false;
                        setLoadMoreLoading(false);
                        Toast.makeText(MainActivity.this, R.string.error_network, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void setLoadMoreLoading(boolean loading) {
        if (loadMoreFooter instanceof TextView) {
            ((TextView) loadMoreFooter).setText(loading ? R.string.load_more_loading : R.string.load_more);
        }
    }

    private void updateLoadMoreFooter() {
        if (loadMoreFooter == null) return;
        boolean show = plazaHasMore && !hotMode && !noneMode;
        android.view.ViewGroup.LayoutParams lp = loadMoreFooter.getLayoutParams();
        if (lp != null) lp.height = show ? android.view.ViewGroup.LayoutParams.WRAP_CONTENT : 1;
        loadMoreFooter.setVisibility(show ? View.VISIBLE : View.GONE);

        adapter.notifyDataSetChanged();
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

        for (Song s : plazaSongs) {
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

        for (int i = 0; i < plazaSongs.size(); i++) {
            if (plazaSongs.get(i).getId() == song.getId()) {
                intent.putExtra("current_index", i);
                break;
            }
        }

        startActivity(intent);
    }

    private static void showUpdateDialog(final Activity host, final String version, String title,
                                         String message, final String apk,
                                         final boolean hasUpdate, final String apkUrlOverride) {
        if (!hasUpdate) {

            Toast.makeText(host, R.string.already_latest, Toast.LENGTH_SHORT).show();
            return;
        }

        String u = apkUrlOverride;
        if (u == null || u.length() == 0) {
            u = ApiClient.getStartUrl() + "/" + apk;
        }

        final String apkUrl = u;
        try {
            buildUpdateDialog(host, title, message, apkUrl, 0, null).show();
        } catch (Throwable t1) {
            try {
                buildUpdateDialog(host, title, message, apkUrl, android.R.style.Theme_Holo_Light_Dialog, null).show();
            } catch (Throwable t2) {
                Toast.makeText(host, "无法打开更新提示", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static AlertDialog.Builder buildUpdateDialog(final Activity host, String title, String message,
                                                         final String apkUrl, int theme,
                                                         final Runnable onDismiss) {
        AlertDialog.Builder b = (theme == 0)
                ? new AlertDialog.Builder(host)
                : new AlertDialog.Builder(host, theme);

        if (onDismiss != null) {
            b.setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface dialog) {
                    onDismiss.run();
                }
            });
        }
        return b
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton(host.getString(R.string.cancel), null)
                .setNeutralButton(host.getString(R.string.copy_link), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        android.text.ClipboardManager cm = (android.text.ClipboardManager)
                                host.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setText(apkUrl);
                        Toast.makeText(host, R.string.copy_complete, Toast.LENGTH_SHORT).show();
                    }
                })
                .setPositiveButton(host.getString(R.string.download_update), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startDownload(host, apkUrl);
                    }
                });
    }

    private static void startDownload(final Activity host, String apkUrl) {
        final android.app.ProgressDialog progressDialog = new android.app.ProgressDialog(host);
        progressDialog.setMessage(host.getString(R.string.update_downloading));
        progressDialog.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
        progressDialog.setCancelable(false);
        progressDialog.show();

        java.io.File updateDir = com.crmusic.legacy.util.CRDownloadManager.getUpdateDir(host);
        CRDownloadManager.downloadFileToDirAsync(apkUrl, updateDir, "crmusic.apk",
                new CRDownloadManager.ProgressCallback() {
                    @Override
                    public void onProgress(final int progress) {
                        host.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                progressDialog.setProgress(progress);
                            }
                        });
                    }

                    @Override
                    public void onComplete(final boolean success) {
                        host.runOnUiThread(new Runnable() {
@Override
            public void run() {

                try {
                    if (progressDialog.isShowing()) progressDialog.dismiss();
                } catch (Throwable ignored) {
                }
                if (success) {
                                    java.io.File apkFile = new java.io.File(com.crmusic.legacy.util.CRDownloadManager.getUpdateDir(host), "crmusic.apk");
                                    try {

                                        com.crmusic.legacy.util.CRDownloadManager.installApk(host, apkFile);
                                    } catch (Exception e) {
                                        android.util.Log.e("CRMusic", "Install failed: " + e.getClass().getName() + ": " + e.getMessage());
                                        Toast.makeText(host, "安装失败: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
                                    }
                                } else {
                                    Toast.makeText(host, R.string.update_failed, Toast.LENGTH_SHORT).show();
                                }
                            }
                        });
                    }
                });
    }
}
