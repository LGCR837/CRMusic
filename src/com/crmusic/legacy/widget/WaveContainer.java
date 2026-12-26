package com.crmusic.legacy.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

public class WaveContainer extends LinearLayout {

    private int[] waveOffsets = new int[0];
    private int[] waveApplied = new int[0];

    public WaveContainer(Context context) {
        super(context);
    }

    public WaveContainer(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public void setWaveOffsets(int[] offsets) {
        waveOffsets = (offsets != null) ? offsets : new int[0];
        applyOffsets();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);

        int n = getChildCount();
        if (waveApplied.length != n) {
            waveApplied = new int[n];
        } else {
            for (int i = 0; i < waveApplied.length; i++) waveApplied[i] = 0;
        }
        applyOffsets();
    }

    private void applyOffsets() {
        int n = getChildCount();
        if (waveApplied.length != n) waveApplied = new int[n];
        n = Math.min(n, waveOffsets.length);
        for (int i = 0; i < n; i++) {
            int want = waveOffsets[i];
            int delta = want - waveApplied[i];
            if (delta != 0) {
                getChildAt(i).offsetTopAndBottom(delta);
                waveApplied[i] = want;
            }
        }
    }
}
