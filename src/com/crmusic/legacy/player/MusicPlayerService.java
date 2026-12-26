package com.crmusic.legacy.player;

import com.crmusic.legacy.util.Sdk;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.os.PowerManager;
import android.util.Log;
import android.widget.Toast;

import com.crmusic.legacy.PlayerActivity;
import com.crmusic.legacy.R;
import com.crmusic.legacy.util.CRDownloadManager;
import com.crmusic.legacy.util.PlaybackSpeed;
import com.crmusic.legacy.util.PreferenceCompat;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;

public class MusicPlayerService extends Service implements
        MediaPlayer.OnPreparedListener,
        MediaPlayer.OnCompletionListener,
        MediaPlayer.OnErrorListener {

    private final IBinder binder = new PlayerBinder();
    private MediaPlayer mediaPlayer;
    private ArrayList<Long> songIds;
    private ArrayList<String> songNames;
    private ArrayList<String> songArtists;
    private ArrayList<String> coverUrls;
    private ArrayList<String> playUrls;

    private boolean roamRefilling;
    private int currentIndex;
    private boolean isPrepared;
    private boolean isError;

    private boolean optimisticPlaying;

    private boolean pendingPause;

    private boolean mFallbackSuggestShown;

    private String mCurrentStreamUrl;

    private long mFallbackSongId;

    private boolean mSleepStopArmed;

    private float playbackSpeed = PlaybackSpeed.DEFAULT;

    public static final int MODE_LIST = 0;
    public static final int MODE_SINGLE = 1;
    public static final int MODE_SHUFFLE = 2;
    private int repeatMode = MODE_SINGLE;
    private final java.util.Random sRandom = new java.util.Random();
    private long preChangeSongId;
    static final String CHANNEL_ID = "crmusic_playback";
    static final int NOTIFICATION_ID = 1;
    private Handler mainHandler;
    private static boolean notificationDismissed;

    private String artUrl;
    private android.graphics.Bitmap artBitmap;

    private static ArrayList<Long> sSongIds;
    private static ArrayList<String> sSongNames;
    private static ArrayList<String> sSongArtists;
    private static ArrayList<String> sCoverUrls;
    private static ArrayList<String> sPlayUrls;
    private static int sCurrentIndex;
    private static boolean sHasPlayed;

    public interface ErrorCallback {
        void onError(String message);
    }

    private ErrorCallback errorCallback;

    private MediaSessionHelper mediaHelper;
    private static MusicPlayerService sSelf;

    private final Object playerLock = new Object();

    private volatile int playGeneration = 0;

    private AudioFocusHelper audioFocus;

    private void pauseByExternal() {
        synchronized (playerLock) {
            try {
                if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                    mediaPlayer.pause();
                    updateNotification();
                }
            } catch (Throwable ignored) {
            }
        }
        if (audioFocus != null) audioFocus.unregisterNoisy();
    }

    public static void setNotificationDismissed(boolean dismissed) {
        notificationDismissed = dismissed;
    }

    public class PlayerBinder extends Binder {
        public MusicPlayerService getService() {
            return MusicPlayerService.this;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        com.crmusic.legacy.api.ApiClient.init(this);
        mainHandler = new Handler(Looper.getMainLooper());
        createNotificationChannel();

        com.crmusic.legacy.util.SleepTimer.setOnExpireListener(new Runnable() {
            @Override
            public void run() {
                pausePlayback();
            }
        });
        com.crmusic.legacy.util.SleepTimer.init(this);
        if (Sdk.VER >= 26) {
            goForeground();
        }
        mediaPlayer = new MediaPlayer();
        mediaPlayer.setAudioStreamType(AudioManager.STREAM_MUSIC);
        mediaPlayer.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);

        if (Sdk.VER >= 8) {
            try {
                audioFocus = new AudioFocusHelper(this, new AudioFocusHelper.Callback() {
                    @Override
                    public void onFocusLost() {
                        pauseByExternal();
                    }

                    @Override
                    public void onFocusTransient() {
                        pauseByExternal();
                    }

                    @Override
                    public void onNoisy() {
                        pauseByExternal();
                    }
                });
            } catch (Throwable ignored) {
            }
        }
        mediaPlayer.setOnPreparedListener(this);
        mediaPlayer.setOnCompletionListener(this);
        mediaPlayer.setOnErrorListener(this);
        currentIndex = 0;
        sSelf = this;
        applyMediaButtonPref();

        repeatMode = getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                .getInt("repeat_mode", MODE_SINGLE);
        playbackSpeed = PlaybackSpeed.get(this);
    }

    private boolean applySpeedLocked(boolean pauseIfNotPlaying) {
        if (mediaPlayer == null || Sdk.VER < 23 || !PlaybackSpeed.isSupported()) return false;
        boolean ok = PlaybackSpeedV23.apply(mediaPlayer, playbackSpeed);
        if (!ok) {
            PlaybackSpeed.markUnsupported();
            playbackSpeed = PlaybackSpeed.DEFAULT;
            return false;
        }
        if (pauseIfNotPlaying) {
            try {
                mediaPlayer.pause();
            } catch (Throwable ignored) {
            }
        }
        return true;
    }

    public boolean setPlaybackSpeed(float speed) {
        float s = PlaybackSpeed.normalize(speed);
        playbackSpeed = s;
        PlaybackSpeed.save(this, s);
        if (!PlaybackSpeed.isSupported()) return false;
        synchronized (playerLock) {
            if (!isPrepared || isError || mediaPlayer == null) return true;
            boolean playing;
            try {
                playing = mediaPlayer.isPlaying();
            } catch (Throwable t) {
                playing = false;
            }
            boolean ok = applySpeedLocked(!playing);
            if (!ok) {
                PlaybackSpeed.save(this, playbackSpeed);
            }
            return ok;
        }
    }

    public static boolean applyPlaybackSpeed(Context ctx, float speed) {
        float s = PlaybackSpeed.normalize(speed);
        PlaybackSpeed.save(ctx, s);
        MusicPlayerService svc = sSelf;
        if (svc != null) return svc.setPlaybackSpeed(s);
        return PlaybackSpeed.isSupported();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && NotificationToggleReceiver.ACTION_TOGGLE.equals(intent.getAction())) {
            togglePlayPause();
        } else if (intent != null && NotificationToggleReceiver.ACTION_PREV.equals(intent.getAction())) {
            playPrevious();
        } else if (intent != null && NotificationToggleReceiver.ACTION_NEXT.equals(intent.getAction())) {
            playNext();
        }
        return START_NOT_STICKY;
    }

    public void setErrorCallback(ErrorCallback cb) {
        this.errorCallback = cb;
    }

    public void setSongList(ArrayList<Long> ids, ArrayList<String> names,
                            ArrayList<String> artists, ArrayList<String> covers,
                            ArrayList<String> urls) {
        preChangeSongId = getCurrentSongId();
        if (songIds == null || !songIds.equals(ids)) resetShuffleBag();
        this.songIds = ids;
        this.songNames = names;
        this.songArtists = artists;
        this.coverUrls = covers;
        this.playUrls = urls;
        sSongIds = ids;
        sSongNames = names;
        sSongArtists = artists;
        sCoverUrls = covers;
        sPlayUrls = urls;

        if (com.crmusic.legacy.util.RoamEngine.isRoaming()) {
            if (repeatMode == MODE_SHUFFLE) {
                repeatMode = MODE_LIST;
                getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                        .edit().putInt("repeat_mode", repeatMode).commit();
            }
            maybeRefillRoam();
        }

        try {
            com.crmusic.legacy.api.LoadChain.preload(this, ids,
                    com.crmusic.legacy.util.AudioQuality.getPlay(this));
        } catch (Throwable ignored) {
        }
    }

    private void maybeRefillRoam() {
        if (!com.crmusic.legacy.util.RoamEngine.isRoaming()) return;
        if (roamRefilling || songIds == null || songIds.isEmpty()) return;

        if (songIds.size() - currentIndex > 5) return;
        roamRefilling = true;

        final long seed = songIds.get(songIds.size() - 1);
        final ArrayList<Long> exclude = new ArrayList<Long>(songIds);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ArrayList<com.crmusic.legacy.model.Song> more =
                        com.crmusic.legacy.util.RoamEngine.fetchNext(seed, exclude);
                if (mainHandler == null) return;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        roamRefilling = false;
                        if (!com.crmusic.legacy.util.RoamEngine.isRoaming()) return;
                        appendRoamSongs(more);
                    }
                });
            }
        }).start();
    }

    private void appendRoamSongs(ArrayList<com.crmusic.legacy.model.Song> songs) {
        if (songs == null || songs.isEmpty()) return;
        if (songIds == null || songNames == null || songArtists == null
                || coverUrls == null || playUrls == null) return;
        for (int i = 0; i < songs.size(); i++) {
            com.crmusic.legacy.model.Song s = songs.get(i);
            if (s == null || s.getId() <= 0) continue;
            songIds.add(Long.valueOf(s.getId()));
            songNames.add(s.getName() == null ? "" : s.getName());
            songArtists.add(s.getOwnerName() == null ? "" : s.getOwnerName());
            coverUrls.add(s.getCoverUrl() == null ? "" : s.getCoverUrl());
            playUrls.add(s.getPlayUrl());
        }

        sSongIds = songIds;
        sSongNames = songNames;
        sSongArtists = songArtists;
        sCoverUrls = coverUrls;
        sPlayUrls = playUrls;
    }

    public void playAt(int index) {

        if (mediaPlayer == null) return;
        if (songIds == null || index < 0 || index >= songIds.size()) return;

        if (playUrls == null || index >= playUrls.size()
                || songNames == null || index >= songNames.size()
                || songArtists == null || index >= songArtists.size()
                || coverUrls == null || index >= coverUrls.size()) {
            Log.w("CRMusic", "playAt: 播放队列不完整 index=" + index
                    + " ids=" + songIds.size()
                    + " urls=" + (playUrls == null ? "null" : playUrls.size()));
            return;
        }

        long newSongId = songIds.get(index);
        long oldSongId = preChangeSongId != 0 ? preChangeSongId : getCurrentSongId();
        preChangeSongId = 0;

        if (isPrepared && !isError && oldSongId != 0 && oldSongId == newSongId) {
            synchronized (playerLock) {
                try {
                    if (mediaPlayer != null && !mediaPlayer.isPlaying()) {
                        if (playbackSpeed != PlaybackSpeed.DEFAULT) applySpeedLocked(false);
                        mediaPlayer.start();
                    }
                } catch (IllegalStateException ignored) {
                }
            }
            updateNotification();
            return;
        }

        currentIndex = index;
        sCurrentIndex = index;
        sHasPlayed = true;

        schedulePlazaReport(index);

        maybeRefillRoam();
        notificationDismissed = false;
        isPrepared = false;
        isError = false;

        optimisticPlaying = true;
        pendingPause = false;
        try {
            updateNotification();
        } catch (Throwable ignored) {
        }
        mCurrentStreamUrl = null;

        final String originalUrl = playUrls.get(index);
        final int playIndex = index;

        final String effectiveUrl;
        {
            String u = originalUrl;
            if (u.startsWith("file://")) {
                java.io.File f = new java.io.File(u.substring(7));
                if (!f.exists() || f.length() == 0) {
                    long sid = songIds.get(index);
                    u = sid > 0
                            ? new com.crmusic.legacy.model.Song(sid, "", "", "").getPlayUrl()
                            : u;
                }
            }
            effectiveUrl = u;
        }

        final int gen = ++playGeneration;
        synchronized (playerLock) {
            if (gen == playGeneration && mediaPlayer != null) mediaPlayer.reset();
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (effectiveUrl.startsWith("file://")) {
                        String filePath = effectiveUrl.substring(7);
                        java.io.FileInputStream fis = new java.io.FileInputStream(filePath);
                        try {
                            synchronized (playerLock) {
                                if (gen != playGeneration || mediaPlayer == null) return;
                                mediaPlayer.setDataSource(fis.getFD());
                            }
                        } finally {
                            try { fis.close(); } catch (Throwable ignored) { }
                        }

                    } else {

                        long songId = songIds.get(playIndex);
                        boolean playedLocal = false;
                        File localFile = null;
                        if (songId > 0) {
                            try {
                                localFile = new File(CRDownloadManager.getDownloadDir(MusicPlayerService.this),
                                        songId + ".mp3");
                                if (localFile.exists() && localFile.length() > 0) {
                                    try {
                                        java.io.FileInputStream fis = new java.io.FileInputStream(localFile);
                                        try {
                                            synchronized (playerLock) {
                                                if (gen != playGeneration || mediaPlayer == null) return;
                                                mediaPlayer.setDataSource(fis.getFD());
                                            }
                                            playedLocal = true;
                                        } finally {
                                            try { fis.close(); } catch (Throwable ignored) { }
                                        }
                                    } catch (Exception e) {

                                    }
                                }
                            } catch (Throwable ignored) {

                            }
                        }
                        if (!playedLocal) {

                            if (isPlayDownloadEnabled()) {
                                final long dlSongId = songIds.get(playIndex);
                                if (dlSongId > 0) {
                                    notifyError("正在下载后播放…");
                                    CRDownloadManager.downloadSongFullAsync(
                                            MusicPlayerService.this, dlSongId,
                                            songNames.get(playIndex), songArtists.get(playIndex),
                                            effectiveUrl, coverUrls.get(playIndex),
                                            new CRDownloadManager.ProgressCallback() {
                                                @Override
                                                public void onProgress(int progress) {
                                                }

                                                @Override
                                                public void onComplete(final boolean success) {
                                                    if (mainHandler == null) return;
                                                    mainHandler.post(new Runnable() {
                                                        @Override
                                                        public void run() {
                                                            if (success && currentIndex == playIndex) {
                                                                isError = false;
                                                                playAt(playIndex);
                                                            } else if (!success) {
                                                                notifyError("下载失败, 无法播放");
                                                            }
                                                        }
                                                    });
                                                }
                                            });
                                    return;
                                }
                            }

                            final String resolvedUrl;
                            final long playSongId = songIds.get(playIndex);
                            if (playSongId > 0
                                    && com.crmusic.legacy.api.MusicSource.isServerPlayUrl(effectiveUrl)) {
                                final int q = com.crmusic.legacy.util.AudioQuality.getPlay(MusicPlayerService.this);
                                com.crmusic.legacy.api.LoadChain.Result r =
                                        com.crmusic.legacy.api.LoadChain.resolve(
                                                MusicPlayerService.this, playSongId, q, effectiveUrl);
                                if (r.kind == com.crmusic.legacy.api.LoadChain.KIND_FAIL) {
                                    notifyError("无法获取播放地址（加载链路: "
                                            + currentChainName() + "）");
                                    return;
                                }

                                String serverPick = (r.serverUrl != null && r.serverUrl.length() > 0)
                                        ? r.serverUrl : effectiveUrl;
                                resolvedUrl = resolveRedirect(
                                        r.kind == com.crmusic.legacy.api.LoadChain.KIND_URL
                                                ? r.url : serverPick);
                            } else {
                                resolvedUrl = resolveRedirect(effectiveUrl);
                            }
                            if (resolvedUrl == null) {
                                notifyError("无法获取播放地址");
                                return;
                            }
                            mCurrentStreamUrl = resolvedUrl;

                            synchronized (playerLock) {
                                if (gen != playGeneration || mediaPlayer == null) return;
                                mediaPlayer.setDataSource(resolvedUrl);
                            }
                        } else if (localFile != null) {

                        }
                    }
                    if (playIndex != currentIndex) return;
                    synchronized (playerLock) {
                        if (gen != playGeneration || mediaPlayer == null) return;
                        mediaPlayer.prepareAsync();
                    }

                } catch (Exception e) {
                    e.printStackTrace();
                    notifyError("播放失败: " + (e.getMessage() != null ? e.getMessage() : e.toString()));
                }
            }
        }).start();
    }

    private long lastSeekSyncMs;

    private static final long PLAZA_REPORT_DELAY = 15000L;
    private static final long PLAZA_REPORT_RECHECK = 5000L;
    private int plazaReportIndex = -1;
    private long plazaReportId = -1;

    private final Runnable plazaReportTask = new Runnable() {
        @Override
        public void run() {
            final long songId = plazaReportId;
            final int index = plazaReportIndex;
            if (songId <= 0 || index < 0) return;
            if (songIds == null || index >= songIds.size()) return;
            if (currentIndex != index) return;
            if (!Long.valueOf(songId).equals(songIds.get(index))) return;
            int pos = 0;
            try {
                synchronized (playerLock) {
                    if (mediaPlayer != null) pos = mediaPlayer.getCurrentPosition();
                }
            } catch (Throwable ignored) {
            }
            if (pos < PLAZA_REPORT_DELAY) {

                if (mainHandler != null) mainHandler.postDelayed(this, PLAZA_REPORT_RECHECK);
                return;
            }
            plazaReportId = -1;
            String name = (songNames != null && index < songNames.size())
                    ? songNames.get(index) : "";
            String artist = (songArtists != null && index < songArtists.size())
                    ? songArtists.get(index) : "";
            com.crmusic.legacy.api.ApiClient.reportSong(songId, name, artist, null, null);
        }
    };

    private void schedulePlazaReport(int index) {
        if (mainHandler != null) mainHandler.removeCallbacks(plazaReportTask);

        if ("none".equals(getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                .getString("contribute_plaza", "auto"))) return;
        plazaReportId = -1;
        plazaReportIndex = -1;
        if (songIds == null || index < 0 || index >= songIds.size()) return;
        final long songId = songIds.get(index);
        if (songId <= 0) return;
        if (CRDownloadManager.isImportedSong(this, songId)) return;
        plazaReportIndex = index;
        plazaReportId = songId;
        if (mainHandler != null) mainHandler.postDelayed(plazaReportTask, PLAZA_REPORT_DELAY);
    }

    private void downloadFile(String urlString, File outputFile) throws Exception {
        urlString = com.crmusic.legacy.api.ApiClient.forceHttps(urlString);
        HttpURLConnection conn = null;
        InputStream is = null;
        FileOutputStream fos = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            com.crmusic.legacy.api.ApiClient.applyLineAuth(conn, urlString);
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", com.crmusic.legacy.api.ApiClient.getUserAgent());

            int code = conn.getResponseCode();
            if (code != 200) {
                throw new Exception("HTTP " + code);
            }

            is = conn.getInputStream();
            fos = new FileOutputStream(outputFile);
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = is.read(buffer)) != -1) {
                fos.write(buffer, 0, bytesRead);
            }
            fos.flush();
        } finally {
            if (fos != null) try { fos.close(); } catch (Exception ignored) {}
            if (is != null) try { is.close(); } catch (Exception ignored) {}
            if (conn != null) conn.disconnect();
        }
    }

    private String resolveRedirect(String urlString) {
        return resolveRedirect(urlString, 0);
    }

    private String resolveRedirect(String urlString, int hop) {
        if (hop > 8) return urlString;

        if (com.crmusic.legacy.api.ApiClient.isDirectAudioUrl(urlString)) return urlString;
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlString);
            java.net.URLConnection rawConn = url.openConnection();
            if (!(rawConn instanceof HttpURLConnection)) {
                return urlString;
            }
            conn = (HttpURLConnection) rawConn;
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", com.crmusic.legacy.api.ApiClient.getUserAgent());

            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = conn.getHeaderField("Location");
                if (location != null) {
                    conn.disconnect();
                    String next;
                    try {
                        next = new URL(url, location).toString();
                    } catch (Exception ue) {
                        next = location;
                    }

                    String safeNext = com.crmusic.legacy.api.ApiClient.netSafeUrl(next);
                    if (safeNext.equals(urlString)) return urlString;
                    return resolveRedirect(safeNext, hop + 1);
                }
            }

            if (code == 200) {
                String contentType = conn.getContentType();
                if (contentType != null && (contentType.contains("audio") || contentType.contains("mpeg"))) {
                    return urlString;
                }
                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), "UTF-8"));
                String body = reader.readLine();
                reader.close();
                if (body != null && body.trim().startsWith("http")) {
                    return com.crmusic.legacy.api.ApiClient.forceHttps(body.trim());
                }
            }
            return urlString;
        } catch (Exception e) {
            e.printStackTrace();
            return urlString;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String currentChainName() {
        try {
            String m = com.crmusic.legacy.api.LoadChain.getMode(this);
            int i = com.crmusic.legacy.api.LoadChain.indexOfMode(this, m);
            String[] names = com.crmusic.legacy.api.LoadChain.modeNames(this);
            return (i >= 0 && i < names.length) ? names[i] : m;
        } catch (Throwable t) {
            return "";
        }
    }

    private void notifyError(final String message) {
        isError = true;
        optimisticPlaying = false;
        pendingPause = false;
        if (mainHandler != null && errorCallback != null) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {

                    final ErrorCallback cb = errorCallback;
                    if (cb != null) {
                        try {
                            cb.onError(message);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            });
        }
    }

    public void reloadCurrent() {
        if (mediaPlayer == null || songIds == null
                || currentIndex < 0 || currentIndex >= songIds.size()) return;
        isPrepared = false;
        isError = false;
        playAt(currentIndex);
    }

    public void togglePlayPause() {
        if (!isPrepared) {

            if (optimisticPlaying) {
                optimisticPlaying = false;
                pendingPause = true;
                updateNotification();
            }
            return;
        }
        synchronized (playerLock) {
            if (mediaPlayer == null) return;
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.pause();
                } else {
                    if (playbackSpeed != PlaybackSpeed.DEFAULT) applySpeedLocked(false);
                    mediaPlayer.start();
                    mSleepStopArmed = false;
                }
            } catch (IllegalStateException e) {

                Log.w("CRMusic", "togglePlayPause in bad state: " + e);
            }
        }
        updateNotification();
        if (audioFocus != null) {
            try {
                if (isPlaying()) {
                    audioFocus.request();
                    audioFocus.registerNoisy();
                } else {
                    audioFocus.unregisterNoisy();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public void pausePlayback() {

        mSleepStopArmed = true;
        if (!isPrepared || isError) return;
        synchronized (playerLock) {
            try {
                if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                    mediaPlayer.pause();
                    updateNotification();
                }
            } catch (Throwable t) {

            }
        }
    }

    public boolean isPlaying() {
        return isPlayingInternal();
    }

    public boolean isLoading() {
        return optimisticPlaying && !isPrepared && !isError;
    }

    private boolean isPlayingInternal() {
        synchronized (playerLock) {
            try {
                if (isPrepared && !isError && mediaPlayer != null && mediaPlayer.isPlaying()) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return optimisticPlaying && !isError;
    }

    public boolean isError() {
        return isError;
    }

    public boolean isPrepared() {
        return isPrepared;
    }

    public int getCurrentPosition() {
        if (!isPrepared) return 0;
        synchronized (playerLock) {
            try {
                return mediaPlayer == null ? 0 : mediaPlayer.getCurrentPosition();
            } catch (Throwable t) {
                return 0;
            }
        }
    }

    public int getDuration() {
        if (!isPrepared) return 0;
        synchronized (playerLock) {
            try {
                return mediaPlayer == null ? 0 : mediaPlayer.getDuration();
            } catch (Throwable t) {
                return 0;
            }
        }
    }

    public void seekTo(int position) {
        if (!isPrepared) return;
        synchronized (playerLock) {
            try {
                if (mediaPlayer != null) mediaPlayer.seekTo(position);
            } catch (Throwable ignored) {

            }
        }

        long now = SystemClock.elapsedRealtime();
        if (now - lastSeekSyncMs >= 250) {
            lastSeekSyncMs = now;
            syncMediaState();
        }
    }

    public void refreshMediaState() {
        lastSeekSyncMs = SystemClock.elapsedRealtime();
        syncMediaState();
    }

    public static void applyMediaButtonPref() {
        MusicPlayerService s = sSelf;
        if (s == null) return;
        boolean on;
        try {

            boolean def = Sdk.VER >= 21;
            on = s.getSharedPreferences("crmusic_prefs", MODE_PRIVATE).getBoolean("media_button", def);
        } catch (Throwable t) {
            on = Sdk.VER >= 21;
        }
        if (!on) {
            if (s.mediaHelper != null) {
                s.mediaHelper.release();
                s.mediaHelper = null;
            }
            return;
        }
        if (s.mediaHelper == null) {
            MediaSessionHelper h = new MediaSessionHelper();
            if (!h.attach(s)) return;
            s.mediaHelper = h;
        }
        s.syncMediaState();
    }

    private void syncMediaState() {
        if (mediaHelper == null) return;
        String title = null, artist = null;
        try {
            if (songNames != null && currentIndex >= 0 && currentIndex < songNames.size()) {
                title = songNames.get(currentIndex);
                artist = songArtists.get(currentIndex);
            }
        } catch (Throwable ignored) {
        }
        boolean playing = isPlayingInternal();
        mediaHelper.update(playing, getCurrentPosition(), title, artist, getDuration(), artBitmap);
    }

    public void playPrevious() {
        if (songIds == null || currentIndex <= 0) return;
        currentIndex--;
        playAt(currentIndex);
    }

    public void playNext() {
        if (songIds == null || songIds.size() == 0) return;
        if (repeatMode == MODE_SHUFFLE) {

            int i = randomIndex();
            if (i != currentIndex) {
                playAt(i);
                return;
            }
        }
        if (currentIndex >= songIds.size() - 1) return;
        currentIndex++;
        playAt(currentIndex);
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    public void syncIndex(int index) {
        if (songIds == null || index < 0 || index >= songIds.size()) return;
        currentIndex = index;
        sCurrentIndex = index;
        updateNotification();
    }

    @Override
    public void onPrepared(MediaPlayer mp) {
        isPrepared = true;
        isError = false;

        boolean holdPaused = mSleepStopArmed || pendingPause;
        pendingPause = false;
        optimisticPlaying = false;
        if (holdPaused) {
            updateNotification();
            return;
        }
        synchronized (playerLock) {
            try {
                if (playbackSpeed != PlaybackSpeed.DEFAULT) {
                    boolean ok = applySpeedLocked(false);
                    if (!ok) PlaybackSpeed.save(this, playbackSpeed);
                }
                mp.start();
            } catch (IllegalStateException e) {

                Log.w("CRMusic", "onPrepared start failed: " + e);
            }
        }

        if (audioFocus != null) {
            try {
                audioFocus.request();
                audioFocus.registerNoisy();
            } catch (Throwable ignored) {
            }
        }
        updateNotification();

        try {
            if (songIds != null && currentIndex >= 0 && currentIndex + 1 < songIds.size()) {
                long nextId = songIds.get(currentIndex + 1);
                if (nextId > 0) {
                    com.crmusic.legacy.api.LoadChain.prefetch(this, nextId,
                            com.crmusic.legacy.util.AudioQuality.getPlay(this));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCompletion(MediaPlayer mp) {
        isPrepared = false;
        syncMediaState();
        if (mSleepStopArmed) return;
        maybeRefillRoam();
        if (repeatMode == MODE_SINGLE) {
            playAt(currentIndex);
        } else if (repeatMode == MODE_SHUFFLE) {
            playAt(randomIndex());
        } else if (songIds != null && currentIndex < songIds.size() - 1) {
            playNext();
        } else if (songIds != null && songIds.size() > 0) {
            if (com.crmusic.legacy.util.RoamEngine.isRoaming()) {

                return;
            }

            playAt(0);
        }
    }

    private boolean isPlayDownloadEnabled() {
        try {
            return getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                    .getBoolean("play_download", false);
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public boolean onError(MediaPlayer mp, int what, int extra) {
        isPrepared = false;
        isError = true;
        optimisticPlaying = false;
        pendingPause = false;
        syncMediaState();

        Log.w("CRMusic", "MediaPlayer onError what=" + what + " extra=" + extra
                + " stream=" + mCurrentStreamUrl);

        if (what == 100 && !isPlayDownloadEnabled() && !mFallbackSuggestShown) {
            mFallbackSuggestShown = true;
            notifyFallbackSuggestion();
            return true;
        }

        notifyError("播放出错 (" + what + "/" + extra + ")");
        maybeFallbackToLocal();
        return true;
    }

    private void notifyFallbackSuggestion() {
        if (mainHandler == null) return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    new android.app.AlertDialog.Builder(MusicPlayerService.this,
                            android.R.style.Theme_Holo_Light_Dialog)
                            .setTitle(R.string.fallback_suggest_title)
                            .setMessage(R.string.fallback_suggest_msg)
                            .setPositiveButton(R.string.fallback_suggest_yes,
                                    new android.content.DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(android.content.DialogInterface d, int w) {
                                            getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                                                    .edit().putBoolean("play_download", true).commit();
                                            mFallbackSuggestShown = false;

                                            if (songIds != null && currentIndex >= 0
                                                    && currentIndex < songIds.size()) {
                                                isError = false;
                                                playAt(currentIndex);
                                            }
                                        }
                                    })
                            .setNegativeButton(R.string.fallback_suggest_no, null)
                            .show();
                } catch (Throwable t) {

                    try {
                        Toast.makeText(MusicPlayerService.this,
                                R.string.fallback_suggest_msg, Toast.LENGTH_LONG).show();
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    private void maybeFallbackToLocal() {

        if (!isPlayDownloadEnabled()) return;
        if (mCurrentStreamUrl == null) return;
        if (songIds == null || currentIndex < 0 || currentIndex >= songIds.size()) return;
        final long songId = songIds.get(currentIndex);
        if (songId <= 0) return;
        if (songId == mFallbackSongId) return;
        mFallbackSongId = songId;
        final int idx = currentIndex;
        final String name = songNames.get(idx);
        final String artist = songArtists.get(idx);
        final String cover = coverUrls.get(idx);
        final String songUrl = playUrls.get(idx);
        try {
            Toast.makeText(this, R.string.fallback_downloading, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
        CRDownloadManager.downloadSongFullAsync(this, songId, name, artist, songUrl, cover,
                new CRDownloadManager.ProgressCallback() {
                    @Override
                    public void onProgress(int progress) {
                    }

                    @Override
                    public void onComplete(final boolean success) {
                        if (mainHandler == null) return;
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {

                                if (success && currentIndex == idx && !isPrepared) {

                                    isError = false;
                                    playAt(idx);

                                    syncMediaState();
                                    updateNotification();
                                }
                            }
                        });
                    }
                });
    }

    private PendingIntent buildContentIntent() {
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("song_id", songIds.get(currentIndex));
        intent.putExtra("song_name", songNames.get(currentIndex));
        intent.putExtra("song_artist", songArtists.get(currentIndex));
        intent.putExtra("cover_url", coverUrls.get(currentIndex));
        intent.putExtra("play_url", playUrls.get(currentIndex));
        intent.putExtra("current_index", currentIndex);

        intent.putExtra("auto_play", false);

        intent.putExtra("roam", com.crmusic.legacy.util.RoamEngine.isRoaming());
        long[] songIdArr = new long[songIds.size()];
        for (int i = 0; i < songIdArr.length; i++) songIdArr[i] = songIds.get(i);
        intent.putExtra("song_ids", songIdArr);
        intent.putStringArrayListExtra("song_names", new ArrayList<String>(songNames));
        intent.putStringArrayListExtra("song_artists", new ArrayList<String>(songArtists));
        intent.putStringArrayListExtra("cover_urls", new ArrayList<String>(coverUrls));
        intent.putStringArrayListExtra("play_urls", new ArrayList<String>(playUrls));
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 0, intent, getPendingIntentFlags());
    }

    @SuppressWarnings("deprecation")

    private PendingIntent buildActionPending(String action, int requestCode) {
        Intent i = new Intent(this, NotificationToggleReceiver.class);
        i.setAction(action);
        return PendingIntent.getBroadcast(this, requestCode, i, getPendingIntentFlags());
    }

    private PendingIntent buildTogglePending() {
        Intent toggleIntent = new Intent(this, NotificationToggleReceiver.class);
        toggleIntent.setAction(NotificationToggleReceiver.ACTION_TOGGLE);
        if (Sdk.VER >= 11) {
            return PendingIntent.getBroadcast(this, 1, toggleIntent, getPendingIntentFlags());
        }
        try {
            return (PendingIntent) PendingIntent.class.getMethod(
                    "getBroadcast", Context.class, int.class, Intent.class, int.class)
                    .invoke(null, this, 1, toggleIntent, getPendingIntentFlags());
        } catch (Throwable e) {
            return PendingIntent.getActivity(this, 1, toggleIntent, getPendingIntentFlags());
        }
    }

    private void goForeground() {

        Notification n = buildNotificationV16(this, "CRMusic", "",
                null, buildTogglePending(), false);
        try {
            if (!hasValidChannel(n)) {
                throw new IllegalStateException("notification has no valid channel");
            }
            startForeground(NOTIFICATION_ID, n);
            Log.i("CRMusicFg", "startForeground ok");
        } catch (Throwable t) {
            Log.e("CRMusicFg", "startForeground failed, fallback to notify: " + t);
            try {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                nm.notify(NOTIFICATION_ID, n);
            } catch (Throwable ignored) {}
        }
    }

    private static boolean hasValidChannel(Notification n) {
        if (Sdk.VER < 26) return true;
        if (n == null) return false;
        try {
            String ch = Api26Notification.channelId(n);
            return ch != null && ch.length() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private void updateNotification() {
        syncMediaState();
        if (songIds == null || currentIndex >= songNames.size()) return;
        if (notificationDismissed) return;

        String title = songNames.get(currentIndex);
        String artist = songArtists.get(currentIndex);
        String text = title + " - " + artist;
        PendingIntent pendingContent = buildContentIntent();
        PendingIntent pendingToggle = buildTogglePending();
        boolean playing = isPlayingInternal();

        final String cover = getCurrentCoverUrl();
        final String playUrl = getCurrentPlayUrl();
        String artKey;
        if (cover != null && cover.length() > 0) {
            artKey = cover;
        } else if (playUrl != null && playUrl.startsWith("file://")) {

            artKey = "local:" + playUrl.substring(7);
        } else {
            artKey = "";
        }
        if (artKey.length() > 0 && !artKey.equals(artUrl)) {
            artUrl = artKey;
            artBitmap = AlbumArt.cached(artKey);
            if (artBitmap == null) {
                artBitmap = null;
                if (artKey.startsWith("local:")) {
                    AlbumArt.loadEmbedded(artKey.substring(6), new AlbumArt.Callback() {
                        @Override
                        public void onLoaded(String url, android.graphics.Bitmap art) {
                            if (url != null && url.equals(artUrl) && art != null) {
                                artBitmap = art;
                                updateNotification();
                            }
                        }
                    });
                } else {
                    AlbumArt.load(artKey, new AlbumArt.Callback() {
                        @Override
                        public void onLoaded(String url, android.graphics.Bitmap art) {
                            if (url != null && url.equals(artUrl) && art != null) {
                                artBitmap = art;
                                updateNotification();
                            }
                        }
                    });
                }
            } else {
                syncMediaState();
            }
        } else if (artKey.length() == 0 && artUrl != null && artUrl.length() > 0) {

            artUrl = "";
            artBitmap = null;
            syncMediaState();
        }

        Notification notification;
        if (Sdk.VER >= 21 && mediaHelper != null) {

            notification = MediaNotificationHelper.build(this, mediaHelper, title, artist, artBitmap,
                    pendingContent,
                    buildActionPending(NotificationToggleReceiver.ACTION_PREV, 2),
                    pendingToggle,
                    buildActionPending(NotificationToggleReceiver.ACTION_NEXT, 3),
                    playing);
        } else if (Sdk.VER >= 16) {
            notification = buildNotificationV16(this, title, text, pendingContent, pendingToggle, playing);
        } else if (Sdk.VER >= 11) {
            notification = buildNotificationV11(this, title, text, pendingContent);
        } else {
            notification = new Notification(R.drawable.ic_launcher, text, System.currentTimeMillis());
            notification.flags |= Notification.FLAG_ONGOING_EVENT;
            try {
                notification.getClass().getMethod("setLatestEventInfo", Context.class,
                        CharSequence.class, CharSequence.class, PendingIntent.class)
                        .invoke(notification, this, "CRMusic", text, pendingContent);
            } catch (Throwable ignored) {}
        }

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(NOTIFICATION_ID, notification);
    }

    public static boolean hasPlayed() {
        return sHasPlayed && sSongIds != null && sCurrentIndex < sSongIds.size();
    }

    public static boolean isPlayingNow() {
        MusicPlayerService s = sSelf;
        return s != null && s.isPlaying();
    }

    public static void requestPrev(Context c) {
        MusicPlayerService s = sSelf;
        if (s != null) {
            s.playPrevious();
            return;
        }
        startControlService(c, NotificationToggleReceiver.ACTION_PREV);
    }

    public static void requestNext(Context c) {
        MusicPlayerService s = sSelf;
        if (s != null) {
            s.playNext();
            return;
        }
        startControlService(c, NotificationToggleReceiver.ACTION_NEXT);
    }

    private static void startControlService(Context c, String action) {
        Intent i = new Intent(c, MusicPlayerService.class);
        i.setAction(action);
        try {

            if (Sdk.VER >= 26) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Throwable t) {
            Log.w("CRMusic", action + " ignored: " + t);
        }
    }

    public static void requestToggle(Context c) {

        MusicPlayerService s = sSelf;
        if (s != null) {
            s.togglePlayPause();
            return;
        }
        Intent i = new Intent(c, MusicPlayerService.class);
        i.setAction(NotificationToggleReceiver.ACTION_TOGGLE);
        try {

            if (Sdk.VER >= 26) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Throwable t) {
            Log.w("CRMusic", "toggle ignored: " + t);
        }
    }

    public static long getCurrentSongId() {
        return sSongIds != null && sCurrentIndex < sSongIds.size() ? sSongIds.get(sCurrentIndex) : 0;
    }

    public static String getCurrentSongName() {
        return sSongNames != null && sCurrentIndex < sSongNames.size() ? sSongNames.get(sCurrentIndex) : null;
    }

    public static String getCurrentSongArtist() {
        return sSongArtists != null && sCurrentIndex < sSongArtists.size() ? sSongArtists.get(sCurrentIndex) : null;
    }

    public static String getCurrentCoverUrl() {
        return sCoverUrls != null && sCurrentIndex < sCoverUrls.size() ? sCoverUrls.get(sCurrentIndex) : null;
    }

    public static String getCurrentPlayUrl() {
        return sPlayUrls != null && sCurrentIndex < sPlayUrls.size() ? sPlayUrls.get(sCurrentIndex) : null;
    }

    public static ArrayList<Long> getSongIds() { return sSongIds; }
    public static ArrayList<String> getSongNames() { return sSongNames; }
    public static ArrayList<String> getSongArtists() { return sSongArtists; }
    public static ArrayList<String> getCoverUrls() { return sCoverUrls; }
    public static ArrayList<String> getPlayUrls() { return sPlayUrls; }
    public static int getStaticCurrentIndex() { return sCurrentIndex; }

    public static void clearPlaybackState() {
        sHasPlayed = false;
        sCurrentIndex = 0;
    }

    public int getRepeatMode() {
        return repeatMode;
    }

    public int cycleRepeatMode() {
        if (com.crmusic.legacy.util.RoamEngine.isRoaming()) {

            repeatMode = (repeatMode == MODE_SINGLE) ? MODE_LIST : MODE_SINGLE;
        } else {
            repeatMode = (repeatMode + 1) % 3;
        }
        getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                .edit().putInt("repeat_mode", repeatMode).commit();
        return repeatMode;
    }

    private final java.util.ArrayList<Integer> shuffleBag = new java.util.ArrayList<Integer>();
    private int shuffleBagSize = -1;

    private void resetShuffleBag() {
        shuffleBag.clear();
        shuffleBagSize = -1;
    }

    private void refillShuffleBag(int n) {
        shuffleBag.clear();
        for (int i = 0; i < n; i++) shuffleBag.add(i);
        java.util.Collections.shuffle(shuffleBag, sRandom);
        int pos = shuffleBag.indexOf(currentIndex);
        if (pos >= 0) {
            shuffleBag.remove(pos);
            shuffleBag.add(currentIndex);
        }
        shuffleBagSize = n;
    }

    private int randomIndex() {
        if (songIds == null || songIds.isEmpty()) return currentIndex;
        int n = songIds.size();
        if (n == 1) return 0;
        if (shuffleBagSize != n || shuffleBag.isEmpty()) refillShuffleBag(n);
        int idx = shuffleBag.remove(shuffleBag.size() - 1);
        if (shuffleBag.isEmpty()) shuffleBagSize = -1;
        return idx;
    }

    public boolean isFavorite(long songId) {
        return com.crmusic.legacy.util.FavoriteStore.isFavorite(this, songId);
    }

    public boolean toggleFavorite(long songId, String name, String artist, String cover) {
        return com.crmusic.legacy.util.FavoriteStore.toggle(this, songId, name, artist, cover);
    }

private android.content.SharedPreferences getPrefs() {
        return getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
    }

    private static Notification buildNotificationV16(Context ctx, String title, String text,
            PendingIntent contentIntent, PendingIntent toggleIntent, boolean playing) {
        try {
            Class<?> builderClass = Class.forName("android.app.Notification$Builder");
            Object builder;
            if (Sdk.VER >= 26) {

                builder = builderClass.getConstructor(Context.class, String.class)
                        .newInstance(ctx, CHANNEL_ID);
            } else {
                builder = builderClass.getConstructor(Context.class).newInstance(ctx);
            }
            builderClass.getMethod("setSmallIcon", int.class).invoke(builder, R.drawable.ic_launcher);
            builderClass.getMethod("setContentTitle", CharSequence.class).invoke(builder, "CRMusic");
            builderClass.getMethod("setContentText", CharSequence.class).invoke(builder, text);
            builderClass.getMethod("setContentIntent", PendingIntent.class).invoke(builder, contentIntent);
            builderClass.getMethod("setOngoing", boolean.class).invoke(builder, true);
            builderClass.getMethod("setWhen", long.class).invoke(builder, System.currentTimeMillis());
            builderClass.getMethod("addAction", int.class, CharSequence.class, PendingIntent.class)
                    .invoke(builder, playing ? R.drawable.ic_pause : R.drawable.ic_play,
                            playing ? "暂停" : "播放", toggleIntent);
            if (Sdk.VER >= 21) {
                try {

                    builderClass.getMethod("setVisibility", int.class).invoke(builder, 1);
                } catch (Throwable ignored) {}
            }
            return (Notification) builderClass.getMethod("build").invoke(builder);
        } catch (Throwable e) {
            return new Notification(R.drawable.ic_launcher, text, System.currentTimeMillis());
        }
    }

    private static Notification buildNotificationV11(Context ctx, String title, String text,
            PendingIntent contentIntent) {
        try {
            Class<?> builderClass = Class.forName("android.app.Notification$Builder");
            Object builder = builderClass.getConstructor(Context.class).newInstance(ctx);
            builderClass.getMethod("setSmallIcon", int.class).invoke(builder, R.drawable.ic_launcher);
            builderClass.getMethod("setContentTitle", CharSequence.class).invoke(builder, "CRMusic");
            builderClass.getMethod("setContentText", CharSequence.class).invoke(builder, text);
            builderClass.getMethod("setContentIntent", PendingIntent.class).invoke(builder, contentIntent);
            builderClass.getMethod("setOngoing", boolean.class).invoke(builder, true);
            return (Notification) builderClass.getMethod("getNotification").invoke(builder);
        } catch (Throwable e) {
            return new Notification(R.drawable.ic_launcher, text, System.currentTimeMillis());
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (mediaHelper != null) {
            mediaHelper.release();
            mediaHelper = null;
        }
        sSelf = null;
        if (audioFocus != null) {
            try {
                audioFocus.release();
            } catch (Throwable ignored) {
            }
            audioFocus = null;
        }

        synchronized (playerLock) {
            playGeneration++;
            if (mediaPlayer != null) {
                try {
                    mediaPlayer.release();
                } catch (Throwable ignored) {
                }
                mediaPlayer = null;
            }
        }

        if (Sdk.VER >= 5) {
            try {
                stopForeground(true);
            } catch (Throwable ignored) {
            }
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.cancel(NOTIFICATION_ID);

        clearPlaybackState();
    }

    @SuppressWarnings("deprecation")
    private void createNotificationChannel() {
        if (Sdk.VER >= 26) {
            try {
                Class<?> channelClass = Class.forName("android.app.NotificationChannel");
                Object channel = channelClass.getConstructor(String.class, CharSequence.class, int.class)
                        .newInstance(CHANNEL_ID, "CRMusic", 2);

                channelClass.getMethod("setLockscreenVisibility", int.class).invoke(channel, 1);
                Class<?> nmClass = Class.forName("android.app.NotificationManager");
                Object nm = getSystemService(nmClass);
                nmClass.getMethod("createNotificationChannel", channelClass).invoke(nm, channel);
            } catch (Throwable ignored) {}
        }
    }

    private int getPendingIntentFlags() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Sdk.VER >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return flags;
    }
}
