package com.crmusic.legacy.util;

import android.content.Context;
import android.content.Intent;

public final class DirPicker {

    private DirPicker() {
    }

    public static boolean canUseSystemPicker(Context ctx) {
        if (ctx == null || Sdk.VER < 21) return false;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            return i.resolveActivity(ctx.getPackageManager()) != null;
        } catch (Throwable t) {
            return false;
        }
    }
}
