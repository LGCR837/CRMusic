package com.crmusic.legacy.util;

import android.content.Context;
import android.view.KeyEvent;

public final class KeyMode {
    private static volatile boolean keyActive;

    private KeyMode() { }

    public static boolean noteKeyEvent(KeyEvent e) {
        if (e == null || e.getAction() != KeyEvent.ACTION_DOWN) return false;
        int k = e.getKeyCode();
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_TAB:
            case KeyEvent.KEYCODE_MENU:
                if (keyActive) return false;
                keyActive = true;
                return true;
            default:
                return false;
        }
    }

    public static boolean isKeyActive() {
        return keyActive;
    }

    public static boolean isKeyUi(Context c) {
        return keyActive || FocusUtil.isKeyDevice(c);
    }
}
