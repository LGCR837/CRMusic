package com.crmusic.legacy.util;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;

import com.crmusic.legacy.R;

public final class BottomNav {

    public static final int TAB_HOME = 0;
    public static final int TAB_MINE = 1;

    private BottomNav() { }

    public interface OnTabSelected {
        void onTabSelected(int tab);
    }

    public static void bind(final Activity a, int selected, final OnTabSelected callback) {
        TextView home = (TextView) a.findViewById(R.id.nav_home);
        TextView mine = (TextView) a.findViewById(R.id.nav_mine);

        setSelected(a, selected);

        if (home != null) {
            home.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { callback.onTabSelected(TAB_HOME); }
            });
            bindTabKey(a, home, TAB_MINE, callback);
        }
        if (mine != null) {
            mine.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { callback.onTabSelected(TAB_MINE); }
            });
            bindTabKey(a, mine, TAB_HOME, callback);
        }
    }

    private static void bindTabKey(final Activity a, View tab, final int target,
                                   final OnTabSelected callback) {
        tab.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent e) {
                if (e == null || e.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) {
                    return false;
                }
                callback.onTabSelected(target);
                View tv = a.findViewById(target == TAB_HOME ? R.id.nav_home : R.id.nav_mine);
                if (tv != null) tv.requestFocus();
                return true;
            }
        });
    }

    public static void setSelected(Activity a, int selected) {
        style(a, R.id.nav_home, selected == TAB_HOME);
        style(a, R.id.nav_mine, selected == TAB_MINE);
    }

    private static void style(Activity a, int id, boolean selected) {
        try {
            TextView t = (TextView) a.findViewById(id);
            if (t == null) return;
            int color = selected
                    ? ThemeColors.get(a, R.attr.accent, 0xFF22201C)
                    : ThemeColors.get(a, R.attr.textSecondary, 0xFF6E6A62);
            t.setTextColor(color);
            t.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
        } catch (Throwable ignored) {
        }
    }
}
