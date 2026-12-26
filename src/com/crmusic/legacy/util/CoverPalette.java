package com.crmusic.legacy.util;

import android.graphics.Bitmap;
import android.graphics.Color;

public final class CoverPalette {

    public static int pickProgressAccent(int[] colors, boolean darkMode) {
        if (colors == null) return 0;
        int best = 0;
        float bestScore = -1f;
        for (int i = 0; i < colors.length; i++) {
            int c = colors[i];
            if (c == 0) continue;
            float[] hsv = new float[3];
            Color.colorToHSV(c, hsv);

            float score = darkMode ? hsv[2] * 0.75f + hsv[1] * 0.25f
                    : hsv[1] * 0.80f + hsv[2] * 0.20f;
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    private static final int SAMPLES = 24;
    private static final int H_BUCKETS = 24;
    private static final int S_BUCKETS = 5;
    private static final int V_BUCKETS = 5;
    private static final int BUCKETS = H_BUCKETS * S_BUCKETS * V_BUCKETS;

    private CoverPalette() { }

    public static int[] extract(Bitmap bmp) {
        if (bmp == null) return null;
        try {
            int w = bmp.getWidth(), h = bmp.getHeight();
            if (w <= 0 || h <= 0) return null;
            int stepX = Math.max(1, w / SAMPLES);
            int stepY = Math.max(1, h / SAMPLES);

            int[] count = new int[BUCKETS];
            int[] rSum = new int[BUCKETS];
            int[] gSum = new int[BUCKETS];
            int[] bSum = new int[BUCKETS];
            float[] sSum = new float[BUCKETS];
            float[] vSum = new float[BUCKETS];

            float[] hsv = new float[3];
            int used = 0;
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    int c = bmp.getPixel(x, y);
                    if (Color.alpha(c) < 180) continue;
                    Color.colorToHSV(c, hsv);
                    float s = hsv[1], v = hsv[2];
                    if (v < 0.08f) continue;
                    if (v > 0.97f && s < 0.04f) continue;
                    int hb = (int) (hsv[0] / 15f); if (hb >= H_BUCKETS) hb = H_BUCKETS - 1;
                    int sb = (int) (s * 4f); if (sb >= S_BUCKETS) sb = S_BUCKETS - 1;
                    int vb = (int) (v * 4f); if (vb >= V_BUCKETS) vb = V_BUCKETS - 1;
                    int key = (hb * S_BUCKETS + sb) * V_BUCKETS + vb;
                    count[key]++;
                    rSum[key] += Color.red(c);
                    gSum[key] += Color.green(c);
                    bSum[key] += Color.blue(c);
                    sSum[key] += s;
                    vSum[key] += v;
                    used++;
                }
            }
            if (used == 0) return null;

            int[] order = new int[BUCKETS];
            int n = 0;
            for (int i = 0; i < BUCKETS; i++) {
                if (count[i] > 0) order[n++] = i;
            }
            for (int i = 0; i < n - 1; i++) {
                for (int j = i + 1; j < n; j++) {
                    if (score(count, sSum, vSum, order[j]) > score(count, sSum, vSum, order[i])) {
                        int t = order[i]; order[i] = order[j]; order[j] = t;
                    }
                }
            }

            float[][] pickedHsv = new float[3][3];
            int got = 0;
            for (int i = 0; i < n && got < 3; i++) {
                int k = order[i];
                int r = rSum[k] / count[k], g = gSum[k] / count[k], b = bSum[k] / count[k];
                float[] ph = new float[3];
                Color.RGBToHSV(r, g, b, ph);
                if (!duplicate(pickedHsv, got, ph)) {
                    pickedHsv[got][0] = ph[0];
                    pickedHsv[got][1] = ph[1];
                    pickedHsv[got][2] = ph[2];
                    got++;
                }
            }
            if (got == 0) return null;

            for (int i = got; i < 3; i++) {
                float[] base = pickedHsv[0];
                float[] d = new float[3];
                d[0] = base[0];
                if (i % 2 == 0) d[0] += 24f * Math.max(1, i / 2);
                else d[0] -= 24f * Math.max(1, i / 2);
                d[0] = d[0] < 0 ? d[0] + 360f : (d[0] >= 360f ? d[0] - 360f : d[0]);
                if (i % 2 == 0) { d[1] = base[1] * 0.82f; d[2] = base[2] * 0.84f; }
                else { d[1] = base[1] * 1.08f; d[2] = base[2] * 1.06f; }
                d[1] = clamp(d[1], 0.22f, 0.72f);
                d[2] = clamp(d[2], 0.42f, 0.88f);
                pickedHsv[i] = d;
            }

            return new int[] {
                    Color.HSVToColor(pickedHsv[0]),
                    Color.HSVToColor(pickedHsv[1]),
                    Color.HSVToColor(pickedHsv[2])
            };
        } catch (Throwable t) {
            return null;
        }
    }

    private static float score(int[] count, float[] sSum, float[] vSum, int k) {
        float as = sSum[k] / count[k], av = vSum[k] / count[k];
        return count[k] * 0.7f + as * 18f + av * 12f;
    }

    private static boolean duplicate(float[][] picked, int got, float[] c) {
        for (int i = 0; i < got; i++) {
            float dh = Math.abs(picked[i][0] - c[0]);
            if (dh > 180f) dh = 360f - dh;
            if (dh < 18f && Math.abs(picked[i][1] - c[1]) < 0.22f
                    && Math.abs(picked[i][2] - c[2]) < 0.24f) {
                return true;
            }
        }
        return false;
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
