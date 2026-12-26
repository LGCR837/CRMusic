package com.crmusic.legacy.util;

import android.app.Activity;
import android.content.Intent;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.crmusic.legacy.R;
import com.crmusic.legacy.SettingsActivity;

public final class ShellTabs {

    private ShellTabs() { }

    public static void init(final Activity a) {
        bindRow(a, R.id.row_settings, new Runnable() {
            @Override
            public void run() {
                a.startActivity(new Intent(a, SettingsActivity.class));
            }
        });
        bindRow(a, R.id.row_about, new Runnable() {
            @Override
            public void run() {
                a.startActivity(new Intent(a, com.crmusic.legacy.AboutActivity.class));
            }
        });

        tintRowIcons(a);

        TextView ver = (TextView) a.findViewById(R.id.about_version);
        if (ver != null) ver.setVisibility(View.GONE);
    }

    private static void tintRowIcons(Activity a) {
        int tint = ThemeColors.get(a, R.attr.textSecondary);
        int[] ids = {
                R.id.icon_history, R.id.icon_favorites, R.id.icon_playlists,
                R.id.icon_downloads, R.id.icon_roam,
                R.id.icon_settings, R.id.icon_about, R.id.icon_quit,
        };
        for (int i = 0; i < ids.length; i++) {
            ImageView iv = (ImageView) a.findViewById(ids[i]);
            if (iv == null) continue;
            Drawable d = iv.getDrawable();
            if (d == null) continue;
            d.mutate();
            d.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
        }
    }

    private static void bindRow(Activity a, int id, final Runnable action) {
        View v = a.findViewById(id);
        if (v == null) return;
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) { action.run(); }
        });
    }
}
