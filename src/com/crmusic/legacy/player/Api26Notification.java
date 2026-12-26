package com.crmusic.legacy.player;

import android.app.Notification;

final class Api26Notification {

    static String channelId(Notification n) {
        return n.getChannelId();
    }

    private Api26Notification() {
    }
}
