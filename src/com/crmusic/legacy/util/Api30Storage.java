package com.crmusic.legacy.util;

import android.os.Environment;

public final class Api30Storage {

    public static boolean isExternalStorageManager() {
        return Environment.isExternalStorageManager();
    }

    private Api30Storage() {
    }
}
