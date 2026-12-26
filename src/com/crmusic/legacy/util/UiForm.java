package com.crmusic.legacy.util;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.crmusic.legacy.R;

public final class UiForm {
    private static final String PREFS = "crmusic_prefs";
    private static final String KEY_ROUND = "ui_form_round";

    private UiForm() {
    }

    public static boolean isRound(Context c) {
        if (c == null) return false;
        try {
            return c.getApplicationContext()
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean(KEY_ROUND, false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setRound(Context c, boolean round) {
        if (c == null) return;
        try {
            c.getApplicationContext()
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ROUND, round).commit();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isWatch(Context c) {
        if (c == null) return false;
        if (isRound(c)) return true;
        try {
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            float d = dm.density;
            int w = dm.widthPixels, h = dm.heightPixels;
            int minDp = (int) (Math.min(w, h) / d);
            int maxDp = (int) (Math.max(w, h) / d);
            return minDp <= 330 && (maxDp - minDp) <= maxDp * 0.15f;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void applyWatchTitleBar(android.app.Activity a) {
        if (a == null || !isWatch(a)) return;
        try {
            View back = a.findViewById(R.id.btn_back);
            if (back == null) return;
            android.view.ViewParent vp = back.getParent();
            if (!(vp instanceof LinearLayout)) return;
            LinearLayout bar = (LinearLayout) vp;
            if (bar.getOrientation() != LinearLayout.HORIZONTAL) return;

            TextView title = null;
            View byId = a.findViewById(R.id.title_text);
            if (!(byId instanceof TextView)) byId = a.findViewById(R.id.art_title);
            if (byId instanceof TextView) title = (TextView) byId;
            if (title == null) {
                for (int i = 0; i < bar.getChildCount(); i++) {
                    View c = bar.getChildAt(i);
                    if (c instanceof TextView && !(c instanceof android.widget.EditText)) {
                        title = (TextView) c;
                        break;
                    }
                }
            }
            if (title == null || title == back) return;

            android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
            float d = dm.density;
            int circle = Math.min(dm.widthPixels, dm.heightPixels);

            try {
                float scaled = dm.scaledDensity;
                float curSp = scaled > 0 ? title.getTextSize() / scaled : 18f;
                if (curSp > 12f) {
                    title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                            Math.max(12f, curSp * 0.9f));
                }
            } catch (Throwable ignored) {
            }

            int ti = bar.indexOfChild(title);
            boolean hasRight = false;
            for (int i = ti + 1; i < bar.getChildCount(); i++) {
                View c = bar.getChildAt(i);
                if (c != null && c.getVisibility() == View.VISIBLE) {
                    hasRight = true;
                    break;
                }
            }

            int topPad = (int) Math.max(6 * d, circle * 0.05f);
            int sidePad = (int) (circle * 0.12f);
            android.view.ViewGroup.LayoutParams rawLp = bar.getLayoutParams();
            if (rawLp != null && rawLp.height > 0) {
                rawLp.height = rawLp.height + topPad;
                bar.setLayoutParams(rawLp);
            }
            if (!hasRight) {

                bar.setGravity(android.view.Gravity.CENTER);
                bar.setPadding(0, bar.getPaddingTop() + topPad, 0, bar.getPaddingBottom());
                if (title.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                    LinearLayout.LayoutParams tlp =
                            (LinearLayout.LayoutParams) title.getLayoutParams();
                    tlp.width = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
                    tlp.weight = 0f;
                    title.setLayoutParams(tlp);
                }
                try {
                    title.setSingleLine(true);
                    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    title.setMaxWidth((int) (circle * 0.42f));
                } catch (Throwable ignored) {
                }
                title.setGravity(android.view.Gravity.CENTER_VERTICAL);
            } else {

                bar.setPadding(sidePad, bar.getPaddingTop() + topPad, sidePad, bar.getPaddingBottom());
                if (title.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                    LinearLayout.LayoutParams tlp =
                            (LinearLayout.LayoutParams) title.getLayoutParams();
                    tlp.width = 0;
                    tlp.weight = 1f;
                    title.setLayoutParams(tlp);
                }
                title.setGravity(android.view.Gravity.CENTER);
            }
        } catch (Throwable ignored) {
        }
    }

    public static int chordWidth(int screenW, int screenH, float y) {
        float r = Math.min(screenW, screenH) / 2f;
        float dy = y - screenH / 2f;
        float v = r * r - dy * dy;
        if (v <= 0f) return 0;
        return (int) (2f * (float) Math.sqrt(v));
    }

    public static float maxYForWidth(int screenW, int screenH, float need) {
        float r = Math.min(screenW, screenH) / 2f;
        float cy = screenH / 2f;
        float half = need / 2f;
        if (half >= r) return cy;
        float dy = (float) Math.sqrt(r * r - half * half);
        return cy + dy;
    }

    public static float minYForWidth(int screenW, int screenH, float need) {
        float r = Math.min(screenW, screenH) / 2f;
        float cy = screenH / 2f;
        float half = need / 2f;
        if (half >= r) return cy;
        float dy = (float) Math.sqrt(r * r - half * half);
        return cy - dy;
    }

    public static void setHeight(View v, int height) {
        if (v == null) return;
        try {
            android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp == null) return;
            lp.height = height;
            v.setLayoutParams(lp);
        } catch (Throwable ignored) {
        }
    }

    public static int topBarY(Activity a) {
        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        return (int) (dm.heightPixels * 0.10f);
    }

    public static int topBarInset(Activity a) {
        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        int chord = chordWidth(dm.widthPixels, dm.heightPixels, topBarY(a));
        int inset = (dm.widthPixels - chord) / 2;
        return Math.max(0, inset);
    }

    public static void applyRoundTopBar(Activity a) {
        if (!isRound(a)) return;
        try {
            View back = a.findViewById(R.id.btn_back);
            if (back == null) return;
            ViewGroup parent = (ViewGroup) back.getParent();
            if (parent == null) return;
            int inset = topBarInset(a);
            int top = topBarY(a);
            if (parent instanceof LinearLayout
                    && ((LinearLayout) parent).getOrientation() == LinearLayout.HORIZONTAL) {
                setMargins(parent, 0, top, 0, 0);
                parent.setPadding(inset, parent.getPaddingTop(), inset, parent.getPaddingBottom());
            } else {
                setMargins(back, inset, top, 0, 0);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void setMargins(View v, int l, int t, int r, int b) {
        if (v == null) return;
        try {
            android.view.ViewGroup.MarginLayoutParams lp =
                    (android.view.ViewGroup.MarginLayoutParams) v.getLayoutParams();
            if (lp == null) return;
            lp.leftMargin = l;
            lp.topMargin = t;
            lp.rightMargin = r;
            lp.bottomMargin = b;
            v.setLayoutParams(lp);
        } catch (Throwable ignored) {
        }
    }

    public static void setSize(View v, int size) {
        if (v == null) return;
        try {
            android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp == null) return;
            lp.width = size;
            lp.height = size;
            v.setLayoutParams(lp);
        } catch (Throwable ignored) {
        }
    }
}
