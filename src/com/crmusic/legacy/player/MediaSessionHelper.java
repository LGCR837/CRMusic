package com.crmusic.legacy.player;

import com.crmusic.legacy.util.Sdk;

import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;

public final class MediaSessionHelper {

    private MediaSession session;

    public boolean attach(final MusicPlayerService service) {
        if (Sdk.VER < 21) return false;
        try {
            session = new MediaSession(service, "CRMusic");
            session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                    | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
            session.setCallback(new MediaSession.Callback() {
                @Override
                public void onPlay() {
                    if (!service.isPlaying()) service.togglePlayPause();
                }

                @Override
                public void onPause() {
                    if (service.isPlaying()) service.togglePlayPause();
                }

                @Override
                public void onSkipToNext() {
                    service.playNext();
                }

                @Override
                public void onSkipToPrevious() {
                    service.playPrevious();
                }

                @Override
                public void onSeekTo(long posMs) {
                    if (posMs < 0) return;
                    service.seekTo((int) posMs);
                    service.refreshMediaState();
                }

                @Override
                public void onStop() {
                    if (service.isPlaying()) service.togglePlayPause();
                }

            });
            session.setActive(true);
            return true;
        } catch (Throwable t) {
            release();
            return false;
        }
    }

    public void update(boolean playing, int positionMs, String title, String artist, int durationMs) {
        update(playing, positionMs, title, artist, durationMs, null);
    }

    public void update(boolean playing, int positionMs, String title, String artist, int durationMs,
                       android.graphics.Bitmap art) {
        if (session == null) return;
        try {

            long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                    | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP
                    | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                    | PlaybackState.ACTION_SEEK_TO;
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(actions)
                    .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                            positionMs < 0 ? 0 : positionMs, playing ? 1.0f : 0f)
                    .build());
            if (title != null && title.length() > 0) {
                MediaMetadata.Builder md = new MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                        .putString(MediaMetadata.METADATA_KEY_ARTIST, artist == null ? "" : artist);
                if (durationMs > 0) md.putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs);
                if (art != null) md.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
                session.setMetadata(md.build());
            }
        } catch (Throwable ignored) {
        }
    }

    public MediaSession.Token token() {
        try {
            return session == null ? null : session.getSessionToken();
        } catch (Throwable t) {
            return null;
        }
    }

    public void release() {
        if (session == null) return;
        try {
            session.setActive(false);
            session.release();
        } catch (Throwable ignored) {
        }
        session = null;
    }
}
