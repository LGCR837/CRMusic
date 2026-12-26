package com.crmusic.legacy.player;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;

final class Api33Receiver {

    static void registerNotExported(Context ctx, BroadcastReceiver receiver, IntentFilter filter) {
        ctx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
    }

    private Api33Receiver() {
    }
}
