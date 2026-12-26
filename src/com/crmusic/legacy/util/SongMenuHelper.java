package com.crmusic.legacy.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.widget.Toast;

import com.crmusic.legacy.R;
import com.crmusic.legacy.model.Song;

public class SongMenuHelper {
    private static final int REQ_STORAGE = 8801;

    private static java.lang.ref.WeakReference<Activity> pendingActivityRef;
    private static String pendingUrl;
    private static String pendingCoverUrl;
    private static long pendingSongId;
    private static String pendingName;
    private static String pendingArtist;

    public static void showMenu(final Activity activity, final Song song, String playUrl) {
        showMenu(activity, song, playUrl, null, null, null, null);
    }

    public static void showMenu(final Activity activity, final Song song, String playUrl,
                                final Runnable afterChange) {
        showMenu(activity, song, playUrl, null, null, null, afterChange);
    }

    public static void showMenu(final Activity activity, final Song song, String playUrl,
                                final String lyrics, final String extraLabel, final Runnable extraAction) {
        showMenu(activity, song, playUrl, lyrics, extraLabel, extraAction, null, false);
    }

    public static void showMenu(final Activity activity, final Song song, String playUrl,
                                final String lyrics, final String extraLabel, final Runnable extraAction,
                                final boolean withSpeed) {
        showMenu(activity, song, playUrl, lyrics, extraLabel, extraAction, null, withSpeed);
    }

    public static void showMenu(final Activity activity, final Song song, String playUrl,
                                final String lyrics, final String extraLabel,
                                final Runnable extraAction, final Runnable afterChange) {
        showMenu(activity, song, playUrl, lyrics, extraLabel, extraAction, afterChange, false);
    }

    private static void showMenu(final Activity activity, final Song song, String playUrl,
                                 final String lyrics, final String extraLabel,
                                 final Runnable extraAction, final Runnable afterChange,
                                 final boolean withSpeed) {
        final long songId = song.getId();
        final String name = song.getName() != null ? song.getName() : "";
        final String artist = song.getOwnerName() != null ? song.getOwnerName() : "";
        final String songInfo = name + " - " + artist;    final String url = (playUrl != null && playUrl.length() > 0) ? playUrl : song.getPlayUrl();
        final String coverUrl = song.getCoverUrl() != null ? song.getCoverUrl() : "";

        final boolean downloaded = CRDownloadManager.isSongDownloaded(activity, songId);

        final boolean faved = songId > 0 && com.crmusic.legacy.util.FavoriteStore.isFavorite(activity, songId);
        final boolean canFav = songId > 0;

        final java.util.ArrayList<Integer> actions = new java.util.ArrayList<Integer>();
        final java.util.ArrayList<String> labels = new java.util.ArrayList<String>();

        if (downloaded) {
            labels.add(activity.getString(R.string.re_download));
            actions.add(A_DOWNLOAD);
            labels.add(activity.getString(R.string.delete_local));
            actions.add(A_DELETE_LOCAL);
        } else {
            labels.add(activity.getString(R.string.download_song));
            actions.add(A_DOWNLOAD);
        }

        if (canFav) {
            labels.add(activity.getString(faved ? R.string.menu_unfavorite : R.string.menu_favorite));
            actions.add(faved ? A_UNFAVORITE : A_FAVORITE);
        }

        labels.add(activity.getString(R.string.add_to_playlist));
        actions.add(A_ADD_TO_PLAYLIST);

        if (songId > 0) {
            boolean roaming = com.crmusic.legacy.util.RoamEngine.isRoaming();
            labels.add(activity.getString(roaming ? R.string.roam_stop : R.string.roam_start));
            actions.add(A_ROAM);
        }

        final boolean inHistory = songId > 0 && com.crmusic.legacy.db.DatabaseHelper
                .getInstance(activity).isInHistory(songId);
        if (inHistory) {
            labels.add(activity.getString(R.string.menu_remove_from_history));
            actions.add(A_REMOVE_HISTORY);
        }

        labels.add(activity.getString(R.string.share_song));
        actions.add(A_SHARE);
        labels.add(activity.getString(R.string.copy_audio_link));
        actions.add(A_COPY_URL);
        labels.add(activity.getString(R.string.copy_song_info));
        actions.add(A_COPY_INFO);
        if (lyrics != null && lyrics.length() > 0) {
            labels.add(activity.getString(R.string.copy_lyrics));
            actions.add(A_COPY_LYRICS);
        }

        if (extraLabel != null && extraLabel.length() > 0) {
            labels.add(extraLabel);
            actions.add(A_EXTRA);
        }

        if (withSpeed && PlaybackSpeed.isSupported()) {
            float curSpeed = PlaybackSpeed.get(activity);
            String speedLabel = activity.getString(R.string.playback_speed);
            if (Math.abs(curSpeed - PlaybackSpeed.DEFAULT) > 0.0001f) {
                speedLabel = speedLabel + " " + PlaybackSpeed.label(curSpeed);
            }
            labels.add(speedLabel);
            actions.add(A_SPEED);
        }

        final String[] items = labels.toArray(new String[0]);

        DialogInterface.OnClickListener onClick = new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (which < 0 || which >= actions.size()) return;
                int a = actions.get(which);
                switch (a) {
                    case A_DOWNLOAD:
                        startDownload(activity, url, coverUrl, songId, name, artist);
                        break;
                    case A_DELETE_LOCAL:
                        CRDownloadManager.deleteSong(activity, songId);
                        Toast.makeText(activity, R.string.local_deleted, Toast.LENGTH_SHORT).show();
                        if (afterChange != null) {
                            try {
                                afterChange.run();
                            } catch (Throwable ignored) {
                            }
                        }
                        break;
                    case A_FAVORITE:
                        doFavorite(activity, song, true, name, artist, coverUrl);
                        break;
                    case A_UNFAVORITE:
                        doFavorite(activity, song, false, name, artist, coverUrl);
                        break;
                    case A_REMOVE_HISTORY:
                        doRemoveFromHistory(activity, songId);
                        if (afterChange != null) {
                            try {
                                afterChange.run();
                            } catch (Throwable ignored) {
                            }
                        }
                        break;
                    case A_SHARE:
                        shareSong(activity, songId);
                        break;
                    case A_COPY_URL:
                        copyToClipboard(activity, url);
                        break;
                    case A_COPY_LYRICS:
                        copyToClipboard(activity, lyrics);
                        break;
                    case A_COPY_INFO:
                        copyToClipboard(activity, songInfo);
                        break;
                    case A_ADD_TO_PLAYLIST:
                        addToPlaylist(activity, song);
                        break;
                    case A_ROAM:
                        dialog.dismiss();
                        if (com.crmusic.legacy.util.RoamEngine.isRoaming()) {
                            com.crmusic.legacy.util.RoamEngine.stop();
                            Toast.makeText(activity, R.string.roam_stopped, Toast.LENGTH_SHORT).show();
                        } else {
                            com.crmusic.legacy.util.RoamEngine.startFromSong(activity, song);
                        }
                        break;
                    case A_EXTRA:

                        dialog.dismiss();
                        if (extraAction != null) extraAction.run();
                        break;
                    case A_SPEED:
                        dialog.dismiss();
                        showSpeedDialog(activity);
                        break;
                }
            }
        };

        try {
            AlertDialog.Builder builder = new AlertDialog.Builder(activity);
            builder.setTitle(songInfo);
            builder.setItems(items, onClick);
            DialogTint.applyAuto(activity, builder.show());
        } catch (Throwable t1) {
            try {
                AlertDialog.Builder retry = new AlertDialog.Builder(activity, android.R.style.Theme_Holo_Light_Dialog);
                retry.setTitle(songInfo);
                retry.setItems(items, onClick);
                DialogTint.applyAuto(activity, retry.show());
            } catch (Throwable t2) {
                Toast.makeText(activity, "无法打开菜单", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static final int A_DOWNLOAD = 1;
    private static final int A_DELETE_LOCAL = 2;
    private static final int A_FAVORITE = 3;
    private static final int A_UNFAVORITE = 4;
    private static final int A_REMOVE_HISTORY = 5;
    private static final int A_SHARE = 6;
    private static final int A_COPY_URL = 7;
    private static final int A_COPY_INFO = 8;
    private static final int A_ADD_TO_PLAYLIST = 9;

    private static final int A_EXTRA = 10;
    private static final int A_COPY_LYRICS = 11;

    private static final int A_ROAM = 12;

    private static final int A_SPEED = 13;

    private static void showSpeedDialog(final Activity activity) {
        if (!PlaybackSpeed.isSupported()) return;
        final float[] speeds = PlaybackSpeed.SPEEDS;
        final String[] labels = new String[speeds.length];
        final float cur = PlaybackSpeed.get(activity);
        int checked = 0;
        for (int i = 0; i < speeds.length; i++) {
            labels[i] = PlaybackSpeed.label(speeds[i]);
            if (Math.abs(speeds[i] - cur) < 0.0001f) checked = i;
        }
        DialogInterface.OnClickListener pick = new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (which >= 0 && which < speeds.length) applySpeed(activity, speeds[which]);
                dialog.dismiss();
            }
        };
        DialogInterface.OnClickListener reset = new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                applySpeed(activity, PlaybackSpeed.DEFAULT);
            }
        };
        try {
            AlertDialog dlg = new AlertDialog.Builder(activity)
                    .setTitle(R.string.playback_speed)
                    .setSingleChoiceItems(labels, checked, pick)
                    .setNegativeButton(R.string.playback_speed_reset, reset)
                    .setPositiveButton(R.string.cancel, null)
                    .show();
            DialogTint.applyAuto(activity, dlg);
        } catch (Throwable t1) {
            try {
                AlertDialog dlg = new AlertDialog.Builder(activity, android.R.style.Theme_Holo_Light_Dialog)
                        .setTitle(R.string.playback_speed)
                        .setSingleChoiceItems(labels, checked, pick)
                        .setNegativeButton(R.string.playback_speed_reset, reset)
                        .setPositiveButton(R.string.cancel, null)
                        .show();
                DialogTint.applyAuto(activity, dlg);
            } catch (Throwable t2) {
                Toast.makeText(activity, "无法打开倍速设置", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static void applySpeed(Activity activity, float speed) {
        try {
            boolean ok = com.crmusic.legacy.player.MusicPlayerService.applyPlaybackSpeed(activity, speed);
            if (!ok) {
                Toast.makeText(activity, R.string.playback_speed_unsupported, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            Toast.makeText(activity, R.string.playback_speed_unsupported, Toast.LENGTH_SHORT).show();
        }
    }

    private static void doFavorite(Activity activity, Song song, boolean fav,
                                   String name, String artist, String cover) {
        long songId = song.getId();
        try {
            com.crmusic.legacy.util.FavoriteStore.toggle(activity, songId, name, artist, cover);
            com.crmusic.legacy.sync.SyncManager.onFavoriteChanged(
                    songId, fav, System.currentTimeMillis(), name, artist, cover);
            Toast.makeText(activity, fav ? "已收藏" : "已取消收藏", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(activity, fav ? "收藏失败" : "取消收藏失败", Toast.LENGTH_SHORT).show();
        }
    }

    private static void doRemoveFromHistory(Activity activity, long songId) {
        try {
            com.crmusic.legacy.db.DatabaseHelper.getInstance(activity).deleteHistory(songId);
            com.crmusic.legacy.sync.SyncManager.onHistoryRemoved(songId);
            Toast.makeText(activity, "已从最近播放移除", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(activity, "移除失败", Toast.LENGTH_SHORT).show();
        }
    }

    public static void shareSong(Activity activity, long songId) {
        if (songId <= 0) {
            Toast.makeText(activity, "本地歌曲无法分享", Toast.LENGTH_SHORT).show();
            return;
        }
        final String shareUrl = "http://ii.reverie.dpdns.org/crmusicshare/" + songId;
        try {
            copyToClipboard(activity, shareUrl);
        } catch (Throwable ignored) {
        }
        try {
            android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(android.content.Intent.EXTRA_TEXT, shareUrl);
            activity.startActivity(android.content.Intent.createChooser(send, "分享歌曲"));
        } catch (Throwable t) {

            Toast.makeText(activity, "分享链接已复制: " + shareUrl, Toast.LENGTH_LONG).show();
        }
    }

    private static void startDownload(final Activity activity, final String url, final String coverUrl,
                                       final long songId, final String name, final String artist) {

        if (CRDownloadManager.needsWritePermission(activity)) {
            pendingActivityRef = new java.lang.ref.WeakReference<Activity>(activity);
            pendingUrl = url;
            pendingCoverUrl = coverUrl;
            pendingSongId = songId;
            pendingName = name;
            pendingArtist = artist;
            activity.requestPermissions(
                    new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, REQ_STORAGE);
            return;
        }
        doDownload(activity, url, coverUrl, songId, name, artist);
    }

    public static void onPermissionResult(Activity activity, int requestCode, int[] grantResults) {
        if (requestCode != REQ_STORAGE) return;
        Activity target = pendingActivityRef == null ? null : pendingActivityRef.get();
        pendingActivityRef = null;
        if (target == null) return;
        if (grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            doDownload(target, pendingUrl, pendingCoverUrl, pendingSongId, pendingName, pendingArtist);
        } else {
            Toast.makeText(target, "需要存储权限才能下载", Toast.LENGTH_SHORT).show();
        }
    }

    private static void doDownload(final Activity activity, final String url, final String coverUrl,
                                    final long songId, final String name, final String artist) {

        CRDownloadManager.downloadSongWithDialog(activity, url, songId, name, artist, coverUrl);
    }

    private static void copyToClipboard(Activity activity, String text) {
        if (Sdk.VER >= 11) {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) activity.getSystemService(Activity.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("crmusic", text));
        } else {
            android.text.ClipboardManager cm =
                    (android.text.ClipboardManager) activity.getSystemService(Activity.CLIPBOARD_SERVICE);
            cm.setText(text);
        }
        Toast.makeText(activity, "已复制", Toast.LENGTH_SHORT).show();
    }

    private static void addToPlaylist(final Activity activity, final com.crmusic.legacy.model.Song song) {
        final java.util.ArrayList<com.crmusic.legacy.model.MusicPlaylist> list =
                PlaylistDb.get(activity).list();
        final String[] names = new String[list.size() + 1];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i).name;
        names[list.size()] = activity.getString(R.string.new_playlist);

        SafeDialog.showWith(activity, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.add_to_playlist)
                        .setItems(names, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                if (which == list.size()) {
                                    showNewPlaylistDialog(activity, song);
                                    return;
                                }
                                com.crmusic.legacy.model.MusicPlaylist pl = list.get(which);
                                boolean added = PlaylistDb.get(activity).addSong(pl.id, song);
                                if (added) {
                                    com.crmusic.legacy.sync.SyncManager
                                            .recordPlaylistChange(activity, pl.id, false);
                                }
                                Toast.makeText(activity,
                                        activity.getString(R.string.added_to_playlist_fmt, pl.name),
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, activity.getString(R.string.add_to_playlist));
    }

    private static void showNewPlaylistDialog(final Activity activity,
                                              final com.crmusic.legacy.model.Song song) {
        final android.widget.EditText input = new android.widget.EditText(activity);
        input.setHint(R.string.playlist_name_hint);
        SafeDialog.showWith(activity, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.new_playlist)
                        .setView(input)
                        .setPositiveButton(R.string.confirm, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                String name = input.getText().toString().trim();
                                if (name.length() == 0) return;
                                long id = PlaylistDb.get(activity).create(name);
                                PlaylistDb.get(activity).addSong(id, song);
                                com.crmusic.legacy.sync.SyncManager
                                        .recordPlaylistChange(activity, id, false);
                                Toast.makeText(activity,
                                        activity.getString(R.string.added_to_playlist_fmt, name),
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, activity.getString(R.string.new_playlist));
    }
}
