package com.crmusic.legacy.player;

import com.crmusic.legacy.util.Sdk;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Build;

class AudioFocusHelper {

    interface Callback {

        void onFocusLost();

        void onFocusTransient();

        void onNoisy();
    }

    private final AudioManager am;
    private final Callback cb;
    private final Context appContext;

    private Object focusRequest;

    private boolean noisyRegistered;

    private final AudioManager.OnAudioFocusChangeListener listener =
            new AudioManager.OnAudioFocusChangeListener() {
                @Override
                public void onAudioFocusChange(int focusChange) {
                    if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
                        cb.onFocusLost();
                    } else if (focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                            || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                        cb.onFocusTransient();
                    }
                }
            };

    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) {
                cb.onNoisy();
            }
        }
    };

    AudioFocusHelper(Context context, Callback cb) {
        this.appContext = context.getApplicationContext();
        this.cb = cb;
        this.am = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
    }

    boolean request() {
        if (am == null) return false;
        try {
            if (Sdk.VER >= 26) {
                if (focusRequest == null) {
                    focusRequest = new android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                            .setOnAudioFocusChangeListener(listener)
                            .build();
                }
                return am.requestAudioFocus((android.media.AudioFocusRequest) focusRequest)
                        == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            }
            return am.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                    == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    void registerNoisy() {
        if (noisyRegistered) return;
        try {
            IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if (Sdk.VER >= 33) {

                Api33Receiver.registerNotExported(appContext, noisyReceiver, filter);
            } else {
                appContext.registerReceiver(noisyReceiver, filter);
            }
            noisyRegistered = true;
        } catch (Throwable ignored) {
        }
    }

    void unregisterNoisy() {
        if (!noisyRegistered) return;
        try {
            appContext.unregisterReceiver(noisyReceiver);
        } catch (Throwable ignored) {
        }
        noisyRegistered = false;
    }

    void abandon() {
        if (am == null) return;
        try {
            if (Sdk.VER >= 26) {
                if (focusRequest != null) {
                    am.abandonAudioFocusRequest((android.media.AudioFocusRequest) focusRequest);
                }
            } else {
                am.abandonAudioFocus(listener);
            }
        } catch (Throwable ignored) {
        }
    }

    void release() {
        unregisterNoisy();
        abandon();
    }
}
