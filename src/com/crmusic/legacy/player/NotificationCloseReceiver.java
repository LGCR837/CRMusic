package com.crmusic.legacy.player;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class NotificationCloseReceiver extends BroadcastReceiver {
    public static final String ACTION_CLOSE = "com.crmusic.legacy.CLOSE_NOTIFICATION";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_CLOSE.equals(intent.getAction())) {
            MusicPlayerService.setNotificationDismissed(true);
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            nm.cancel(MusicPlayerService.NOTIFICATION_ID);
        }
    }
}
