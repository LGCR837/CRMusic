package com.crmusic.legacy.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.crmusic.legacy.R;

public class SleepTimer {
    private static final String PREFS = "crmusic_prefs";
    private static final String KEY_END_AT = "sleep_end_at";
    private static final String KEY_MINUTES = "sleep_minutes";

    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static Context sApp;
    private static Runnable sOnExpire;
    private static boolean sTicking;

    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            sTicking = false;
            if (!isActive()) return;
            long remain = remainingMs();
            if (remain <= 0) {
                fire();
                return;
            }
            tick();
        }
    };

    public static void init(Context context) {
        sApp = context.getApplicationContext();
        if (prefs().getLong(KEY_END_AT, 0) <= System.currentTimeMillis()) {
            if (prefs().getLong(KEY_END_AT, 0) > 0) {
                fire();
            } else {
                clear();
            }
        } else {
            tick();
        }
    }

    public static void setOnExpireListener(Runnable r) {
        sOnExpire = r;
    }

    public static void start(int minutes) {
        if (minutes <= 0) return;
        if (sApp == null) return;
        prefs().edit()
                .putLong(KEY_END_AT, System.currentTimeMillis() + minutes * 60000L)
                .putInt(KEY_MINUTES, minutes)
                .commit();
        tick();
    }

    public static void cancel() {
        clear();
        HANDLER.removeCallbacks(TICK);
        sTicking = false;
    }

    public static boolean isActive() {
        return prefs().getLong(KEY_END_AT, 0) > System.currentTimeMillis();
    }

    public static boolean handleExpiredIfDue() {
        if (sApp == null) return false;
        long endAt = prefs().getLong(KEY_END_AT, 0);
        if (endAt <= 0 || endAt > System.currentTimeMillis()) return false;
        fire();
        return true;
    }

    public static long remainingMs() {
        return Math.max(0, prefs().getLong(KEY_END_AT, 0) - System.currentTimeMillis());
    }

    public static String menuLabel(Context context) {
        String base = context.getString(R.string.sleep_timer);
        if (!isActive()) return base;
        long remain = remainingMs();
        long totalSec = remain / 1000;
        long min = totalSec / 60;
        long sec = totalSec % 60;
        if (sec == 0) return base + " " + min + "min";
        return base + " " + min + "min" + sec + "s";
    }

    public static long minutesToMs(int minutes) {
        return minutes * 60000L;
    }

    private static void tick() {
        if (!isActive() || sTicking) return;
        sTicking = true;
        HANDLER.postDelayed(TICK, 1000L);
    }

    private static void fire() {
        clear();
        HANDLER.removeCallbacks(TICK);
        sTicking = false;
        Runnable r = sOnExpire;
        if (r != null) {
            try {
                r.run();
            } catch (Throwable ignored) {
            }
        }
        if (sApp != null) {
            Toast.makeText(sApp, R.string.sleep_expired, Toast.LENGTH_LONG).show();
        }
    }

    private static void clear() {
        if (sApp == null) return;
        prefs().edit().remove(KEY_END_AT).remove(KEY_MINUTES).commit();
    }

    private static SharedPreferences prefs() {
        return sApp.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
