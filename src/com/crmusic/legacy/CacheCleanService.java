package com.crmusic.legacy;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

public class CacheCleanService extends Service {

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        try {
            stopSelf();
        } catch (Throwable ignored) {
        }
        return START_NOT_STICKY;
    }
}
