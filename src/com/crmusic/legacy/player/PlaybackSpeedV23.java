package com.crmusic.legacy.player;

import android.media.MediaPlayer;
import android.media.PlaybackParams;

final class PlaybackSpeedV23 {

    static boolean apply(MediaPlayer mp, float speed) {
        if (mp == null) return false;
        try {
            PlaybackParams params = new PlaybackParams();
            params.setSpeed(speed);
            params.setPitch(1.0f);
            mp.setPlaybackParams(params);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private PlaybackSpeedV23() {
    }
}
