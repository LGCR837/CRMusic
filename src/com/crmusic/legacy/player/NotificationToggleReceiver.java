package com.crmusic.legacy.player;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class NotificationToggleReceiver extends BroadcastReceiver {
    public static final String ACTION_TOGGLE = "com.crmusic.legacy.NOTIFICATION_TOGGLE";
    public static final String ACTION_PREV = "com.crmusic.legacy.NOTIFICATION_PREV";
    public static final String ACTION_NEXT = "com.crmusic.legacy.NOTIFICATION_NEXT";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (ACTION_TOGGLE.equals(action)) {
            MusicPlayerService.requestToggle(context);
        } else if (ACTION_PREV.equals(action)) {
            MusicPlayerService.requestPrev(context);
        } else if (ACTION_NEXT.equals(action)) {
            MusicPlayerService.requestNext(context);
        }
    }
}
