package com.crmusic.legacy.player;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.session.MediaSession;

import com.crmusic.legacy.R;
import com.crmusic.legacy.util.Sdk;

public final class MediaNotificationHelper {

    private MediaNotificationHelper() {
    }

    public static Notification build(Context ctx, MediaSessionHelper sessionHelper,
                                     String title, String artist, Bitmap art,
                                     PendingIntent content, PendingIntent prev,
                                     PendingIntent toggle, PendingIntent next,
                                     boolean playing) {
        Notification.Builder b;
        if (Sdk.VER >= 26) {

            b = new Notification.Builder(ctx, MusicPlayerService.CHANNEL_ID);
        } else {
            b = new Notification.Builder(ctx);
        }
        b.setSmallIcon(R.drawable.ic_launcher);
        b.setContentTitle(title == null || title.length() == 0 ? "CRMusic" : title);
        b.setContentText(artist == null ? "" : artist);
        if (content != null) b.setContentIntent(content);
        b.setOngoing(true);
        b.setShowWhen(false);
        b.setVisibility(Notification.VISIBILITY_PUBLIC);
        b.setCategory(Notification.CATEGORY_TRANSPORT);
        if (art != null) b.setLargeIcon(art);

        b.addAction(new Notification.Action.Builder(R.drawable.ic_prev_act, "上一首", prev).build());
        b.addAction(new Notification.Action.Builder(
                playing ? R.drawable.ic_pause_act : R.drawable.ic_play_act,
                playing ? "暂停" : "播放", toggle).build());
        b.addAction(new Notification.Action.Builder(R.drawable.ic_next_act, "下一首", next).build());

        MediaSession.Token token = sessionHelper == null ? null : sessionHelper.token();
        if (token != null) {
            b.setStyle(new Notification.MediaStyle()
                    .setMediaSession(token)
                    .setShowActionsInCompactView(0, 1, 2));
        }
        if (Sdk.VER < 26) {
            b.setPriority(Notification.PRIORITY_LOW);
        }
        return b.build();
    }
}
