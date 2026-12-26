package com.crmusic.legacy.widget;

import android.view.View;

final class AmbientFrameV16 {
    private AmbientFrameV16() { }

    static void schedule(View v, Runnable r) {
        v.postOnAnimation(r);
    }
}
