package com.crmusic.legacy;

import com.crmusic.legacy.util.Sdk;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import com.crmusic.legacy.util.ThemeManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Message;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.LinearInterpolator;
import android.view.animation.ScaleAnimation;
import android.view.animation.TranslateAnimation;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.db.DatabaseHelper;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.ThemeColors;
import com.crmusic.legacy.util.CoverPalette;
import com.crmusic.legacy.widget.AmbientBackgroundView;
import com.crmusic.legacy.player.MusicPlayerService;
import com.crmusic.legacy.util.CRDownloadManager;
import com.crmusic.legacy.util.ImageLoader;
import com.crmusic.legacy.util.LoadingSpinner;
import com.crmusic.legacy.util.LrcParser;
import com.crmusic.legacy.util.YrcParser;
import com.crmusic.legacy.util.YrcMode;
import com.crmusic.legacy.widget.WaveContainer;

import java.util.ArrayList;

public class PlayerActivity extends BaseActivity {
    private static final String TAG = "CRMusic";

    private View pageDisplay;
    private View pageDetail;
    private View pageQueue;
    private ListView queueList;
    private TextView queueSongTitle;
    private TextView queueSongArtist;
    private TextView queueSongMeta;
    private QueueAdapter queueAdapter;
    private View playControlsBar;
    private ImageView coverImageLarge;
    private TextView songTitleLarge;
    private TextView songArtistLarge;
    private TextView songTitleDetail;
    private TextView songArtistDetail;
    private ScrollView lyricsScroll;
    private WaveContainer lyricsContainer;
    private ImageButton btnPrevious;
    private ImageButton btnPlayPause;

    private boolean reloadFired;

    private int currentDynamicAccent;
    private final Runnable longReloadRunnable = new Runnable() {
        @Override
        public void run() {
            reloadFired = true;
            if (serviceBound && playerService != null) {
                playerService.reloadCurrent();
                com.crmusic.legacy.util.ToastHelper.show(PlayerActivity.this,
                        "已重载当前歌曲", Toast.LENGTH_SHORT);
            }
        }
    };
    private ImageButton btnNext;
    private ImageView btnRepeat;
    private ImageView btnHeart;
    private ImageView btnVolume;
    private SeekBar progressBar;
    private TextView timeCurrent;
    private TextView timeTotal;

    private ArrayList<Long> songIds;
    private ArrayList<String> songNames;
    private ArrayList<String> songArtists;
    private ArrayList<String> coverUrls;
    private ArrayList<String> playUrls;
    private int currentIndex;
    private boolean autoPlay;

    private boolean freshIntent;
    private String currentCoverUrl;
    private String currentPlayUrl;
    private long currentSongId;

    private static final int PAGE_QUEUE = -1;
    private static final int PAGE_COVER = 0;
    private static final int PAGE_LYRIC = 1;
    private int pageIndex = PAGE_COVER;
    private boolean pageAnimating;

    @Override
    public void onBackPressed() {

        if (MainActivity.backDisabled(this)) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected boolean onBackAction() {
        return MainActivity.backDisabled(this);
    }

    @Override
    protected boolean animateBack() {
        return true;
    }

    @Override
    protected int backAnimViewId() {
        return R.id.player_content;
    }

    private String pendingDownloadUrl;
    private long pendingDownloadSongId;

    private AmbientBackgroundView ambient;
    private boolean extractOn;
    private boolean spotsOn;
    private boolean colorsAvailable;

    private int[] lastPalette;

    private int fadeTopColor;
    private int fadeBottomColor;

    private final android.view.ViewTreeObserver.OnGlobalLayoutListener fadeLayoutListener =
            new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
        @Override
        public void onGlobalLayout() {
            extendAmbientUnderInsets();
            if (extractOn && ambient != null) applyLyricFades(colorsAvailable);
            if (isSplitLandscape()) applySplitLandscapeSizing();
            if (pageDetail.getVisibility() != View.VISIBLE || lyricsScroll.getHeight() <= 0) return;
            int pad = lyricLineViews.isEmpty() ? 0 : lyricsScroll.getHeight() / 2;
            if (lyricsContainer.getPaddingBottom() != pad || lyricsContainer.getPaddingTop() != pad) {
                lyricsContainer.setPadding(lyricsContainer.getPaddingLeft(), pad,
                        lyricsContainer.getPaddingRight(), pad);
                if (!isManualScroll) scrollToCurrentLine();
            }
        }
    };

    private void extendAmbientUnderInsets() {
        if (ambient == null) return;
        try {
            android.view.View parent = (android.view.View) ambient.getParent();
            if (parent == null) return;

            if (parent instanceof android.view.ViewGroup) {
                android.view.ViewGroup vg = (android.view.ViewGroup) parent;
                if (vg.getClipToPadding()) vg.setClipToPadding(false);
            }
            int pl = parent.getPaddingLeft(), pt = parent.getPaddingTop();
            int pr = parent.getPaddingRight(), pb = parent.getPaddingBottom();
            android.view.ViewGroup.LayoutParams lp = ambient.getLayoutParams();
            if (!(lp instanceof android.view.ViewGroup.MarginLayoutParams)) return;
            android.view.ViewGroup.MarginLayoutParams mlp =
                    (android.view.ViewGroup.MarginLayoutParams) lp;
            if (mlp.leftMargin == -pl && mlp.topMargin == -pt
                    && mlp.rightMargin == -pr && mlp.bottomMargin == -pb) return;
            mlp.leftMargin = -pl;
            mlp.topMargin = -pt;
            mlp.rightMargin = -pr;
            mlp.bottomMargin = -pb;
            ambient.setLayoutParams(mlp);
        } catch (Throwable ignored) {
        }
    }

    private final Runnable coverLoadCallback = new Runnable() {
        @Override
        public void run() {
            if (ambient == null || !extractOn) return;
            int[] colors = null;
            try {
                Drawable d = coverImageLarge.getDrawable();
                if (d instanceof BitmapDrawable) {
                    colors = CoverPalette.extract(((BitmapDrawable) d).getBitmap());
                }
            } catch (Throwable t) {   }
            applyPalette(colors);
        }
    };

    private void applyPalette(int[] colors) {
        colorsAvailable = colors != null;
        lastPalette = colors;
        if (colors != null && ambient != null) ambient.setAccentColors(colors);
        applyProgressAccent(colors);
        applyAmbientVisibility();
    }

    private void applyProgressAccent(int[] colors) {
        int accent = 0;
        if (colors != null && extractOn && !ThemeManager.isControlsThemeOn(PlayerActivity.this)) {
            accent = CoverPalette.pickProgressAccent(colors, ThemeManager.isDarkMode(PlayerActivity.this));
        }
        currentDynamicAccent = accent;
        if (com.crmusic.legacy.util.ThemeDrawables.getProgressAccent() == accent) return;
        com.crmusic.legacy.util.ThemeDrawables.setProgressAccent(accent);
        com.crmusic.legacy.util.ThemeDrawables.refreshProgressTrack(this);
    }

    private MusicPlayerService playerService;
    private boolean serviceBound;
    private ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            MusicPlayerService.PlayerBinder binder = (MusicPlayerService.PlayerBinder) service;
            playerService = binder.getService();
            serviceBound = true;
            playerService.setErrorCallback(new MusicPlayerService.ErrorCallback() {
                @Override
                public void onError(String message) {
                    com.crmusic.legacy.util.ToastHelper.show(PlayerActivity.this, message, Toast.LENGTH_LONG);
                    updatePlayPauseButton();
                }
            });
            startPlayback();
            updatePlayPauseButton();
            updateRepeatIcon();
            updateHeartIcon();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            serviceBound = false;
            playerService = null;
        }
    };

    private LrcParser lrcParser;
    private ArrayList<LrcParser.LrcLine> lrcLines;
    private ArrayList<TextView> lyricLineViews;

    private ArrayList<YrcParser.YrcLine> yrcLines;
    private ArrayList<ArrayList<YrcParser.Word>> lineWords;

    private static final class KaraokeClock {
        volatile long now;
    }
    private final KaraokeClock karaokeClock = new KaraokeClock();
    private Handler karaokeHandler;
    private TextView karaokeTv;
    private boolean karaokeRunning;

    private String lastYrcMode;

    private TextView boldSwitchTarget;
    private TextView normalSwitchTarget;
    private final Handler boldSwitchHandler = new Handler();
    private int currentLrcIndex = -1;
    private boolean hasTimedLrc = false;
    private int lyricGeneration;

    private boolean isManualScroll = false;
    private static final long SCROLL_RESUME_DELAY = 5000;
    private Handler manualScrollHandler = new Handler();
    private Runnable resumeAutoScrollRunnable = new Runnable() {
        @Override
        public void run() {
            isManualScroll = false;
            scrollToCurrentLine();
        }
    };

    private int activeColor;
    private int normalColor;

    private boolean mLastPolledError;

    private boolean showTranslation;

    private boolean lyricHasTrans;

    private java.util.HashMap<Long, String> lyricTransMap;

    private ImageView btnTranslate;

    private Handler progressHandler = new Handler() {
        @Override
        public void handleMessage(Message msg) {

            com.crmusic.legacy.util.SleepTimer.handleExpiredIfDue();
            if (serviceBound && playerService != null) {
                if (MusicPlayerService.hasPlayed()) syncFromService();
                if (playerService.isError()) {
                    progressBar.setProgress(0);
                    timeCurrent.setText("00:00");
                    timeTotal.setText("00:00");
                    updatePlayPauseButton();
                    mLastPolledError = true;
                    sendEmptyMessageDelayed(0, 500);
                    return;
                }

                if (mLastPolledError) {
                    mLastPolledError = false;
                    if (currentCoverUrl != null && currentCoverUrl.length() > 0) {
                        com.crmusic.legacy.util.ImageLoader.getInstance(PlayerActivity.this)
                                .loadImage(currentCoverUrl, coverImageLarge, 0, coverLoadCallback,
                                        localCoverFile(currentSongId), currentSongId);
                    }
                    loadLyrics(currentSongId);
                    updateHeartIcon();
                }
                if (playerService.isPlaying() || playerService.isPrepared()) {
                    int pos = playerService.getCurrentPosition();
                    int dur = playerService.getDuration();
                    if (dur > 0) {
                        progressBar.setMax(dur);
                        progressBar.setProgress(pos);
                    }
                    timeCurrent.setText(formatTime(pos));
                    timeTotal.setText(formatTime(dur));
                    updatePlayPauseButton();
                    syncLyricLine(pos);
                }
            }

            sendEmptyMessageDelayed(0, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        freshIntent = (savedInstanceState == null);
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_player);
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        activeColor = ThemeColors.get(this, R.attr.textPrimary, 0xFF3D2855);
        normalColor = ThemeColors.get(this, R.attr.textSecondary, 0xFF6A5080);

        showTranslation = getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                .getBoolean("lyric_translate", false);
        lastYrcMode = YrcMode.get(this);

        initViews();
        fitSmallScreen();
        fitRoundScreen();
        initAmbient();
        loadData();
        setupTouchListener();
        showPage(PAGE_COVER);
        fitPaddingToControls();

    }

    private void fitPaddingToControls() {
        if (playControlsBar == null) return;
        if (isSplitLandscape()) {
            applySplitLandscapeSizing();
            return;
        }
        playControlsBar.post(new Runnable() {
            @Override
            public void run() {
                int h = playControlsBar.getHeight();
                if (h <= 0) return;
                float d = getResources().getDisplayMetrics().density;
                boolean round = com.crmusic.legacy.util.UiForm.isRound(PlayerActivity.this);

                int extra = round ? (int) (4 * d + 0.5f) : (int) (8 * d + 0.5f);
                if (round) {

                    int barReserve = Math.max(0,
                            getResources().getDisplayMetrics().heightPixels
                                    - (int) playControlsBar.getY()) + extra;
                    applyBottomPadding(pageDisplay, barReserve);
                    applyBottomPadding(pageDetail, extra);
                    applyBottomPadding(pageQueue, extra);
                    fitRoundCover((int) playControlsBar.getY());
                } else {
                    int pad = h + extra;
                    applyBottomPadding(pageDetail, pad);
                    applyBottomPadding(pageDisplay, pad);
                    applyBottomPadding(pageQueue, pad);
                    fitCompactSmallScreen(h, extra);
                }
            }
        });
    }

    private void applyBottomPadding(View v, int bottom) {
        if (v == null || v.getPaddingBottom() == bottom) return;
        v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), bottom);
    }

    private boolean isSplitLandscape() {
        try {
            if (getResources().getConfiguration().orientation
                    != android.content.res.Configuration.ORIENTATION_LANDSCAPE) return false;
            return !isWatchUi();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean isLyricPageShowing() {
        if (isSplitLandscape()) return pageIndex != PAGE_QUEUE;
        return pageIndex == PAGE_LYRIC;
    }

    private void applySplitLandscapeSizing() {
        if (!isSplitLandscape() || pageDisplay == null) return;
        pageDisplay.post(new Runnable() {
            @Override
            public void run() {
                if (!isSplitLandscape()) return;
                try {
                    int pw = pageDisplay.getWidth();
                    int ph = pageDisplay.getHeight();
                    if (pw <= 0 || ph <= 0) return;
                    int availW = pw - pageDisplay.getPaddingLeft() - pageDisplay.getPaddingRight();
                    int barH = playControlsBar != null ? playControlsBar.getHeight() : 0;
                    if (barH <= 0) barH = dpToPx(96);
                    int titleH = (songTitleLarge != null && songTitleLarge.getHeight() > 0)
                            ? songTitleLarge.getHeight() : dpToPx(26);
                    int artistH = (songArtistLarge != null && songArtistLarge.getHeight() > 0)
                            ? songArtistLarge.getHeight() : dpToPx(20);
                    int availH = ph - pageDisplay.getPaddingTop() - pageDisplay.getPaddingBottom()
                            - barH - titleH - artistH - dpToPx(18);
                    int cap = dpToPx(420);
                    int size = Math.min(Math.min(availW, availH), cap);
                    if (size < dpToPx(72)) size = dpToPx(72);
                    if (coverImageLarge != null
                            && (coverImageLarge.getLayoutParams().width != size
                            || coverImageLarge.getLayoutParams().height != size)) {
                        com.crmusic.legacy.util.UiForm.setSize(coverImageLarge, size);
                    }
                    if (availW < dpToPx(300)) {
                        int gap = dpToPx(2);
                        com.crmusic.legacy.util.UiForm.setMargins(
                                findViewById(R.id.btn_repeat), 0, 0, gap, 0);
                        com.crmusic.legacy.util.UiForm.setMargins(
                                findViewById(R.id.btn_play_pause), gap, 0, gap, 0);
                        com.crmusic.legacy.util.UiForm.setMargins(
                                findViewById(R.id.btn_heart), gap, 0, 0, 0);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private void fitSmallScreen() {
        if (isSplitLandscape()) return;
        try {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();

            int coverWant = getResources().getDimensionPixelSize(R.dimen.player_cover_size);
            int sidePad = getResources().getDimensionPixelSize(R.dimen.activity_padding) * 2;
            int coverMaxW = dm.widthPixels - sidePad;
            int coverMaxH = (int) (dm.heightPixels * 0.40f);
            int coverMax = Math.min(coverMaxW, coverMaxH);
            if (coverWant > coverMax && coverImageLarge != null && coverMax > 0) {
                android.view.ViewGroup.LayoutParams lp = coverImageLarge.getLayoutParams();
                if (lp != null) {
                    lp.width = coverMax;
                    lp.height = coverMax;
                    coverImageLarge.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void fitRoundScreen() {
        if (!com.crmusic.legacy.util.UiForm.isRound(this)) return;
        try {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int w = dm.widthPixels, h = dm.heightPixels;
            int circle = Math.min(w, h);
            float d = dm.density;

            View bar = playControlsBar != null ? playControlsBar : findViewById(R.id.play_controls_container);

            int btn = (int) Math.max(28 * d, Math.min(32 * d, circle * 0.125f));
            int playBtn = (int) (btn * 1.18f);
            int gap = Math.max(1, (int) (1 * d));
            int need = 4 * btn + playBtn + 4 * gap;
            int ySafe = (int) com.crmusic.legacy.util.UiForm.maxYForWidth(w, h, need);
            if (bar != null) {
                int barPadV = Math.max(1, (int) (1 * d));
                int barPadH = Math.max(1, (int) (2 * d));
                bar.setPadding(barPadH, barPadV, barPadH, barPadV);
                if (bar instanceof android.view.ViewGroup && ((android.view.ViewGroup) bar).getChildCount() > 1) {
                    View timeRow = ((android.view.ViewGroup) bar).getChildAt(0);
                    int hp = Math.max(1, (int) (4 * d));
                    timeRow.setPadding(hp, timeRow.getPaddingTop(), hp, timeRow.getPaddingBottom());
                    View btnRow = ((android.view.ViewGroup) bar).getChildAt(1);
                    com.crmusic.legacy.util.UiForm.setMargins(btnRow, 0, Math.max(1, (int) (1 * d)), 0, 0);
                }
                int bottomMargin = Math.max(0, h - ySafe - barPadV);
                com.crmusic.legacy.util.UiForm.setMargins(bar, 0, 0, 0, bottomMargin);
            }

            setSp(timeCurrent, 11f);
            setSp(timeTotal, 11f);

            View vRepeat = findViewById(R.id.btn_repeat);
            View vPrev = findViewById(R.id.btn_previous);
            View vPlay = findViewById(R.id.btn_play_pause);
            View vNext = findViewById(R.id.btn_next);
            View vHeart = findViewById(R.id.btn_heart);
            com.crmusic.legacy.util.UiForm.setSize(vRepeat, btn);
            com.crmusic.legacy.util.UiForm.setSize(vPrev, btn);
            com.crmusic.legacy.util.UiForm.setSize(vNext, btn);
            com.crmusic.legacy.util.UiForm.setSize(vHeart, btn);
            com.crmusic.legacy.util.UiForm.setSize(vPlay, playBtn);
            setBtnPadding(vRepeat, (int) (btn * 0.18f));
            setBtnPadding(vPrev, (int) (btn * 0.18f));
            setBtnPadding(vNext, (int) (btn * 0.18f));
            setBtnPadding(vHeart, (int) (btn * 0.18f));
            setBtnPadding(vPlay, (int) (playBtn * 0.18f));
            com.crmusic.legacy.util.UiForm.setMargins(vRepeat, 0, 0, gap, 0);
            com.crmusic.legacy.util.UiForm.setMargins(vPrev, 0, 0, 0, 0);
            com.crmusic.legacy.util.UiForm.setMargins(vPlay, gap, 0, gap, 0);
            com.crmusic.legacy.util.UiForm.setMargins(vNext, 0, 0, 0, 0);
            com.crmusic.legacy.util.UiForm.setMargins(vHeart, gap, 0, 0, 0);

            int topArea = layoutRoundTopButtons();
            if (topArea <= 0) topArea = (int) (h * 0.18f);

            setSp(songTitleLarge, 14f);
            setSp(songTitleDetail, 14f);
            setSp(songArtistLarge, 11f);
            setSp(songArtistDetail, 11f);
            TextView qTitle = (TextView) findViewById(R.id.queue_song_title);
            TextView qArtist = (TextView) findViewById(R.id.queue_song_artist);
            setSp(qTitle, 14f);
            setSp(qArtist, 11f);

            int sidePad = (int) (circle * 0.09f);
            clearSidePadding(pageDetail);
            clearSidePadding(pageQueue);
            int contentTop = topArea + Math.max(1, (int) (1 * d));
            int pageBottom = Math.max(2, (int) (6 * d));
            if (pageDetail != null) pageDetail.setPadding(sidePad, contentTop, sidePad, pageBottom);
            if (pageQueue != null) pageQueue.setPadding(sidePad, contentTop, sidePad, pageBottom);
            if (pageDisplay != null) {
                pageDisplay.setPadding(sidePad, contentTop, sidePad, pageDisplay.getPaddingBottom());
            }

            shrinkFirstBlockPadding(pageDetail, Math.max(1, (int) (2 * d)));
            shrinkFirstBlockPadding(pageQueue, Math.max(1, (int) (2 * d)));
            View qListTitle = findViewById(R.id.queue_list_title);
            if (qListTitle != null) {
                qListTitle.setPadding(qListTitle.getPaddingLeft(), Math.max(1, (int) (4 * d)),
                        qListTitle.getPaddingRight(), Math.max(1, (int) (2 * d)));
            }

            View lyrics = findViewById(R.id.lyrics_container);
            if (lyrics != null) {
                lyrics.setPadding(0, Math.max(2, (int) (16 * d)), 0, Math.max(2, (int) (16 * d)));
            }

            int fadeH = Math.max(8, (int) (20 * d));
            com.crmusic.legacy.util.UiForm.setHeight(findViewById(R.id.lyrics_fade_top), fadeH);
            com.crmusic.legacy.util.UiForm.setHeight(findViewById(R.id.lyrics_fade_bottom), fadeH);

            if (coverImageLarge != null) {
                com.crmusic.legacy.util.UiForm.setMargins(coverImageLarge, 0, 0, 0, 0);
            }
            if (songTitleLarge != null) {
                com.crmusic.legacy.util.UiForm.setMargins(songTitleLarge, 0, Math.max(1, (int) (2 * d)), 0, 0);
            }
            if (songArtistLarge != null) {
                com.crmusic.legacy.util.UiForm.setMargins(songArtistLarge, 0, Math.max(1, (int) (1 * d)), 0, 0);
            }

            hideLyricHeaderForWatch();
            if (lyricsScroll != null) {
                com.crmusic.legacy.util.UiForm.setMargins(lyricsScroll, 0, Math.max(1, (int) (2 * d)), 0, 0);
            }

            if (queueList != null) {
                queueList.setPadding(queueList.getPaddingLeft(), queueList.getPaddingTop(),
                        queueList.getPaddingRight(),
                        Math.max((int) (26 * d), (int) (circle * 0.17f)));
            }
            compactQueueForWatch(circle);
        } catch (Throwable ignored) {
        }
    }

    private void compactQueueForWatch(int circle) {
        try {
            View qTitle = findViewById(R.id.queue_list_title);
            if (qTitle != null) qTitle.setVisibility(View.GONE);
            if (pageQueue instanceof android.view.ViewGroup
                    && ((android.view.ViewGroup) pageQueue).getChildCount() > 1) {
                View div = ((android.view.ViewGroup) pageQueue).getChildAt(1);
                if (div != null && !(div instanceof android.view.ViewGroup)) {
                    div.setVisibility(View.GONE);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void hideLyricHeaderForWatch() {
        try {
            if (pageDetail instanceof android.view.ViewGroup) {
                android.view.ViewGroup vg = (android.view.ViewGroup) pageDetail;
                if (vg.getChildCount() > 0) {
                    View head = vg.getChildAt(0);
                    if (head != null) head.setVisibility(View.GONE);
                }
            }
            if (pageDetail != null) {
                pageDetail.setFocusable(true);

                pageDetail.setPadding(pageDetail.getPaddingLeft(), 0,
                        pageDetail.getPaddingRight(), pageDetail.getPaddingBottom());
            }

            if (lyricsScroll != null) {
                com.crmusic.legacy.util.UiForm.setMargins(lyricsScroll, 0, 0, 0, 0);
                View lyricFrame = (View) lyricsScroll.getParent();
                if (lyricFrame != null && lyricFrame.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
                    android.view.ViewGroup.MarginLayoutParams flp =
                            (android.view.ViewGroup.MarginLayoutParams) lyricFrame.getLayoutParams();
                    flp.topMargin = 0;
                    lyricFrame.setLayoutParams(flp);
                }
            }
            View lyricBox = findViewById(R.id.lyrics_container);
            if (lyricBox != null) {
                lyricBox.setPadding(lyricBox.getPaddingLeft(), 0,
                        lyricBox.getPaddingRight(), lyricBox.getPaddingBottom());
            }

            View fadeTop = findViewById(R.id.lyrics_fade_top);
            if (fadeTop != null) fadeTop.setVisibility(View.GONE);
            if (pageDetail != null) {
                pageDetail.setOnKeyListener(new View.OnKeyListener() {
                    @Override
                    public boolean onKey(View v, int keyCode, android.view.KeyEvent e) {
                        if (e.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                            showPage(PAGE_COVER);
                            if (coverImageLarge != null) coverImageLarge.requestFocus();
                            return true;
                        }
                        return false;
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    private int layoutRoundTopButtons() {
        if (!com.crmusic.legacy.util.UiForm.isRound(this)) return 0;
        try {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int w = dm.widthPixels, h = dm.heightPixels;
            int circle = Math.min(w, h);
            float d = dm.density;
            int topBtn = (int) Math.max(26 * d, Math.min(32 * d, circle * 0.12f));
            int gap = Math.max(1, (int) (2 * d));
            View vBack = findViewById(R.id.btn_back);
            View vMore = findViewById(R.id.btn_more);
            View vVol = findViewById(R.id.btn_volume);
            View vTr = findViewById(R.id.btn_translate);
            boolean showVol = vVol != null && vVol.getVisibility() == View.VISIBLE;
            boolean showTr = vTr != null && vTr.getVisibility() == View.VISIBLE;
            int vc = 1 + (showVol ? 1 : 0) + (showTr ? 1 : 0);
            int total = (1 + vc) * topBtn + (vc + 2) * gap;

            int top = (int) Math.max(h * 0.04f, 4 * d);
            int minY = (int) Math.ceil(com.crmusic.legacy.util.UiForm.minYForWidth(w, h, total))
                    + gap;
            if (top < minY) top = minY;

            int chord = com.crmusic.legacy.util.UiForm.chordWidth(w, h, top);
            while (chord < total && top < h * 0.12f) {
                top += gap;
                chord = com.crmusic.legacy.util.UiForm.chordWidth(w, h, top);
            }
            int m = Math.max(0, (w - chord) / 2 + gap);
            int pad = Math.max(3, (int) (topBtn * 0.16f));
            com.crmusic.legacy.util.UiForm.setSize(vBack, topBtn);
            com.crmusic.legacy.util.UiForm.setSize(vMore, topBtn);
            com.crmusic.legacy.util.UiForm.setSize(vVol, topBtn);
            com.crmusic.legacy.util.UiForm.setSize(vTr, topBtn);
            setBtnPadding(vBack, pad);
            setBtnPadding(vMore, pad);
            setBtnPadding(vVol, pad);
            setBtnPadding(vTr, pad);
            com.crmusic.legacy.util.UiForm.setMargins(vBack, m, top, 0, 0);

            int right = m;
            com.crmusic.legacy.util.UiForm.setMargins(vMore, 0, top, right, 0);
            right += topBtn + gap;
            if (showVol) {
                com.crmusic.legacy.util.UiForm.setMargins(vVol, 0, top, right, 0);
                right += topBtn + gap;
            }
            if (showTr) {
                com.crmusic.legacy.util.UiForm.setMargins(vTr, 0, top, right, 0);
            }
            return top + topBtn;
        } catch (Throwable t) {
            return 0;
        }
    }

    private void setBtnPadding(View v, int p) {
        if (v == null) return;
        try {
            v.setPadding(p, p, p, p);
        } catch (Throwable ignored) {
        }
    }

    private void setSp(TextView tv, float sp) {
        if (tv == null) return;
        try {
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp);
        } catch (Throwable ignored) {
        }
    }

    private void shrinkFirstBlockPadding(View root, int top) {
        try {
            if (root instanceof android.view.ViewGroup && ((android.view.ViewGroup) root).getChildCount() > 0) {
                View c = ((android.view.ViewGroup) root).getChildAt(0);
                if (c != null) c.setPadding(c.getPaddingLeft(), top, c.getPaddingRight(), c.getPaddingBottom());
            }
        } catch (Throwable ignored) {
        }
    }

    private void setSidePadding(View v, int pad) {
        if (v == null) return;
        v.setPadding(pad, v.getPaddingTop(), pad, v.getPaddingBottom());
    }

    private void clearSidePadding(View root) {
        if (root == null) return;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View c = vg.getChildAt(i);
                if (c == null) continue;

                c.setPadding(0, c.getPaddingTop(), 0, c.getPaddingBottom());
                clearSidePadding(c);
            }
        }
    }

    private void fitRoundCover(int barTop) {
        try {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            if (coverImageLarge == null) return;
            float d = dm.density;

            int titleH = measuredH(songTitleLarge, (int) (19 * d));
            int artistH = measuredH(songArtistLarge, (int) (15 * d));
            int top = pageDisplay != null ? pageDisplay.getPaddingTop() : (int) (dm.heightPixels * 0.16f);
            int bottomPad = pageDisplay != null ? pageDisplay.getPaddingBottom() : 0;

            int contentBottom = bottomPad > 0
                    ? dm.heightPixels - bottomPad
                    : (barTop > 0 ? barTop : dm.heightPixels);
            int safety = Math.max(1, (int) (2 * d));
            int avail = contentBottom - top - titleH - artistH - safety;
            int maxW = (int) (dm.widthPixels * 0.66f);
            int cover = Math.min(avail, maxW);
            if (cover < (int) (24 * d)) {
                coverImageLarge.setVisibility(View.GONE);
                return;
            }
            coverImageLarge.setVisibility(View.VISIBLE);
            com.crmusic.legacy.util.UiForm.setSize(coverImageLarge, cover);
        } catch (Throwable ignored) {
        }
    }

    private int measuredH(View v, int fallbackH) {
        if (v == null || v.getVisibility() == View.GONE) return 0;
        int hh = v.getHeight();
        if (hh <= 0) hh = fallbackH;
        try {
            android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp instanceof android.view.ViewGroup.MarginLayoutParams) {
                android.view.ViewGroup.MarginLayoutParams mlp = (android.view.ViewGroup.MarginLayoutParams) lp;
                hh += mlp.topMargin + mlp.bottomMargin;
            }
        } catch (Throwable ignored) {
        }
        return hh;
    }

    private void applyRoundControlsVisibility(int index) {
        if (playControlsBar == null) return;
        if (!com.crmusic.legacy.util.UiForm.isRound(this)) return;
        playControlsBar.setVisibility(index == PAGE_COVER ? View.VISIBLE : View.GONE);
    }

    private void applyWatchTopButtonsVisibility(int index) {
        if (!isWatchUi()) return;
        boolean hide = index == PAGE_LYRIC;
        try {
            View vBack = findViewById(R.id.btn_back);
            View vMore = findViewById(R.id.btn_more);
            if (vBack != null) vBack.setVisibility(hide ? View.GONE : View.VISIBLE);
            if (vMore != null) vMore.setVisibility(hide ? View.GONE : View.VISIBLE);
            if (btnVolume != null) {
                boolean showVol = getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                        .getBoolean("volume_button", false);
                btnVolume.setVisibility(hide ? View.GONE : (showVol ? View.VISIBLE : View.GONE));
            }
            if (btnTranslate != null) {
                btnTranslate.setVisibility(hide ? View.GONE
                        : (lyricHasTrans ? View.VISIBLE : View.GONE));
            }
            if (!hide && com.crmusic.legacy.util.UiForm.isRound(this)) {
                layoutRoundTopButtons();
            }
        } catch (Throwable ignored) {
        }
    }

    private void fitCompactSmallScreen(int barH, int extra) {
        try {
            if (com.crmusic.legacy.util.UiForm.isRound(this)) return;
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            float d = dm.density;
            int w = dm.widthPixels, h = dm.heightPixels;
            int minDp = (int) (Math.min(w, h) / d);
            int maxDp = (int) (Math.max(w, h) / d);

            if (minDp > 330 || (maxDp - minDp) > maxDp * 0.15f) return;

            int gap = Math.max(1, (int) (2 * d));
            View vRepeat = findViewById(R.id.btn_repeat);
            View vPrev = findViewById(R.id.btn_previous);
            View vPlay = findViewById(R.id.btn_play_pause);
            View vNext = findViewById(R.id.btn_next);
            View vHeart = findViewById(R.id.btn_heart);
            com.crmusic.legacy.util.UiForm.setMargins(vRepeat, 0, 0, gap, 0);
            com.crmusic.legacy.util.UiForm.setMargins(vPrev, 0, 0, 0, 0);
            com.crmusic.legacy.util.UiForm.setMargins(vPlay, gap, 0, gap, 0);
            com.crmusic.legacy.util.UiForm.setMargins(vNext, 0, 0, 0, 0);
            com.crmusic.legacy.util.UiForm.setMargins(vHeart, gap, 0, 0, 0);

            int pad = barH + extra;
            if (coverImageLarge != null) {
                com.crmusic.legacy.util.UiForm.setMargins(coverImageLarge, 0, 0, 0, 0);
            }
            if (songTitleLarge != null) {
                com.crmusic.legacy.util.UiForm.setMargins(songTitleLarge, 0, Math.max(1, (int) (4 * d)), 0, 0);
            }
            if (songArtistLarge != null) {
                com.crmusic.legacy.util.UiForm.setMargins(songArtistLarge, 0, Math.max(1, (int) (2 * d)), 0, 0);
            }
            if (pageDisplay != null) {
                int topPad = Math.max(4, (int) (8 * d));
                pageDisplay.setPadding(pageDisplay.getPaddingLeft(), topPad,
                        pageDisplay.getPaddingRight(), pad);
                if (coverImageLarge != null) {
                    int titleH = (int) (24 * d) + Math.max(1, (int) (4 * d));
                    int artistH = (int) (19 * d) + Math.max(1, (int) (2 * d));
                    int avail = h - topPad - pad - titleH - artistH - Math.max(1, (int) (3 * d));
                    int maxW = w - pageDisplay.getPaddingLeft() - pageDisplay.getPaddingRight();
                    int cover = Math.min(maxW, avail);
                    if (cover > (int) (24 * d)) {
                        coverImageLarge.setVisibility(View.VISIBLE);
                        com.crmusic.legacy.util.UiForm.setSize(coverImageLarge, cover);
                    }
                }
            }
            applyBottomPadding(pageDetail, pad);
            applyBottomPadding(pageQueue, pad);
            hideLyricHeaderForWatch();
            if (queueList != null) {
                queueList.setPadding(queueList.getPaddingLeft(), queueList.getPaddingTop(),
                        queueList.getPaddingRight(),
                        Math.max(1, (int) (Math.min(w, h) * 0.17f)));
            }
            compactQueueForWatch(Math.min(w, h));
        } catch (Throwable ignored) {
        }
    }

    private void initViews() {
        lrcParser = new LrcParser();
        lyricLineViews = new ArrayList<TextView>();

        pageDisplay = findViewById(R.id.page_display);
        pageDetail = findViewById(R.id.page_detail);
        pageQueue = findViewById(R.id.page_queue);

        coverImageLarge = (ImageView) findViewById(R.id.cover_image_large);
        if (coverImageLarge != null) {
            coverImageLarge.setOnKeyListener(new View.OnKeyListener() {
                @Override
                public boolean onKey(View v, int keyCode, android.view.KeyEvent e) {
                    if (e.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                    if (isSplitLandscape()) {

                        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
                            if (pageIndex == PAGE_QUEUE) focusQueuePanel(); else focusLyricPanel();
                            return true;
                        }
                        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                            if (pageIndex == PAGE_QUEUE) focusQueuePanel(); else showPage(PAGE_QUEUE);
                            return true;
                        }
                        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER
                                || keyCode == android.view.KeyEvent.KEYCODE_ENTER
                                || keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) {
                            togglePlayPause();
                            return true;
                        }
                        return false;
                    }
                    if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                            || keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER
                            || keyCode == android.view.KeyEvent.KEYCODE_ENTER) {
                        showPage(PAGE_LYRIC);
                        return true;
                    }
                    if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                        showPage(PAGE_QUEUE);
                        return true;
                    }
                    return false;
                }
            });
        }
        songTitleLarge = (TextView) findViewById(R.id.song_title_large);
        songArtistLarge = (TextView) findViewById(R.id.song_artist_large);
        songTitleDetail = (TextView) findViewById(R.id.song_title_detail);
        songArtistDetail = (TextView) findViewById(R.id.song_artist_detail);

        bindArtistClick((TextView) findViewById(R.id.queue_song_artist));

        if (songTitleDetail != null) {
            songTitleDetail.setOnKeyListener(new View.OnKeyListener() {
                @Override
                public boolean onKey(View v, int keyCode, android.view.KeyEvent e) {
                    if (e.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                    if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                        showPage(PAGE_COVER);
                        if (coverImageLarge != null) coverImageLarge.requestFocus();
                        return true;
                    }
                    return false;
                }
            });
        }
        lyricsScroll = (ScrollView) findViewById(R.id.lyrics_scroll);
        lyricsContainer = (WaveContainer) findViewById(R.id.lyrics_container);
        playControlsBar = findViewById(R.id.play_controls_container);

        btnPrevious = (ImageButton) findViewById(R.id.btn_previous);
        btnPlayPause = (ImageButton) findViewById(R.id.btn_play_pause);
        btnNext = (ImageButton) findViewById(R.id.btn_next);
        btnRepeat = (ImageView) findViewById(R.id.btn_repeat);
        btnHeart = (ImageView) findViewById(R.id.btn_heart);
        btnVolume = (ImageView) findViewById(R.id.btn_volume);

        boolean showVol = getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                .getBoolean("volume_button", false);
        if (btnVolume != null) {
            btnVolume.setVisibility(showVol ? View.VISIBLE : View.GONE);
        }

        btnTranslate = (ImageView) findViewById(R.id.btn_translate);
        if (btnTranslate != null) {
            btnTranslate.setVisibility(View.GONE);
            android.widget.FrameLayout.LayoutParams tlp =
                    (android.widget.FrameLayout.LayoutParams) btnTranslate.getLayoutParams();
            if (tlp != null) {
                tlp.rightMargin = dpToPx(showVol ? 84 : 48);
                btnTranslate.setLayoutParams(tlp);
            }
            btnTranslate.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { toggleTranslation(); }
            });
        }

        PorterDuffColorFilter purpleFilter = new PorterDuffColorFilter(ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN);
        btnPrevious.setColorFilter(purpleFilter);
        btnPlayPause.setColorFilter(purpleFilter);
        btnNext.setColorFilter(purpleFilter);
        btnRepeat.setColorFilter(purpleFilter);
        btnHeart.setColorFilter(purpleFilter);
        if (btnVolume != null) btnVolume.setColorFilter(purpleFilter);

        progressBar = (SeekBar) findViewById(R.id.progress_bar);
        timeCurrent = (TextView) findViewById(R.id.time_current);
        timeTotal = (TextView) findViewById(R.id.time_total);

        initQueuePage();

        btnPrevious.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { playPrevious(); }
        });
        btnPlayPause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { togglePlayPause(); }
        });

        btnPlayPause.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int action = event.getAction();
                if (action == MotionEvent.ACTION_DOWN) {
                    reloadFired = false;
                    v.postDelayed(longReloadRunnable, 5000);
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    v.removeCallbacks(longReloadRunnable);
                    if (action == MotionEvent.ACTION_UP && reloadFired) {
                        reloadFired = false;
                        return true;
                    }
                }
                return false;
            }
        });

        btnPlayPause.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, android.view.KeyEvent e) {
                if (keyCode != android.view.KeyEvent.KEYCODE_DPAD_CENTER
                        && keyCode != android.view.KeyEvent.KEYCODE_ENTER
                        && keyCode != android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                        && keyCode != android.view.KeyEvent.KEYCODE_SPACE) {
                    return false;
                }
                if (e.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                    if (e.getRepeatCount() == 0) {
                        reloadFired = false;
                        v.postDelayed(longReloadRunnable, 5000);
                    }
                    return true;
                }
                if (e.getAction() == android.view.KeyEvent.ACTION_UP) {
                    v.removeCallbacks(longReloadRunnable);
                    if (reloadFired) {
                        reloadFired = false;
                        return true;
                    }
                    v.performClick();
                    return true;
                }
                return true;
            }
        });
        btnNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { playNext(); }
        });
        btnRepeat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (serviceBound && playerService != null) {

                    playerService.cycleRepeatMode();
                    updateRepeatIcon();
                }
            }
        });
        btnHeart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {

                if (currentSongId <= 0) {
                    com.crmusic.legacy.util.ToastHelper.show(PlayerActivity.this, "当前歌曲无效, 无法收藏", Toast.LENGTH_SHORT);
                    return;
                }
                if (!serviceBound || playerService == null) {
                    com.crmusic.legacy.util.ToastHelper.show(PlayerActivity.this, "播放服务未就绪, 请稍后重试", Toast.LENGTH_SHORT);
                    return;
                }
                boolean wasFav = playerService.isFavorite(currentSongId);

                playerService.toggleFavorite(currentSongId,
                        songTitleLarge != null ? songTitleLarge.getText().toString() : null,
                        songArtistLarge != null ? songArtistLarge.getText().toString() : null,
                        currentCoverUrl);
                updateHeartIcon();

                com.crmusic.legacy.sync.SyncManager.onFavoriteChanged(
                        currentSongId, !wasFav, System.currentTimeMillis(),
                        songTitleLarge != null ? songTitleLarge.getText().toString() : null,
                        songArtistLarge != null ? songArtistLarge.getText().toString() : null,
                        currentCoverUrl);

            }
        });

        ImageButton btnBack = (ImageButton) findViewById(R.id.btn_back);
        btnBack.setColorFilter(purpleFilter);
        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });

        ImageView btnMore = (ImageView) findViewById(R.id.btn_more);
        btnMore.setColorFilter(purpleFilter);
        btnVolume.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showVolumeDialog(); }
        });
        btnMore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showMoreDialog(); }
        });

        final ImageView btnQueue = (ImageView) findViewById(R.id.btn_queue);
        if (btnQueue != null) {
            if (!isSplitLandscape()) {
                btnQueue.setVisibility(View.GONE);
            } else {
                btnQueue.setColorFilter(purpleFilter);
                btnQueue.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) { toggleSplitQueue(); }
                });
                layoutQueueButton();
            }
        }

        progressBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && serviceBound && playerService != null) {
                    playerService.seekTo(progress);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {

                if (serviceBound && playerService != null) playerService.refreshMediaState();
            }
        });
    }

    private void showVolumeDialog() {
        final android.media.AudioManager am =
                (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return;
        final int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
        final int cur = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);

        final android.widget.SeekBar seek = new android.widget.SeekBar(this);
        seek.setMax(max);
        seek.setProgress(cur);
        seek.setPadding(dpToPx(24), dpToPx(8), dpToPx(24), dpToPx(8));

        final android.widget.TextView valText = new android.widget.TextView(this);
        valText.setText(cur + " / " + max);
        valText.setGravity(android.view.Gravity.CENTER);
        valText.setTextColor(normalColor);

        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.addView(valText);
        box.addView(seek);

        final android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.volume_title)
                .setView(box)
                .setNegativeButton(getString(R.string.cancel), null);

        seek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                try {
                    am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, progress, 0);
                    valText.setText(progress + " / " + max);
                } catch (Throwable ignored) {
                }
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) {}
        });

        try {
            com.crmusic.legacy.util.DialogTint.applyAuto(this, b.show());
        } catch (Throwable t1) {
            try {
                android.app.AlertDialog retry = new android.app.AlertDialog.Builder(this, android.R.style.Theme_Holo_Light_Dialog)
                        .setTitle(R.string.volume_title)
                        .setView(box)
                        .setNegativeButton(getString(R.string.cancel), null)
                        .show();
                com.crmusic.legacy.util.DialogTint.applyAuto(this, retry);
            } catch (Throwable t2) {
                com.crmusic.legacy.util.ToastHelper.show(this, "无法打开音量调节", Toast.LENGTH_SHORT);
            }
        }
    }

    private void shareCurrentSong() {
        if (currentSongId <= 0) {
            com.crmusic.legacy.util.ToastHelper.show(this, "本地歌曲无法分享", Toast.LENGTH_SHORT);
            return;
        }
        com.crmusic.legacy.util.SongMenuHelper.shareSong(this, currentSongId);
    }

    private void showMoreDialog() {
        String songName = songTitleLarge.getText().toString();
        String songArtist = songArtistLarge.getText().toString();
        com.crmusic.legacy.model.Song song = new com.crmusic.legacy.model.Song(
                currentSongId, songName, songArtist, currentCoverUrl);

        String lyrics = lrcLines == null || lrcLines.isEmpty() ? null : lrcParser.getPlainText();
        com.crmusic.legacy.util.SongMenuHelper.showMenu(this, song, currentPlayUrl, lyrics,
                com.crmusic.legacy.util.SleepTimer.menuLabel(this),
                new Runnable() {
                    @Override
                    public void run() { showSleepTimerDialog(); }
                }, true);
    }

private void showSleepTimerDialog() {
        final int[] minutes = {5, 10, 30, 60, 120, 180, 300};
        final String[] labels = new String[minutes.length];
        for (int i = 0; i < minutes.length; i++) {
            labels[i] = getString(minuteLabelRes(i));
        }

        android.content.DialogInterface.OnClickListener onClick = new android.content.DialogInterface.OnClickListener() {
            @Override
            public void onClick(android.content.DialogInterface dialog, int which) {

                com.crmusic.legacy.util.SleepTimer.init(PlayerActivity.this);
                com.crmusic.legacy.util.SleepTimer.start(minutes[which]);
                com.crmusic.legacy.util.ToastHelper.show(PlayerActivity.this, getString(R.string.sleep_set_ok, labels[which]), Toast.LENGTH_SHORT);
            }
        };
        android.content.DialogInterface.OnClickListener offClick = new android.content.DialogInterface.OnClickListener() {
            @Override
            public void onClick(android.content.DialogInterface dialog, int which) {
                if (!com.crmusic.legacy.util.SleepTimer.isActive()) {
                    com.crmusic.legacy.util.ToastHelper.show(PlayerActivity.this, R.string.sleep_off_none, Toast.LENGTH_SHORT);
                    return;
                }
                com.crmusic.legacy.util.SleepTimer.cancel();
                com.crmusic.legacy.util.ToastHelper.show(PlayerActivity.this, R.string.sleep_off_ok, Toast.LENGTH_SHORT);
            }
        };

        try {
            android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
            builder.setTitle(R.string.sleep_timer);
            builder.setItems(labels, onClick);
            builder.setNegativeButton(R.string.sleep_off, offClick);
            builder.setPositiveButton(R.string.dl_ok, null);
            com.crmusic.legacy.util.DialogTint.applyAuto(this, builder.show());
        } catch (Throwable t1) {
            try {
                android.app.AlertDialog.Builder retry = new android.app.AlertDialog.Builder(this, android.R.style.Theme_Holo_Light_Dialog);
                retry.setTitle(R.string.sleep_timer);
                retry.setItems(labels, onClick);
                retry.setNegativeButton(R.string.sleep_off, offClick);
                retry.setPositiveButton(R.string.dl_ok, null);
                com.crmusic.legacy.util.DialogTint.applyAuto(this, retry.show());
            } catch (Throwable t2) {
                com.crmusic.legacy.util.ToastHelper.show(this, "无法打开弹窗", Toast.LENGTH_SHORT);
            }
        }
    }

    private static int minuteLabelRes(int index) {
        switch (index) {
            case 0: return R.string.sleep_5min;
            case 1: return R.string.sleep_10min;
            case 2: return R.string.sleep_30min;
            case 3: return R.string.sleep_60min;
            case 4: return R.string.sleep_2h;
            case 5: return R.string.sleep_3h;
            default: return R.string.sleep_5h;
        }
    }

    private void downloadSongWithLyrics(final String url, final String name, final String artist, final long songId) {

        com.crmusic.legacy.util.CRDownloadManager.downloadSongWithDialog(
                this, url, songId, name, artist, currentCoverUrl);
    }

    private static final int REQUEST_WRITE_STORAGE = 100;

    private void startDownloadWithPermission() {

        if (com.crmusic.legacy.util.CRDownloadManager.needsWritePermission(this)) {
            requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, REQUEST_WRITE_STORAGE);
            return;
        }
        downloadSongWithLyrics(pendingDownloadUrl, songTitleLarge.getText().toString(),
                songArtistLarge.getText().toString(), pendingDownloadSongId);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQUEST_WRITE_STORAGE) {
            if (grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                downloadSongWithLyrics(pendingDownloadUrl, songTitleLarge.getText().toString(),
                        songArtistLarge.getText().toString(), pendingDownloadSongId);
            } else {
                com.crmusic.legacy.util.ToastHelper.show(this, "需要存储权限才能下载", Toast.LENGTH_SHORT);
            }
        }
    }

    private void copyToClipboard(String text) {
        if (Sdk.VER >= 11) {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("crmusic", text));
        } else {
            android.text.ClipboardManager cm = (android.text.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setText(text);
        }
        com.crmusic.legacy.util.ToastHelper.show(this, R.string.copy_complete, Toast.LENGTH_SHORT);
    }

    private void loadData() {
        Intent intent = getIntent();
        autoPlay = intent.getBooleanExtra("auto_play", true);
        if ((!autoPlay || !freshIntent) && MusicPlayerService.hasPlayed()) {
            syncFromService();
            return;
        }
        currentSongId = intent.getLongExtra("song_id", 0);
        String songName = intent.getStringExtra("song_name");
        String songArtist = intent.getStringExtra("song_artist");
        currentCoverUrl = intent.getStringExtra("cover_url");
        currentPlayUrl = intent.getStringExtra("play_url");
        currentIndex = intent.getIntExtra("current_index", 0);

        long[] songIdArr = intent.getLongArrayExtra("song_ids");
        songIds = new ArrayList<Long>();
        if (songIdArr != null) {
            for (long id : songIdArr) songIds.add(id);
        }

        if (songIds.size() == 0 && currentSongId > 0) {
            songIds.add(currentSongId);
            currentIndex = 0;
        }
        songNames = intent.getStringArrayListExtra("song_names");
        songArtists = intent.getStringArrayListExtra("song_artists");
        coverUrls = intent.getStringArrayListExtra("cover_urls");
        playUrls = intent.getStringArrayListExtra("play_urls");

        int n = songIds.size();
        if (songNames == null) songNames = new ArrayList<String>();
        if (songArtists == null) songArtists = new ArrayList<String>();
        if (coverUrls == null) coverUrls = new ArrayList<String>();
        if (playUrls == null) playUrls = new ArrayList<String>();
        while (songNames.size() < n) songNames.add(songName != null ? songName : "");
        while (songArtists.size() < n) songArtists.add(songArtist != null ? songArtist : "");
        while (coverUrls.size() < n) coverUrls.add(currentCoverUrl != null ? currentCoverUrl : "");
        while (playUrls.size() < n) playUrls.add(currentPlayUrl != null ? currentPlayUrl : "");

        if (n > 0 && (currentIndex < 0 || currentIndex >= n)) currentIndex = 0;

        updateSongInfo(songName, songArtist, currentCoverUrl);
        loadLyrics(currentSongId);

    }

    private void initAmbient() {
        ambient = (AmbientBackgroundView) findViewById(R.id.ambient_background);
        if (ambient == null) return;
        extractOn = ThemeManager.isColorExtractOn(this);
        spotsOn = ThemeManager.isAmbientBlobsOn(this);
        ambient.setDarkMode(ThemeManager.isDarkMode(this));
        ambient.setBlobs(spotsOn);
        getWindow().getDecorView().getViewTreeObserver().addOnGlobalLayoutListener(fadeLayoutListener);
        applyAmbientUi();
        applyProgressAccent(lastPalette);
        applyAmbientVisibility();
    }

    private void applyAmbientUi() {
        if (!extractOn) return;
        clearBackground(R.id.play_controls_container);
        clearBackground(R.id.btn_previous);
        clearBackground(R.id.btn_play_pause);
        clearBackground(R.id.btn_next);
    }

    private void clearBackground(int id) {
        View v = findViewById(id);
        if (v == null) return;
        int pl = v.getPaddingLeft(), pt = v.getPaddingTop();
        int pr = v.getPaddingRight(), pb = v.getPaddingBottom();
        v.setBackgroundDrawable(null);
        v.setPadding(pl, pt, pr, pb);
        com.crmusic.legacy.util.FocusUtil.reapply(v, this);
    }

    private void applyAmbientVisibility() {
        if (ambient == null) return;
        boolean gradient = extractOn && colorsAvailable;
        ambient.setGradientEnabled(gradient);
        ambient.setVisibility((gradient || spotsOn) ? View.VISIBLE : View.GONE);
        applyLyricFades(gradient);
        applySystemBars();
    }

    private void applyLyricFades(boolean gradient) {
        if (!extractOn) return;
        View top = findViewById(R.id.lyrics_fade_top);
        View bot = findViewById(R.id.lyrics_fade_bottom);
        if (!gradient) {
            if (top != null && fadeTopColor != 0) {
                top.setBackgroundResource(R.drawable.ph_lyrics_fade_top);
                fadeTopColor = 0;
            }
            if (bot != null && fadeBottomColor != 0) {
                bot.setBackgroundResource(R.drawable.ph_lyrics_fade_bottom);
                fadeBottomColor = 0;
            }
            return;
        }
        if (ambient == null) return;
        int[] ambLoc = new int[2];
        ambient.getLocationInWindow(ambLoc);
        int cTop = sampleFadeColor(top, ambLoc, true);
        int cBot = sampleFadeColor(bot, ambLoc, false);
        if (cTop != 0 && cTop != fadeTopColor) {
            setFadeColor(top, cTop, true);
            fadeTopColor = cTop;
        }
        if (cBot != 0 && cBot != fadeBottomColor) {
            setFadeColor(bot, cBot, false);
            fadeBottomColor = cBot;
        }
    }

    private int sampleFadeColor(View v, int[] ambLoc, boolean top) {
        if (v == null || v.getVisibility() != View.VISIBLE || v.getHeight() <= 0) return 0;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        float y = loc[1] - ambLoc[1];
        if (!top) y += v.getHeight() - 1;
        return ambient.colorAtY(y);
    }

    private void setFadeColor(View v, int color, boolean top) {
        if (v == null || color == 0) return;
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(
                top ? android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM
                    : android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                new int[] { color, color & 0x00FFFFFF });
        v.setBackgroundDrawable(d);
    }

    private void applySystemBars() {
        if (ambient != null && extractOn) {
            int top = ambient.getGradientStartColor();
            int bottom = ambient.getGradientEndColor();
            if (top != 0) {
                com.crmusic.legacy.util.SystemBarHelper.setBarsFromGradient(this, top, bottom);
                return;
            }
        }
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);
    }

    private void updateSongInfo(String name, String artist, String coverUrl) {
        songTitleLarge.setText(name);
        songArtistLarge.setText(artist);
        songTitleDetail.setText(name);
        songArtistDetail.setText(artist);

        if (coverUrl != null && coverUrl.length() > 0) {

            final String bigCover = hdCoverUrl(coverUrl);

            Bitmap peek = null;
            try {
                peek = ImageLoader.getInstance(this).peekAnySize(bigCover);
                if (peek == null) peek = ImageLoader.getInstance(this).peekAnySize(coverUrl);
            } catch (Throwable ignored) {
            }
            if (peek != null) {
                coverImageLarge.setImageBitmap(peek);

                try {
                    int[] c = CoverPalette.extract(peek);
                    if (c != null) applyPalette(c);
                } catch (Throwable ignored) {
                }
            }

            ImageLoader.getInstance(this).loadImage(bigCover, coverImageLarge, 0, coverLoadCallback,
                    localCoverFile(currentSongId), currentSongId);
        } else {

            String local = localCoverFile(currentSongId);
            if (local != null) {
                ImageLoader.getInstance(this).loadImage("file://" + local, coverImageLarge, 0,
                        coverLoadCallback, null, currentSongId);
            } else {
                coverImageLarge.setImageBitmap(null);
                colorsAvailable = false;
                lastPalette = null;
                applyProgressAccent(null);
                applyAmbientVisibility();
            }
        }

        refreshQueuePage();

        Song song = new Song(currentSongId, name, artist, coverUrl);
        DatabaseHelper.getInstance(this).addHistoryAsync(song, currentPlayUrl);
    }

    private String localCoverFile(long songId) {
        if (songId <= 0) return null;
        try {
            java.io.File f = new java.io.File(
                    com.crmusic.legacy.util.CRDownloadManager.getDownloadDir(this), songId + ".jpg");
            if (f.exists() && f.length() > 0) return f.getAbsolutePath();
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String hdCoverUrl(String url) {
        if (url == null) return null;
        String s = url.replace("150y150", "600y600");
        if (!s.equals(url)) return s;
        return url.replace("300y300", "600y600");
    }

    private static String thumbCoverUrl(String url) {
        if (url == null) return null;
        if (url.contains("150y150")) return url;
        return url.replace("300y300", "150y150");
    }

    private void loadLyrics(final long songId) {
        final int request = ++lyricGeneration;
        lyricTransMap = null;
        lyricHasTrans = false;
        updateTranslateButton();
        lrcLines = null;
        hasTimedLrc = false;
        currentLrcIndex = -1;
        yrcLines = null;
        lineWords = null;
        karaokeTv = null;
        stopKaraokeTicker();
        isManualScroll = false;
        manualScrollHandler.removeCallbacks(resumeAutoScrollRunnable);
        clearLyricLines();
        addNoLyricsLine();

        if (songId == 0) return;
        Log.d(TAG, "Loading lyrics for songId=" + songId);

        String localLyrics = com.crmusic.legacy.util.CRDownloadManager.readLocalLyrics(PlayerActivity.this, currentSongId);
        if (localLyrics != null && localLyrics.trim().length() > 0) {
            Log.d(TAG, "Using local lyrics for songId=" + songId);
            lrcLines = lrcParser.parse(localLyrics);
            hasTimedLrc = lrcParser.hasTimedLines();

            int flag = com.crmusic.legacy.util.CRDownloadManager
                    .readManifestTransFlag(PlayerActivity.this, currentSongId);
            if (flag != com.crmusic.legacy.util.CRDownloadManager.LYRIC_TRANS_NO) {
                String localTlyric = com.crmusic.legacy.util.CRDownloadManager
                        .readLocalTlyric(PlayerActivity.this, currentSongId);
                lyricTransMap = (localTlyric != null && localTlyric.length() > 0)
                        ? parseTranslation(localTlyric) : null;
                lyricHasTrans = lyricTransMap != null;
            } else {
                lyricTransMap = null;
                lyricHasTrans = false;
            }
            updateTranslateButton();
            if (lrcLines != null && lrcLines.size() > 0) {
                buildLyricViews();
                loadYrc(songId, request);
            }

            if (flag == com.crmusic.legacy.util.CRDownloadManager.LYRIC_TRANS_UNKNOWN
                    && lyricTransMap == null) {
                final long fId = currentSongId;
                ApiClient.loadLyrics2(fId, new ApiClient.LyricsCallback2() {
                    @Override
                    public void onResult(String lyrics, final String tlyric, final boolean hasTrans) {
                        if (tlyric == null || tlyric.trim().length() == 0) return;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (request != lyricGeneration) return;
                                lyricTransMap = parseTranslation(tlyric);
                                lyricHasTrans = lyricTransMap != null;
                                updateTranslateButton();
                                if (showTranslation && lyricHasTrans && lrcLines != null && !lrcLines.isEmpty()) {
                                    buildLyricViews();
                                    applyHighlightTo(currentLrcIndex);
                                    if (!isManualScroll) forceCenterCurrentLine();
                                }
                            }
                        });

                        try {
                            java.io.File tl = new java.io.File(
                                    com.crmusic.legacy.util.CRDownloadManager.getDownloadDir(PlayerActivity.this),
                                    fId + ".tlyric");
                            java.io.FileOutputStream fo = new java.io.FileOutputStream(tl);
                            fo.write(tlyric.getBytes("UTF-8"));
                            fo.close();
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
            return;
        }

        ApiClient.loadLyrics2(songId, new ApiClient.LyricsCallback2() {
            @Override
            public void onResult(final String lyrics, final String tlyric, final boolean hasTrans) {

                final LrcParser parsed = new LrcParser();
                final ArrayList<LrcParser.LrcLine> lines = parsed.parse(lyrics);
                final java.util.HashMap<Long, String> trans = hasTrans ? parseTranslation(tlyric) : null;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (request != lyricGeneration) return;
                        lrcParser = parsed;
                        lrcLines = lines;
                        hasTimedLrc = parsed.hasTimedLines();
                        lyricTransMap = trans;
                        lyricHasTrans = trans != null && !lines.isEmpty();
                        updateTranslateButton();
                        if (lrcLines != null && lrcLines.size() > 0) {
                            buildLyricViews();
                            loadYrc(songId, request);
                        }
                    }
                });
            }
        });
    }

    private void loadYrc(final long songId, final int request) {
        if (YrcMode.isOff(this)) {

            yrcLines = null;
            lineWords = null;
            stopKaraokeTicker();
            if (karaokeTv != null) {
                int idx = currentLrcIndex;
                karaokeTv = null;
                if (idx >= 0 && idx < lyricLineViews.size() && lrcLines != null
                        && idx < lrcLines.size()) {
                    lyricLineViews.get(idx).setText(buildLineText(idx));
                    lyricLineViews.get(idx).setTextColor(activeColor);
                }
            }
            return;
        }
        if (songId <= 0) return;

        String local = com.crmusic.legacy.util.CRDownloadManager.readLocalYrc(this, songId);
        if (local != null && local.length() > 0) {
            applyYrcRaw(local, request);
            return;
        }
        if (!YrcMode.allowReal(this)) {
            buildWordLines();
            return;
        }

        if (com.crmusic.legacy.util.CRDownloadManager.isSongDownloaded(this, songId)
                && com.crmusic.legacy.util.CRDownloadManager.readManifestYrcFlag(this, songId)
                == com.crmusic.legacy.util.CRDownloadManager.LYRIC_TRANS_NO) {
            buildWordLines();
            return;
        }
        final long fId = songId;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String raw = com.crmusic.legacy.api.YrcApi.fetch(fId);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (request != lyricGeneration) return;
                        if (raw != null && raw.length() > 0) {
                            applyYrcRaw(raw, request);

                            if (com.crmusic.legacy.util.CRDownloadManager
                                    .isSongDownloaded(PlayerActivity.this, fId)) {
                                try {
                                    java.io.File f = new java.io.File(
                                            com.crmusic.legacy.util.CRDownloadManager
                                                    .getDownloadDir(PlayerActivity.this), fId + ".yrc");
                                    java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
                                    fo.write(raw.getBytes("UTF-8"));
                                    fo.close();
                                    markManifestYrc(fId);
                                } catch (Throwable ignored) {
                                }
                            }
                        } else {
                            buildWordLines();
                        }
                    }
                });
            }
        }).start();
    }

    private void markManifestYrc(long songId) {
        try {
            java.io.File dir = com.crmusic.legacy.util.CRDownloadManager.getDownloadDir(this);
            java.io.File mf = new java.io.File(dir, songId + ".json");
            if (!mf.exists()) return;
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new java.io.FileInputStream(mf), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            org.json.JSONObject j = new org.json.JSONObject(sb.toString());
            j.put("hasYrc", true);
            java.io.FileOutputStream fo = new java.io.FileOutputStream(mf);
            fo.write(j.toString().getBytes("UTF-8"));
            fo.close();
        } catch (Throwable ignored) {
        }
    }

    private void applyYrcRaw(String raw, int request) {
        if (request != lyricGeneration) return;
        yrcLines = YrcParser.parse(raw);
        buildWordLines();
    }

    private void buildWordLines() {
        lineWords = null;
        if (lrcLines == null || lrcLines.isEmpty()) return;
        if (YrcMode.isOff(this)) return;

        boolean allowReal = YrcMode.allowReal(this) && yrcLines != null && !yrcLines.isEmpty();
        if (!allowReal) {

            refreshKaraokeOnCurrentLine();
            return;
        }

        ArrayList<ArrayList<YrcParser.Word>> out =
                new ArrayList<ArrayList<YrcParser.Word>>(lrcLines.size());
        for (int i = 0; i < lrcLines.size(); i++) {
            LrcParser.LrcLine line = lrcLines.get(i);
            ArrayList<YrcParser.Word> words = null;
            if (line.time >= 0) {
                YrcParser.YrcLine match = findYrcLine(line.time);
                if (match != null && !match.meta
                        && match.words != null && !match.words.isEmpty()
                        && normalizeLyric(match.text).equals(normalizeLyric(line.text))) {
                    words = match.words;
                }
            }
            out.add(words);
        }
        lineWords = out;
        refreshKaraokeOnCurrentLine();
    }

    private void refreshKaraokeOnCurrentLine() {
        if (currentLrcIndex >= 0 && currentLrcIndex < lyricLineViews.size()) {
            TextView tv = lyricLineViews.get(currentLrcIndex);
            if (tv != null) {
                tv.setText(buildLineText(currentLrcIndex));
                tv.setTextColor(activeColor);
                applyKaraokeTo(tv, currentLrcIndex);
            }
        }
        if (karaokeTv != null) startKaraokeTicker();
        else stopKaraokeTicker();
    }

    private YrcParser.YrcLine findYrcLine(long time) {
        if (yrcLines == null) return null;
        YrcParser.YrcLine best = null;
        long bestDiff = Long.MAX_VALUE;
        for (int i = 0; i < yrcLines.size(); i++) {
            YrcParser.YrcLine y = yrcLines.get(i);
            if (y == null || y.meta) continue;
            long diff = Math.abs(y.start - time);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = y;
            }
        }
        return bestDiff <= 400 ? best : null;
    }

    private static String normalizeLyric(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\u3000') continue;
            sb.append(c);
        }
        return sb.toString();
    }

    private java.util.HashMap<Long, String> parseTranslation(String tlyric) {
        if (tlyric == null || tlyric.trim().length() == 0) return null;
        try {

            LrcParser transParser = new LrcParser();
            java.util.ArrayList<LrcParser.LrcLine> lines = transParser.parse(tlyric);
            if (lines == null || lines.size() == 0) return null;
            java.util.HashMap<Long, String> map = new java.util.HashMap<Long, String>();
            for (LrcParser.LrcLine ln : lines) {
                if (ln.time >= 0 && ln.text != null && ln.text.trim().length() > 0) {
                    map.put(Long.valueOf(ln.time), ln.text);
                }
            }
            return map.size() > 0 ? map : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private void updateTranslateButton() {
        if (btnTranslate == null) return;
        if (com.crmusic.legacy.util.UiForm.isRound(this)) {

            if (songTitleDetail != null) songTitleDetail.setPadding(songTitleDetail.getPaddingLeft(), 0, 0, 0);
            if (songArtistDetail != null) songArtistDetail.setPadding(songArtistDetail.getPaddingLeft(), 0, 0, 0);
            btnTranslate.setVisibility(lyricHasTrans ? View.VISIBLE : View.GONE);
            if (lyricHasTrans) {
                btnTranslate.setColorFilter(new PorterDuffColorFilter(
                        showTranslation ? ThemeColors.get(this, R.attr.accent, 0xFF3D2855) : normalColor,
                        PorterDuff.Mode.SRC_IN));
            }
            applyWatchTopButtonsVisibility(pageIndex);
            layoutQueueButton();
            return;
        }

        int right = dpToPx(lyricHasTrans ? (btnVolume.getVisibility() == View.VISIBLE ? 124 : 88)
                : (btnVolume.getVisibility() == View.VISIBLE ? 88 : 48));
        songTitleDetail.setPadding(songTitleDetail.getPaddingLeft(), 0, right, 0);
        songArtistDetail.setPadding(songArtistDetail.getPaddingLeft(), 0, right, 0);
        if (!lyricHasTrans) {
            btnTranslate.setVisibility(View.GONE);
            applyWatchTopButtonsVisibility(pageIndex);
            layoutQueueButton();
            return;
        }
        btnTranslate.setVisibility(View.VISIBLE);
        btnTranslate.setColorFilter(new PorterDuffColorFilter(
                showTranslation ? ThemeColors.get(this, R.attr.accent, 0xFF3D2855) : normalColor,
                PorterDuff.Mode.SRC_IN));
        applyWatchTopButtonsVisibility(pageIndex);
        layoutQueueButton();
    }

    private void toggleTranslation() {
        showTranslation = !showTranslation;
        getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                .edit().putBoolean("lyric_translate", showTranslation).commit();
        updateTranslateButton();
        if (lrcLines != null && lrcLines.size() > 0) {
            final int keepIndex = currentLrcIndex;
            buildLyricViews();

            applyHighlightTo(keepIndex);

            forceCenterCurrentLine();
        }
    }

    private void applyHighlightTo(int idx) {
        if (lyricLineViews == null) return;
        for (int i = 0; i < lyricLineViews.size(); i++) {
            TextView tv = lyricLineViews.get(i);
            if (tv == null) continue;
            if (i == idx) {
                tv.setTextColor(activeColor);
                if (serviceBound && playerService != null) {
                    karaokeClock.now = playerService.getCurrentPosition();
                }
                applyKaraokeTo(tv, i);
                if (karaokeTv == tv) startKaraokeTicker();
                animateLyricSize(tv, 1f, LYRIC_SIZE_ACTIVE / LYRIC_SIZE_NORMAL);
                tv.setTypeface(null, android.graphics.Typeface.BOLD);
            } else {
                if (karaokeTv == tv) {
                    karaokeTv = null;
                    tv.setText(buildLineText(i));
                }
                tv.setTextColor(normalColor);
                animateLyricSize(tv, LYRIC_SIZE_ACTIVE / LYRIC_SIZE_NORMAL, 1f);
                tv.setTypeface(null, android.graphics.Typeface.NORMAL);
            }
        }
    }

    private final class KaraokeSpan extends android.text.style.CharacterStyle {
        private final long start;
        private final long end;
        private final int sung;
        private final int unsung;

        KaraokeSpan(long start, long end, int sung, int unsung) {
            this.start = start;
            this.end = end;
            this.sung = sung;
            this.unsung = unsung;
        }

        @Override
        public void updateDrawState(android.text.TextPaint tp) {
            long now = karaokeClock.now;
            if (now >= end) {
                tp.setColor(sung);
            } else if (now <= start) {
                tp.setColor(unsung);
            } else {

                float f = (float) (now - start) / (float) (end - start);
                tp.setColor(blendColor(unsung, sung, f));
            }
        }
    }

    private static int blendColor(int from, int to, float f) {
        if (f <= 0f) return from;
        if (f >= 1f) return to;
        int a = (int) (android.graphics.Color.alpha(from)
                + (android.graphics.Color.alpha(to) - android.graphics.Color.alpha(from)) * f);
        int r = (int) (android.graphics.Color.red(from)
                + (android.graphics.Color.red(to) - android.graphics.Color.red(from)) * f);
        int g = (int) (android.graphics.Color.green(from)
                + (android.graphics.Color.green(to) - android.graphics.Color.green(from)) * f);
        int b = (int) (android.graphics.Color.blue(from)
                + (android.graphics.Color.blue(to) - android.graphics.Color.blue(from)) * f);
        return android.graphics.Color.argb(a, r, g, b);
    }

    private void applyKaraokeTo(TextView tv, int index) {
        if (tv == null) return;
        if (lrcLines == null || index < 0 || index >= lrcLines.size()) return;
        if (YrcMode.isOff(this)) return;

        LrcParser.LrcLine line = lrcLines.get(index);
        if (line.time < 0) return;

        ArrayList<YrcParser.Word> words = null;
        if (lineWords != null && index < lineWords.size()) {
            words = lineWords.get(index);
        }
        if (words == null || words.isEmpty()) {

            if (!YrcMode.allowFake(this)) return;
            long lineEnd = (index + 1 < lrcLines.size())
                    ? lrcLines.get(index + 1).time : line.time + 4000;
            if (lineEnd <= line.time) lineEnd = line.time + 4000;

            int chars = 0;
            for (int i = 0; i < line.text.length(); i++) {
                if (!isLyricSpace(line.text.charAt(i))) chars++;
            }
            if (chars <= 0) return;
            long est = (long) chars * 380L + 250L;
            long avail = lineEnd - line.time;
            long dur = avail < est ? avail : est;
            words = YrcParser.pseudoWords(line.time, line.time + dur, line.text);
            if (words == null || words.isEmpty()) return;
        }

        CharSequence base = buildLineText(index);
        android.text.SpannableString ss;
        if (base instanceof android.text.SpannableString) {
            ss = (android.text.SpannableString) base;
        } else {
            ss = new android.text.SpannableString(base);
        }

        String lineText = lrcLines.get(index).text;

        int cursor = 0;
        int spanCount = 0;
        for (int i = 0; i < words.size(); i++) {
            YrcParser.Word w = words.get(i);
            if (w == null || w.text == null || w.text.length() == 0) continue;
            while (cursor < lineText.length() && isLyricSpace(lineText.charAt(cursor))) cursor++;
            if (cursor >= lineText.length()) break;
            int spanStart = cursor;
            int need = 0;
            for (int k = 0; k < w.text.length(); k++) {
                if (!isLyricSpace(w.text.charAt(k))) need++;
            }
            for (int k = 0; k < need && cursor < lineText.length(); k++) {
                while (cursor < lineText.length() && isLyricSpace(lineText.charAt(cursor))) cursor++;
                if (cursor < lineText.length()) cursor++;
            }
            if (cursor > spanStart) {
                ss.setSpan(new KaraokeSpan(w.start, w.end, activeColor, normalColor),
                        spanStart, cursor,
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                spanCount++;
            }
        }
        if (spanCount == 0) return;
        tv.setText(ss);
        karaokeTv = tv;
    }

    private static boolean isLyricSpace(char c) {
        return c == ' ' || c == '\t' || c == '\u3000';
    }

    private void startKaraokeTicker() {
        if (karaokeHandler == null) karaokeHandler = new Handler();
        if (karaokeRunning) return;
        if (!isLyricPageShowing()) return;
        karaokeRunning = true;
        karaokeHandler.postDelayed(karaokeRunnable, 100);
    }

    private void stopKaraokeTicker() {
        karaokeRunning = false;
        if (karaokeHandler != null) karaokeHandler.removeCallbacks(karaokeRunnable);
    }

    private final Runnable karaokeRunnable = new Runnable() {
        @Override
        public void run() {
            if (!karaokeRunning) return;
            try {
                if (serviceBound && playerService != null
                        && isLyricPageShowing()
                        && playerService.isPlaying()
                        && karaokeTv != null
                        && karaokeTv.getVisibility() == View.VISIBLE) {
                    karaokeClock.now = playerService.getCurrentPosition();
                    karaokeTv.invalidate();
                }
            } catch (Throwable ignored) {
            }
            if (karaokeRunning) karaokeHandler.postDelayed(this, 100);
        }
    };

    private void forceCenterCurrentLine() {
        try {
            final int idx = currentLrcIndex;
            if (idx < 0 || idx >= lyricLineViews.size()) return;
            final View target = lyricLineViews.get(idx);
            if (target == null) return;
            target.post(new Runnable() {
                @Override
                public void run() {
                    int scrollY = target.getTop()
                            + (target.getHeight() / 2)
                            - (lyricsScroll.getHeight() / 2);
                    if (scrollY < 0) scrollY = 0;
                    if (isElasticScroll()) {
                        startSpringScroll(scrollY);
                    } else if (isEaseScroll()) {
                        startEaseScroll(scrollY);
                    } else {
                        stopSpring();
                        lyricsScroll.smoothScrollTo(0, scrollY);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private void clearLyricLines() {
        lyricLineViews.clear();
        lyricsContainer.removeAllViews();
        stopSpring();

        boldSwitchHandler.removeCallbacks(boldOnRunnable);
        boldSwitchHandler.removeCallbacks(boldOffRunnable);
        boldSwitchTarget = null;
        normalSwitchTarget = null;
        karaokeTv = null;
    }

    private void addNoLyricsLine() {
        TextView tv = new TextView(this);
        tv.setText(R.string.no_lyrics);
        tv.setTextSize(15);
        tv.setTextColor(normalColor);
        tv.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dpToPx(60);
        lp.bottomMargin = dpToPx(60);
        tv.setLayoutParams(lp);
        lyricsContainer.addView(tv);
    }

    private static final class DimSpan extends android.text.style.CharacterStyle {
        private final float factor;
        DimSpan(float factor) { this.factor = factor; }
        @Override
        public void updateDrawState(android.text.TextPaint tp) {
            int c = tp.getColor();
            int a = (int) (((c >>> 24) & 0xFF) * factor);
            tp.setColor((c & 0x00FFFFFF) | (a << 24));
        }
    }

    private void buildLyricViews() {
        clearLyricLines();
        lastLyricAlign = lyricAlignGravity();
        for (int i = 0; i < lrcLines.size(); i++) {
            LrcParser.LrcLine line = lrcLines.get(i);
            final int lineIndex = i;
            final long lineTime = line.time;

            TextView tv = new TextView(this);

            tv.setText(buildLineText(lineIndex));
            tv.setTextSize(LYRIC_SIZE_NORMAL);
            tv.setTextColor(normalColor);
            tv.setGravity(lyricAlignGravity());
            tv.setLineSpacing(0, 1.4f);
            int vp = lyricLineVPadDp();
            tv.setPadding(dpToPx(24), dpToPx(vp), dpToPx(lyricLineRightPadDp()), dpToPx(vp));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
            tv.setLayoutParams(lp);

            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (serviceBound && playerService != null) {
                        playerService.seekTo((int) lineTime);
                        isManualScroll = false;
                        manualScrollHandler.removeCallbacks(resumeAutoScrollRunnable);
                        syncLyricLine((int) lineTime);
                    }
                }
            });
            if (isSplitLandscape()) {

                tv.setOnKeyListener(new View.OnKeyListener() {
                    @Override
                    public boolean onKey(View v, int keyCode, android.view.KeyEvent e) {
                        if (e.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                            if (coverImageLarge != null) coverImageLarge.requestFocus();
                            return true;
                        }
                        return false;
                    }
                });
            }

            lyricLineViews.add(tv);
            lyricsContainer.addView(tv);
        }
    }

    private CharSequence buildLineText(int index) {
        LrcParser.LrcLine line = lrcLines.get(index);
        String trans = null;
        if (showTranslation && lyricTransMap != null && line.time >= 0) {
            trans = lyricTransMap.get(Long.valueOf(line.time));
        }
        if (trans != null && trans.length() > 0) {
            android.text.SpannableString ss = new android.text.SpannableString(
                    line.text + "\n" + trans);
            int splitAt = line.text.length() + 1;
            ss.setSpan(new DimSpan(0.74f), splitAt, ss.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new android.text.style.RelativeSizeSpan(0.86f), splitAt, ss.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return ss;
        }
        return line.text;
    }

    private void syncLyricLine(int currentTimeMs) {
        if (lrcLines == null || lrcLines.size() == 0 || lyricLineViews.size() == 0) return;
        if (!hasTimedLrc) return;

        int index = lrcParser.getCurrentLineIndex(currentTimeMs);
        if (index < 0 || index >= lrcLines.size()) index = 0;

        if (index == currentLrcIndex) return;

        ensureLyricSpacing();

        boldSwitchHandler.removeCallbacks(boldOnRunnable);
        boldSwitchHandler.removeCallbacks(boldOffRunnable);
        boldSwitchTarget = null;
        normalSwitchTarget = null;

        if (currentLrcIndex >= 0 && currentLrcIndex < lyricLineViews.size()) {
            TextView oldTv = lyricLineViews.get(currentLrcIndex);
            if (karaokeTv == oldTv) {
                karaokeTv = null;
                oldTv.setText(buildLineText(currentLrcIndex));
            }
            oldTv.setTextColor(normalColor);
            animateLyricSize(oldTv, LYRIC_SIZE_ACTIVE / LYRIC_SIZE_NORMAL, 1f);
            normalSwitchTarget = oldTv;
            boldSwitchHandler.postDelayed(boldOffRunnable, LYRIC_ANIM_MS / 2);
        }

        currentLrcIndex = index;
        TextView newTv = lyricLineViews.get(currentLrcIndex);
        newTv.setTextColor(activeColor);
        karaokeClock.now = currentTimeMs;
        applyKaraokeTo(newTv, currentLrcIndex);
        if (karaokeTv == newTv) startKaraokeTicker();
        animateLyricSize(newTv, 1f, LYRIC_SIZE_ACTIVE / LYRIC_SIZE_NORMAL);
        boldSwitchTarget = newTv;
        boldSwitchHandler.postDelayed(boldOnRunnable, LYRIC_ANIM_MS / 2);

        if (!isManualScroll) {
            scrollToCurrentLine();
        }
    }

    private void scrollToCurrentLine() {
        if (currentLrcIndex < 0 || currentLrcIndex >= lyricLineViews.size()) return;

        final TextView targetView = lyricLineViews.get(currentLrcIndex);
        targetView.post(new Runnable() {
            @Override
            public void run() {

                int applied = (currentLrcIndex >= 0 && currentLrcIndex < lineOffsets.length)
                        ? lineOffsets[currentLrcIndex] : 0;
                int scrollY = targetView.getTop() - applied - lyricsScroll.getHeight() / 2 + targetView.getHeight() / 2;
                if (isElasticScroll()) {
                    startSpringScroll(scrollY);
                } else if (isEaseScroll()) {
                    startEaseScroll(scrollY);
                } else {
                    stopSpring();
                    if (isNoLyricAnim()) {
                        lyricsScroll.scrollTo(0, scrollY);
                    } else {
                        lyricsScroll.smoothScrollTo(0, scrollY);
                    }
                }
            }
        });
    }

    private float springMass = 0.84f, springDamp = 10.8f, springStiff = 118f;
    private final Handler springHandler = new Handler();
    private boolean springRunning = false;
    private float springPos, springVel, springTarget, springMax;
    private long springLastTick;

    private static final int WAVE_MAX_LINES = 16;

    private static final int WAVE_MAX_LINES_LITE = 10;
    private int[] waveIdx = new int[0];
    private float[] waveDelayMs = new float[0];
    private float[] waveStart = new float[0];
    private float[] wavePos = new float[0];
    private float[] waveVel = new float[0];
    private boolean[] waveStarted = new boolean[0];
    private long waveT0;

    private boolean springLiteMode;

    private int[] lineOffsets = new int[0];

    private final Runnable springTick = new Runnable() {
        @Override
        public void run() {
            if (isManualScroll) {
                stopSpring();
                return;
            }
            long now = SystemClock.uptimeMillis();
            float dt = (now - springLastTick) / 1000f;
            if (dt < 0.001f) dt = 0.001f;
            if (dt > 0.033f) dt = 0.033f;
            springLastTick = now;

            int steps = Math.max(1, Math.round(dt / 0.0167f));
            float h = dt / steps;

            if (waveIdx.length > 0) {
                long elapsed = now - waveT0;
                for (int j = 0; j < waveIdx.length; j++) {
                    if (!waveStarted[j] && elapsed >= waveDelayMs[j]) {
                        waveStarted[j] = true;
                        wavePos[j] = waveStart[j];
                        waveVel[j] = 0f;
                    }
                }
            }
            for (int s = 0; s < steps; s++) {

                float f = -springStiff * (springPos - springTarget);
                springVel += ((f - springDamp * springVel) / springMass) * h;
                springPos += springVel * h;

                for (int j = 0; j < waveIdx.length; j++) {
                    if (!waveStarted[j]) continue;
                    float fw = -springStiff * (wavePos[j] - springTarget);
                    waveVel[j] += ((fw - springDamp * waveVel[j]) / springMass) * h;
                    wavePos[j] += waveVel[j] * h;
                }
            }

            if (springPos < 0f) { springPos = 0f; if (springVel < 0f) springVel = 0f; }
            if (springPos > springMax) { springPos = springMax; if (springVel > 0f) springVel = 0f; }
            for (int j = 0; j < waveIdx.length; j++) {
                if (wavePos[j] < 0f) { wavePos[j] = 0f; if (waveVel[j] < 0f) waveVel[j] = 0f; }
                if (wavePos[j] > springMax) { wavePos[j] = springMax; if (waveVel[j] > 0f) waveVel[j] = 0f; }
            }
            lyricsScroll.scrollTo(0, Math.round(springPos));
            if (waveIdx.length > 0) {
                applyWave();
            }

            boolean settled = Math.abs(springPos - springTarget) < 0.5f && Math.abs(springVel) < 5f;
            if (settled && waveIdx.length > 0) {
                for (int j = 0; j < waveIdx.length; j++) {
                    if (Math.abs(wavePos[j] - springTarget) >= 0.5f || Math.abs(waveVel[j]) >= 5f) {
                        settled = false;
                        break;
                    }
                }
            }
            if (settled) {
                springPos = springTarget;
                lyricsScroll.scrollTo(0, Math.round(springTarget));
                if (waveIdx.length > 0) {
                    for (int j = 0; j < waveIdx.length; j++) wavePos[j] = springTarget;
                    applyWave();
                }
                stopSpring();
                return;
            }

            springHandler.postDelayed(this, springLiteMode ? 33 : 16);
        }
    };

    private void startSpringScroll(int target) {
        stopEase();
        int max = 0;
        if (lyricsScroll.getChildCount() > 0) {
            max = lyricsScroll.getChildAt(0).getHeight() - lyricsScroll.getHeight();
        }
        springMax = Math.max(0, max);
        springTarget = Math.max(0f, Math.min(target, springMax));
        if (!springRunning) {
            springPos = lyricsScroll.getScrollY();
            springVel = 0f;
            springLastTick = SystemClock.uptimeMillis();
            springLiteMode = isElasticLite();

            float lineH = avgRowHeight(0);
            if (lineH <= 0) lineH = 60;
            float disp = Math.abs(springTarget - springPos);
            if (disp <= 0.55f * lineH) { springMass = 0.8f; springDamp = 9.2f; springStiff = 132f; }
            else if (disp <= 1.1f * lineH) { springMass = 0.84f; springDamp = 10.8f; springStiff = 118f; }
            else { springMass = 0.88f; springDamp = 12.8f; springStiff = 104f; }
            if (isStaggerWave()) {
                startWave();
            } else {

                waveIdx = new int[0];
                waveDelayMs = new float[0];
            }
            springRunning = true;
            springHandler.removeCallbacks(springTick);
            springHandler.post(springTick);
        }
    }

    private final Handler easeHandler = new Handler();
    private boolean easeRunning;
    private float easeFrom, easeTo;
    private long easeStartMs;
    private int easeDurMs;

    private final Runnable easeTick = new Runnable() {
        @Override
        public void run() {
            if (!easeRunning) return;
            if (isManualScroll) {
                stopEase();
                return;
            }
            long now = SystemClock.uptimeMillis();
            float t = easeDurMs <= 0 ? 1f : (now - easeStartMs) / (float) easeDurMs;
            if (t >= 1f) {
                lyricsScroll.scrollTo(0, Math.round(easeTo));
                easeRunning = false;
                return;
            }
            float inv = 1f - t;
            float e = 1f - inv * inv * inv;
            lyricsScroll.scrollTo(0, Math.round(easeFrom + (easeTo - easeFrom) * e));
            easeHandler.postDelayed(this, 16);
        }
    };

    private void startEaseScroll(int target) {
        stopSpring();
        int max = 0;
        if (lyricsScroll.getChildCount() > 0) {
            max = lyricsScroll.getChildAt(0).getHeight() - lyricsScroll.getHeight();
        }
        max = Math.max(0, max);
        float to = Math.max(0f, Math.min(target, max));
        float from = lyricsScroll.getScrollY();
        float lineH = avgRowHeight(0);
        if (lineH <= 0f) lineH = 60f;
        float rows = Math.abs(to - from) / lineH;
        int dur = (int) (300f + rows * 58f);
        if (dur < 320) dur = 320;
        if (dur > 760) dur = 760;
        easeFrom = from;
        easeTo = to;
        easeDurMs = dur;
        easeStartMs = SystemClock.uptimeMillis();
        easeRunning = true;
        easeHandler.removeCallbacks(easeTick);
        easeHandler.post(easeTick);
    }

    private void stopEase() {
        easeRunning = false;
        easeHandler.removeCallbacks(easeTick);
    }

    private void stopSpring() {
        stopEase();
        springRunning = false;
        springVel = 0f;
        springHandler.removeCallbacks(springTick);

        if (lineOffsets.length > 0) {
            for (int j = 0; j < lineOffsets.length; j++) lineOffsets[j] = 0;
            lyricsContainer.setWaveOffsets(lineOffsets);
        }
        waveIdx = new int[0];
        waveDelayMs = new float[0];
    }

    private void startWave() {
        int n = lyricLineViews.size();
        if (n == 0) return;
        int firstVisible = 0;
        for (int i = 0; i < n; i++) {
            TextView tv = lyricLineViews.get(i);
            if (tv.getTop() + tv.getHeight() > springPos) { firstVisible = i; break; }
        }
        int from = Math.max(0, firstVisible - 2);
        int to = Math.min(n, firstVisible + (isElasticLite() ? WAVE_MAX_LINES_LITE : WAVE_MAX_LINES));
        int count = to - from;
        if (count <= 0) return;
        waveIdx = new int[count];
        waveDelayMs = new float[count];
        waveStart = new float[count];
        wavePos = new float[count];
        waveVel = new float[count];
        waveStarted = new boolean[count];

        float rowPitch = avgRowHeight(from);
        float step = rowPitch > 0 ? 0.05f * rowPitch / dpToPx(72) : 0.05f;
        if (step < 0.012f) step = 0.012f;
        if (step > 0.05f) step = 0.05f;
        float d = step;
        for (int j = 0; j < count; j++) {
            int i = from + j;
            waveIdx[j] = i;
            waveStart[j] = springPos;
            wavePos[j] = springPos;
            if (i < firstVisible) {
                waveDelayMs[j] = 0f;
            } else {
                waveDelayMs[j] = d * 1000f;
                if (i <= currentLrcIndex) d += step;
                else d /= 1.05f;
            }
        }
        waveT0 = SystemClock.uptimeMillis();
    }

    private void applyWave() {
        if (waveIdx.length == 0) return;
        int n = lyricLineViews.size();
        if (lineOffsets.length != n) lineOffsets = new int[n];
        for (int j = 0; j < waveIdx.length; j++) {
            int i = waveIdx[j];
            if (i >= lineOffsets.length) continue;
            lineOffsets[i] = Math.round(springPos - wavePos[j]);
        }
        clampWaveOffsets();
        lyricsContainer.setWaveOffsets(lineOffsets);
    }

    private void clampWaveOffsets() {
        if (waveIdx.length < 2) return;
        float lineH = avgRowHeight(waveIdx[0]);
        if (lineH <= 0f) return;
        int maxGap = Math.max(1, Math.round(0.42f * lineH));
        int prev = 0;
        boolean hasPrev = false;
        for (int j = 0; j < waveIdx.length; j++) {
            int i = waveIdx[j];
            if (i >= lineOffsets.length) continue;
            if (!hasPrev) {
                prev = lineOffsets[i];
                hasPrev = true;
                continue;
            }
            int cur = lineOffsets[i];
            if (cur - prev > maxGap) cur = prev + maxGap;
            else if (prev - cur > maxGap) cur = prev - maxGap;
            lineOffsets[i] = cur;
            prev = cur;
        }
    }

    private float avgRowHeight(int from) {
        int n = lyricLineViews.size();
        if (n == 0) return 0;
        int start = Math.max(0, from);
        int end = Math.min(n, start + 8);
        int sum = 0, cnt = 0;
        for (int i = start; i < end; i++) {
            int h = lyricLineViews.get(i).getHeight();
            if (h > 0) { sum += h; cnt++; }
        }
        return cnt > 0 ? (float) sum / cnt : 0;
    }

    private boolean isWatchUi() {
        if (com.crmusic.legacy.util.UiForm.isRound(this)) return true;
        try {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            float d = dm.density;
            int w = dm.widthPixels, h = dm.heightPixels;
            int minDp = (int) (Math.min(w, h) / d);
            int maxDp = (int) (Math.max(w, h) / d);
            return minDp <= 330 && (maxDp - minDp) <= maxDp * 0.15f;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private int lastLyricAlign = -1;

    private String lyricAlignMode() {
        try {
            boolean landscape = getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
            String key = landscape ? ThemeManager.KEY_LYRIC_ALIGN_LANDSCAPE
                    : ThemeManager.KEY_LYRIC_ALIGN_PORTRAIT;
            String def = landscape ? ThemeManager.defaultLyricAlignLandscape()
                    : ThemeManager.defaultLyricAlignPortrait();
            return prefs.getString(key, def);
        } catch (Throwable ignored) {
            return ThemeManager.defaultLyricAlignPortrait();
        }
    }

    private int lyricAlignGravity() {
        String mode = lyricAlignMode();
        if (ThemeManager.LYRIC_ALIGN_LEFT.equals(mode)) return android.view.Gravity.LEFT;
        if (ThemeManager.LYRIC_ALIGN_RIGHT.equals(mode)) return android.view.Gravity.RIGHT;
        return android.view.Gravity.CENTER_HORIZONTAL;
    }

    private int lyricLineRightPadDp() {
        try {
            boolean landscape = getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            if (landscape && ThemeManager.LYRIC_ALIGN_RIGHT.equals(lyricAlignMode())) return 40;
        } catch (Throwable ignored) {
        }
        return 24;
    }

    private void applyLyricAlignment() {
        int g = lyricAlignGravity();
        lastLyricAlign = g;
        if (lyricLineViews == null) return;
        for (int i = 0; i < lyricLineViews.size(); i++) {
            TextView tv = lyricLineViews.get(i);
            if (tv == null) continue;
            tv.setGravity(g);
            int rp = dpToPx(lyricLineRightPadDp());
            if (tv.getPaddingRight() != rp) {
                tv.setPadding(tv.getPaddingLeft(), tv.getPaddingTop(), rp, tv.getPaddingBottom());
            }

            if (i == currentLrcIndex) {
                float sc = LYRIC_SIZE_ACTIVE / LYRIC_SIZE_NORMAL;
                animateLyricSize(tv, sc, sc);
            }
        }
    }

    private int lyricLineVPadDp() {
        return isElasticScroll() ? 14 : 10;
    }

    private void ensureLyricSpacing() {
        int vp = dpToPx(lyricLineVPadDp());
        for (int i = 0; i < lyricLineViews.size(); i++) {
            TextView tv = lyricLineViews.get(i);
            if (tv.getPaddingTop() != vp) {
                tv.setPadding(tv.getPaddingLeft(), vp, tv.getPaddingRight(), vp);
            }
        }
    }

    private String lyricMode() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        return prefs.getString(ThemeManager.KEY_LYRIC_ANIM_MODE, ThemeManager.defaultLyricAnimMode());
    }

    private boolean isElasticScroll() {
        String m = lyricMode();
        return ThemeManager.LYRIC_MODE_ELASTIC.equals(m)
                || ThemeManager.LYRIC_MODE_ELASTIC_LITE.equals(m)
                || ThemeManager.LYRIC_MODE_ELASTIC_FLAT.equals(m);
    }

    private boolean isStaggerWave() {
        String m = lyricMode();
        return ThemeManager.LYRIC_MODE_ELASTIC.equals(m)
                || ThemeManager.LYRIC_MODE_ELASTIC_LITE.equals(m);
    }

    private boolean isEaseScroll() {
        return ThemeManager.LYRIC_MODE_EASE.equals(lyricMode());
    }

    private boolean isElasticLite() {
        return ThemeManager.LYRIC_MODE_ELASTIC_LITE.equals(lyricMode());
    }

    private boolean isNoLyricAnim() {
        return ThemeManager.LYRIC_MODE_NONE.equals(lyricMode());
    }

    private static final int LYRIC_ANIM_MS = 250;
    private static final float LYRIC_SIZE_NORMAL = 16f;
    private static final float LYRIC_SIZE_ACTIVE = 18f;

    private final Runnable boldOnRunnable = new Runnable() {
        @Override
        public void run() {
            if (boldSwitchTarget != null) boldSwitchTarget.setTypeface(null, android.graphics.Typeface.BOLD);
        }
    };

    private final Runnable boldOffRunnable = new Runnable() {
        @Override
        public void run() {
            if (normalSwitchTarget != null) normalSwitchTarget.setTypeface(null, android.graphics.Typeface.NORMAL);
        }
    };

    private void animateLyricSize(TextView tv, float fromScale, float toScale) {

        float pivotX = 0.5f;
        int hGravity = tv.getGravity() & android.view.Gravity.HORIZONTAL_GRAVITY_MASK;
        if (hGravity == android.view.Gravity.RIGHT) pivotX = 1f;
        else if (hGravity == android.view.Gravity.LEFT) pivotX = 0f;
        ScaleAnimation sa = new ScaleAnimation(fromScale, toScale, fromScale, toScale,
                Animation.RELATIVE_TO_SELF, pivotX,
                Animation.RELATIVE_TO_SELF, 0.5f);
        sa.setDuration(LYRIC_ANIM_MS);
        sa.setInterpolator(new LinearInterpolator());
        sa.setFillAfter(toScale != 1f);
        tv.startAnimation(sa);
    }

    private void syncFromService() {
        int index = MusicPlayerService.getStaticCurrentIndex();
        if (songIds == MusicPlayerService.getSongIds() && currentIndex == index
                && currentSongId == MusicPlayerService.getCurrentSongId()) return;
        songIds = MusicPlayerService.getSongIds();
        songNames = MusicPlayerService.getSongNames();
        songArtists = MusicPlayerService.getSongArtists();
        coverUrls = MusicPlayerService.getCoverUrls();
        playUrls = MusicPlayerService.getPlayUrls();
        currentIndex = index;
        currentSongId = songIds.get(index);
        currentCoverUrl = coverUrls.get(index);
        currentPlayUrl = playUrls.get(index);
        updateSongInfo(songNames.get(index), songArtists.get(index), currentCoverUrl);
        loadLyrics(currentSongId);
        updateHeartIcon();
    }

    private void startPlayback() {
        if (playerService == null) return;
        boolean wantPlay = freshIntent && autoPlay;

        if (freshIntent && !getIntent().getBooleanExtra("roam", false)) {
            com.crmusic.legacy.util.RoamEngine.stop();
        }
        freshIntent = false;

        getIntent().putExtra("auto_play", false);
        if (!wantPlay && MusicPlayerService.hasPlayed()) {
            syncFromService();
        } else {
            boolean alreadyPlaying = currentSongId == MusicPlayerService.getCurrentSongId()
                    && playerService.isPlaying();
            playerService.setSongList(songIds, songNames, songArtists, coverUrls, playUrls);
            if (wantPlay && !alreadyPlaying) playerService.playAt(currentIndex);
            else playerService.syncIndex(currentIndex);
        }
        updatePlayPauseButton();
    }

    private void togglePlayPause() {
        if (serviceBound && playerService != null) {
            playerService.togglePlayPause();
            updatePlayPauseButton();
        }
    }

    private void playPrevious() {
        if (!serviceBound || playerService == null) return;
        if (currentIndex > 0) {
            currentIndex--;
            currentSongId = songIds.get(currentIndex);
            currentCoverUrl = coverUrls.get(currentIndex);
            currentPlayUrl = playUrls.get(currentIndex);
            playerService.playAt(currentIndex);
            updateSongInfo(songNames.get(currentIndex), songArtists.get(currentIndex),
                    currentCoverUrl);
            loadLyrics(currentSongId);
            updatePlayPauseButton();
            updateHeartIcon();
        }
    }

    private void playNext() {
        if (!serviceBound || playerService == null) return;
        if (currentIndex < songIds.size() - 1) {
            currentIndex++;
            currentSongId = songIds.get(currentIndex);
            currentCoverUrl = coverUrls.get(currentIndex);
            currentPlayUrl = playUrls.get(currentIndex);
            playerService.playAt(currentIndex);
            updateSongInfo(songNames.get(currentIndex), songArtists.get(currentIndex),
                    currentCoverUrl);
            loadLyrics(currentSongId);
            updatePlayPauseButton();
            updateHeartIcon();
        }
    }

    private static final long SPINNER_MIN_MS = 50;
    private long spinnerSince;
    private boolean spinnerHoldPending;
    private final Runnable spinnerHoldDone = new Runnable() {
        @Override
        public void run() {
            spinnerHoldPending = false;
            updatePlayPauseButton();
        }
    };

    private void updatePlayPauseButton() {
        if (btnPlayPause == null) return;

        boolean loading = !serviceBound || playerService == null
                || (!playerService.isError() && playerService.isLoading());

        if (loading) {

            if (spinnerHoldPending) {
                progressHandler.removeCallbacks(spinnerHoldDone);
                spinnerHoldPending = false;
            }
            if (spinnerSince == 0) spinnerSince = SystemClock.elapsedRealtime();
            LoadingSpinner.showOn(btnPlayPause, 30f, 3f);
            return;
        }

        long shown = spinnerSince == 0
                ? Long.MAX_VALUE : SystemClock.elapsedRealtime() - spinnerSince;
        if (spinnerSince != 0 && shown < SPINNER_MIN_MS) {

            if (!spinnerHoldPending) {
                spinnerHoldPending = true;
                progressHandler.postDelayed(spinnerHoldDone, SPINNER_MIN_MS - shown);
            }
            return;
        }

        spinnerSince = 0;
        spinnerHoldPending = false;

        LoadingSpinner.stopOn(btnPlayPause);
        if (playerService.isError()) {
            btnPlayPause.setImageResource(R.drawable.ic_music);
        } else if (playerService.isPlaying()) {
            btnPlayPause.setImageResource(R.drawable.ic_pause);
        } else {
            btnPlayPause.setImageResource(R.drawable.ic_play);
        }
        applyButtonTint(btnPlayPause);
    }

    private void applyButtonTint(ImageView v) {
        if (v == null) return;
        v.setColorFilter(new android.graphics.PorterDuffColorFilter(
                com.crmusic.legacy.util.ThemeColors.get(this, R.attr.accent),
                android.graphics.PorterDuff.Mode.SRC_IN));
    }

    private void updateRepeatIcon() {
        if (serviceBound && playerService != null) {
            int mode = playerService.getRepeatMode();
            if (mode == com.crmusic.legacy.player.MusicPlayerService.MODE_SHUFFLE) {

                btnRepeat.setImageResource(R.drawable.shuffle);
            } else if (mode == com.crmusic.legacy.player.MusicPlayerService.MODE_SINGLE) {
                btnRepeat.setImageResource(R.drawable.repeat1);
            } else {
                btnRepeat.setImageResource(R.drawable.repeat);
            }
            applyButtonTint(btnRepeat);
        }
    }

    private static int repeatModeLabel(int mode) {
        switch (mode) {
            case com.crmusic.legacy.player.MusicPlayerService.MODE_SINGLE:
                return R.string.mode_single;
            case com.crmusic.legacy.player.MusicPlayerService.MODE_SHUFFLE:
                return R.string.mode_shuffle;
            default:
                return R.string.mode_list;
        }
    }

    private void bindArtistClick(TextView tv) {
        if (tv == null) return;
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { openArtistOfCurrentSong(); }
        });
    }

    private void openArtistOfCurrentSong() {
        final long sid = currentSongId;
        if (sid <= 0) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final java.util.ArrayList<com.crmusic.legacy.api.NeteaseApi.ArtistRef> list =
                        com.crmusic.legacy.api.NeteaseApi.songArtists(sid);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (list == null || list.size() == 0) return;
                        if (list.size() == 1) {
                            openArtist(list.get(0).id, list.get(0).name);
                            return;
                        }
                        final String[] names = new String[list.size()];
                        for (int i = 0; i < names.length; i++) names[i] = list.get(i).name;
                        android.app.AlertDialog artistsDlg = new android.app.AlertDialog.Builder(PlayerActivity.this)
                                .setItems(names, new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface dialog, int which) {
                                        dialog.dismiss();
                                        openArtist(list.get(which).id, list.get(which).name);
                                    }
                                })
                                .setNegativeButton(R.string.cancel, null)
                                .show();
                        com.crmusic.legacy.util.DialogTint.applyAuto(PlayerActivity.this, artistsDlg);
                    }
                });
            }
        }).start();
    }

    private void openArtist(long artistId, String artistName) {
        if (artistId <= 0) return;
        android.content.Intent it = new android.content.Intent(this,
                com.crmusic.legacy.ArtistDetailActivity.class);
        it.putExtra("artist_id", artistId);
        it.putExtra("artist_name", artistName);
        startActivity(it);
    }

    private void updateHeartIcon() {
        if (serviceBound && playerService != null) {
            btnHeart.setImageResource(playerService.isFavorite(currentSongId) ? R.drawable.heart_solid : R.drawable.heart);
            applyButtonTint(btnHeart);
        }
    }

    private void setupTouchListener() {

        com.crmusic.legacy.widget.SwipeInterceptLayout host =
                (com.crmusic.legacy.widget.SwipeInterceptLayout) findViewById(R.id.page_swipe_host);
        if (host == null) return;
        host.setHorizontalEnabled(!isSplitLandscape());
        host.setOnSwipeListener(new com.crmusic.legacy.widget.SwipeInterceptLayout.OnSwipeListener() {
            @Override
            public void onSwipeLeft() {
                if (isSplitLandscape()) return;
                nextPage();
            }

            @Override
            public void onSwipeRight() {
                if (isSplitLandscape()) return;
                prevPage();
            }

            @Override
            public void onScrollIntent() {

                if (!isLyricPageShowing()) return;
                isManualScroll = true;
                manualScrollHandler.removeCallbacks(resumeAutoScrollRunnable);
                manualScrollHandler.postDelayed(resumeAutoScrollRunnable, SCROLL_RESUME_DELAY);
            }
        });
    }

    private void nextPage() {
        if (pageIndex < PAGE_LYRIC) animatePageTransition(pageIndex + 1);
    }

    private void prevPage() {
        if (pageIndex > PAGE_QUEUE) animatePageTransition(pageIndex - 1);
    }

    private View pageViewAt(int index) {
        if (index == PAGE_LYRIC) return pageDetail;
        if (index == PAGE_QUEUE) return pageQueue;
        return pageDisplay;
    }

    private void layoutQueueButton() {
        try {
            View btnQueue = findViewById(R.id.btn_queue);
            if (btnQueue == null) return;
            if (!isSplitLandscape()) {
                btnQueue.setVisibility(View.GONE);
                return;
            }
            int rightDp = 48;
            if (btnVolume != null && btnVolume.getVisibility() == View.VISIBLE) rightDp += 36;
            if (btnTranslate != null && btnTranslate.getVisibility() == View.VISIBLE) rightDp += 36;
            android.view.ViewGroup.LayoutParams lp = btnQueue.getLayoutParams();
            if (lp instanceof android.view.ViewGroup.MarginLayoutParams) {
                android.view.ViewGroup.MarginLayoutParams mlp =
                        (android.view.ViewGroup.MarginLayoutParams) lp;
                int px = dpToPx(rightDp);
                if (mlp.rightMargin != px) {
                    mlp.rightMargin = px;
                    btnQueue.setLayoutParams(mlp);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void toggleSplitQueue() {
        if (!isSplitLandscape()) return;
        showPage(pageIndex == PAGE_QUEUE ? PAGE_LYRIC : PAGE_QUEUE);
    }

    private void animatePageTransition(final int target) {
        if (isSplitLandscape()) { showPage(target); return; }
        if (pageAnimating || target == pageIndex) return;
        pageAnimating = true;
        final int from = pageIndex;
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        final View outView = pageViewAt(from);
        final View inView = pageViewAt(target);
        if (outView == null || inView == null) {
            pageAnimating = false;
            return;
        }

        inView.setVisibility(View.VISIBLE);

        TranslateAnimation animOut, animIn;
        if (target > from) {
            animOut = new TranslateAnimation(0, -screenWidth, 0, 0);
            animIn = new TranslateAnimation(screenWidth, 0, 0, 0);
        } else {
            animOut = new TranslateAnimation(0, screenWidth, 0, 0);
            animIn = new TranslateAnimation(-screenWidth, 0, 0, 0);
        }

        animOut.setDuration(300);
        animIn.setDuration(300);

        android.view.animation.DecelerateInterpolator ease =
                new android.view.animation.DecelerateInterpolator(2f);
        animOut.setInterpolator(ease);
        animIn.setInterpolator(ease);

        animOut.setAnimationListener(new Animation.AnimationListener() {
            public void onAnimationEnd(Animation animation) {
                outView.setVisibility(View.GONE);
                outView.clearAnimation();
                inView.clearAnimation();
                pageIndex = target;
                applyRoundControlsVisibility(target);
                applyWatchTopButtonsVisibility(target);
                if (target == PAGE_LYRIC) {

                    manualScrollHandler.removeCallbacks(resumeAutoScrollRunnable);
                    isManualScroll = false;
                    scrollToCurrentLine();

                    if (karaokeTv != null) startKaraokeTicker();
                } else {
                    stopKaraokeTicker();
                }
                pageAnimating = false;
            }
            public void onAnimationStart(Animation animation) {}

            public void onAnimationCancel(Animation animation) {
                outView.clearAnimation();
                inView.clearAnimation();
                pageAnimating = false;
            }
            public void onAnimationRepeat(Animation animation) {}
        });

        outView.startAnimation(animOut);
        inView.startAnimation(animIn);
    }

    private void showPage(int index) {

        pageAnimating = false;
        if (pageDisplay != null) pageDisplay.clearAnimation();
        if (pageDetail != null) pageDetail.clearAnimation();
        if (pageQueue != null) pageQueue.clearAnimation();

        pageIndex = index;
        final boolean split = isSplitLandscape();
        if (pageDisplay != null) {
            pageDisplay.setVisibility((split || index == PAGE_COVER) ? View.VISIBLE : View.GONE);
        }
        if (pageDetail != null) {
            boolean show = split ? (index != PAGE_QUEUE) : (index == PAGE_LYRIC);
            pageDetail.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        if (pageQueue != null) pageQueue.setVisibility(index == PAGE_QUEUE ? View.VISIBLE : View.GONE);

        if (index == PAGE_QUEUE) refreshQueuePage();
        applyRoundControlsVisibility(index);
        applyWatchTopButtonsVisibility(index);

        if (isLyricPageShowing() && karaokeTv != null) startKaraokeTicker();
        else stopKaraokeTicker();
        if (split && index != PAGE_QUEUE && !isManualScroll) scrollToCurrentLine();

        try {
            if (split) {

                if (index == PAGE_QUEUE) {
                    focusQueuePanel();
                } else if (index == PAGE_LYRIC) {
                    focusLyricPanel();
                } else if (coverImageLarge != null) {
                    coverImageLarge.requestFocus();
                }
                return;
            }
            View lyricAnchor = songTitleDetail;
            if (lyricAnchor != null && lyricAnchor.getVisibility() != View.VISIBLE) lyricAnchor = pageDetail;
            View target = index == PAGE_COVER ? (View) coverImageLarge
                    : index == PAGE_LYRIC ? lyricAnchor : (View) queueSongTitle;
            if (target != null) {
                target.setFocusable(true);
                target.requestFocus();
            }
        } catch (Throwable ignored) {
        }
    }

    private boolean focusLyricPanel() {
        try {
            if (lyricLineViews != null && !lyricLineViews.isEmpty()) {
                int idx = (currentLrcIndex >= 0 && currentLrcIndex < lyricLineViews.size())
                        ? currentLrcIndex : 0;
                TextView cur = lyricLineViews.get(idx);
                if (cur != null && cur.isShown()) {
                    cur.setFocusable(true);
                    cur.setFocusableInTouchMode(false);
                    if (cur.requestFocus()) return true;
                }
                for (int i = 0; i < lyricLineViews.size(); i++) {
                    TextView tv = lyricLineViews.get(i);
                    if (tv != null && tv.isShown()) {
                        tv.setFocusable(true);
                        tv.setFocusableInTouchMode(false);
                        if (tv.requestFocus()) return true;
                    }
                }
            }
            if (pageDetail != null) {
                pageDetail.setFocusable(true);
                pageDetail.setFocusableInTouchMode(false);
                return pageDetail.requestFocus();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private boolean focusQueuePanel() {
        try {
            if (queueList != null && queueList.isShown() && queueList.getCount() > 0) {
                queueList.setFocusable(true);
                queueList.setFocusableInTouchMode(false);
                if (queueList.requestFocus()) return true;
            }
            if (queueSongTitle != null && queueSongTitle.isShown()) {
                queueSongTitle.setFocusable(true);
                queueSongTitle.setFocusableInTouchMode(false);
                return queueSongTitle.requestFocus();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void initQueuePage() {
        if (pageQueue == null) return;
        queueSongTitle = (TextView) pageQueue.findViewById(R.id.queue_song_title);
        queueSongArtist = (TextView) pageQueue.findViewById(R.id.queue_song_artist);
        queueSongMeta = (TextView) pageQueue.findViewById(R.id.queue_song_meta);
        queueList = (ListView) pageQueue.findViewById(R.id.queue_list);
        if (queueList != null) {
            queueAdapter = new QueueAdapter();
            queueList.setAdapter(queueAdapter);
            queueList.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
                @Override
                public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                    if (serviceBound && playerService != null) {
                        playerService.playAt(position);

                    }
                }
            });

            com.crmusic.legacy.util.FocusUtil.setListKeyListener(queueList,
                    new View.OnKeyListener() {
                        @Override
                        public boolean onKey(View v, int keyCode, android.view.KeyEvent e) {
                            if (e == null || e.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                            if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                                showPage(PAGE_COVER);
                                if (coverImageLarge != null) coverImageLarge.requestFocus();
                                return true;
                            }
                            return false;
                        }
                    });
        }

        if (queueSongTitle != null) {
            queueSongTitle.setOnKeyListener(new View.OnKeyListener() {
                @Override
                public boolean onKey(View v, int keyCode, android.view.KeyEvent e) {
                    if (e.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                    if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                            || keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER
                            || keyCode == android.view.KeyEvent.KEYCODE_ENTER) {
                        showPage(PAGE_COVER);
                        if (coverImageLarge != null) coverImageLarge.requestFocus();
                        return true;
                    }
                    return false;
                }
            });
        }
    }

    private void refreshQueuePage() {
        if (pageQueue == null) return;
        ArrayList<Long> ids = MusicPlayerService.getSongIds();
        ArrayList<String> names = MusicPlayerService.getSongNames();
        ArrayList<String> artists = MusicPlayerService.getSongArtists();
        int index = MusicPlayerService.getStaticCurrentIndex();

        if (ids == null || ids.size() == 0) {
            ids = songIds;
            names = songNames;
            artists = songArtists;
            index = currentIndex;
        }
        if (ids == null || ids.size() == 0) {
            if (queueAdapter != null) queueAdapter.notifyDataSetChanged();
            return;
        }
        if (index < 0 || index >= ids.size()) index = 0;

        if (queueSongTitle != null) {
            queueSongTitle.setText(names != null && index < names.size() ? names.get(index) : "");
        }
        if (queueSongArtist != null) {
            queueSongArtist.setText(artists != null && index < artists.size() ? artists.get(index) : "");
        }

        StringBuilder meta = new StringBuilder();
        meta.append(getString(R.string.player_queue_meta_fmt, Integer.valueOf(index + 1), Integer.valueOf(ids.size())));
        if (queueSongMeta != null) queueSongMeta.setText(meta.toString());

        if (queueAdapter != null) queueAdapter.notifyDataSetChanged();
        if (queueList != null) {
            final int target = index;
            queueList.post(new Runnable() {
                @Override
                public void run() {
                    try {

                        queueList.setSelectionFromTop(target, Math.max(0, queueList.getHeight() / 3));
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
    }

    private class QueueAdapter extends android.widget.BaseAdapter {
        private final int accentColor = ThemeColors.get(PlayerActivity.this, R.attr.accent);
        private final int primaryColor = ThemeColors.get(PlayerActivity.this, R.attr.textPrimary);
        private final int secondaryColor = ThemeColors.get(PlayerActivity.this, R.attr.textSecondary);

        @Override
        public int getCount() {
            ArrayList<Long> ids = idleIds();
            return ids == null ? 0 : ids.size();
        }

        private ArrayList<Long> idleIds() {
            ArrayList<Long> ids = MusicPlayerService.getSongIds();
            return (ids == null || ids.size() == 0) ? songIds : ids;
        }

        private ArrayList<String> idleNames() {
            ArrayList<String> n = MusicPlayerService.getSongNames();
            return (n == null || n.size() == 0) ? songNames : n;
        }

        private ArrayList<String> idleArtists() {
            ArrayList<String> a = MusicPlayerService.getSongArtists();
            return (a == null || a.size() == 0) ? songArtists : a;
        }

        private int idleIndex() {
            int i = MusicPlayerService.getStaticCurrentIndex();
            return i < 0 ? currentIndex : i;
        }

        @Override
        public Object getItem(int position) { return Integer.valueOf(position); }

        @Override
        public long getItemId(int position) { return position; }

        private void compactQueueRow(View row) {
            try {
                TextView idx = (TextView) row.findViewById(R.id.queue_item_index);
                TextView title = (TextView) row.findViewById(R.id.queue_item_title);
                TextView artist = (TextView) row.findViewById(R.id.queue_item_artist);
                if (idx != null) {
                    android.view.ViewGroup.LayoutParams lp = idx.getLayoutParams();
                    if (lp != null) {
                        lp.width = dpToPx(20);
                        idx.setLayoutParams(lp);
                    }
                    idx.setTextSize(11f);
                }
                if (title != null) title.setTextSize(14f);
                if (artist != null) artist.setTextSize(11f);
                if (row instanceof android.view.ViewGroup && ((android.view.ViewGroup) row).getChildCount() > 1) {
                    View inner = ((android.view.ViewGroup) row).getChildAt(1);
                    if (inner != null) {
                        inner.setMinimumHeight(dpToPx(44));
                        inner.setPadding(dpToPx(8), dpToPx(3), dpToPx(8), dpToPx(3));
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        @Override
        public View getView(int position, View convertView, android.view.ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = getLayoutInflater().inflate(R.layout.item_queue_song, parent, false);
                if (isWatchUi()) compactQueueRow(row);
            }

            row.setBackgroundDrawable(
                    com.crmusic.legacy.util.ThemeDrawables.transparentListItem(PlayerActivity.this));
            TextView idx = (TextView) row.findViewById(R.id.queue_item_index);
            TextView title = (TextView) row.findViewById(R.id.queue_item_title);
            TextView artist = (TextView) row.findViewById(R.id.queue_item_artist);
            View highlight = row.findViewById(R.id.queue_item_highlight);

            ArrayList<String> names = idleNames();
            ArrayList<String> artists = idleArtists();
            boolean playing = position == idleIndex();

            if (title != null) {
                title.setText(names != null && position < names.size() ? names.get(position) : "");
                title.setTextColor(playing ? accentColor : primaryColor);
                title.setTypeface(null, playing ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            }
            if (artist != null) {
                artist.setText(artists != null && position < artists.size() ? artists.get(position) : "");
            }
            if (idx != null) {
                idx.setText(String.valueOf(position + 1));
                idx.setTextColor(playing ? accentColor : secondaryColor);
            }
            if (highlight != null) {
                if (playing) {

                    highlight.setBackgroundColor((accentColor & 0x00FFFFFF) | 0x26000000);
                    highlight.setVisibility(View.VISIBLE);
                } else {
                    highlight.setVisibility(View.INVISIBLE);
                }
            }
            return row;
        }
    }

    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }

    private String formatTime(int ms) {
        int totalSec = ms / 1000;
        int min = totalSec / 60;
        int sec = totalSec % 60;
        return String.format("%02d:%02d", min, sec);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeManager.refreshIfChanged(this);

        com.crmusic.legacy.util.DialogTint.setDynamicAccent(currentDynamicAccent);

        if (ambient != null) {
            boolean sp = ThemeManager.isAmbientBlobsOn(this);
            if (sp != spotsOn) {
                spotsOn = sp;
                ambient.setBlobs(spotsOn);
                applyAmbientVisibility();
            }
        }
        progressHandler.sendEmptyMessage(0);
        if (lastLyricAlign != lyricAlignGravity()) applyLyricAlignment();

        String mode = YrcMode.get(this);
        if (lastYrcMode != null && !lastYrcMode.equals(mode)
                && lrcLines != null && !lrcLines.isEmpty()) {
            lastYrcMode = mode;
            loadYrc(currentSongId, lyricGeneration);
        } else if (lastYrcMode == null) {
            lastYrcMode = mode;
        }
        if (karaokeTv != null) startKaraokeTicker();
    }

    @Override
    protected void onPause() {
        super.onPause();
        com.crmusic.legacy.util.DialogTint.setDynamicAccent(0);
        progressHandler.removeMessages(0);
        progressHandler.removeCallbacks(spinnerHoldDone);
        stopKaraokeTicker();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        lyricGeneration++;
        android.view.ViewTreeObserver observer = getWindow().getDecorView().getViewTreeObserver();
        if (observer.isAlive()) observer.removeGlobalOnLayoutListener(fadeLayoutListener);
        progressHandler.removeCallbacksAndMessages(null);
        stopKaraokeTicker();
        if (karaokeHandler != null) karaokeHandler.removeCallbacksAndMessages(null);
        manualScrollHandler.removeCallbacksAndMessages(null);
        boldSwitchHandler.removeCallbacksAndMessages(null);
        stopSpring();
        springHandler.removeCallbacksAndMessages(null);

        try {
            if (playerService != null) playerService.setErrorCallback(null);
        } catch (Throwable ignored) {
        }

        if (serviceBound) {
            try {
                unbindService(serviceConnection);
            } catch (Throwable ignored) {
            }
            serviceBound = false;
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        freshIntent = true;
        loadData();
        if (serviceBound) startPlayback();
        MusicPlayerService.setNotificationDismissed(false);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();

        com.crmusic.legacy.util.ImageLoader.trimMemory();
    }

    @Override
    protected void onStart() {
        super.onStart();
        Intent intent = new Intent(this, MusicPlayerService.class);

        try {
            startService(intent);
        } catch (Throwable ignored) {
        }
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE);
    }
}
