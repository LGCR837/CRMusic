package com.crmusic.legacy.util;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.crmusic.legacy.R;

public final class ListStatus {
    private ListStatus() {}

    public static void show(Activity activity, int icon, int text) {
        View status = activity.findViewById(R.id.list_status);
        ((ImageView) status.findViewById(R.id.list_status_icon)).setImageResource(icon);
        ((TextView) status.findViewById(R.id.empty_text)).setText(text);
        status.setVisibility(View.VISIBLE);
    }

    public static void hide(Activity activity) {
        activity.findViewById(R.id.list_status).setVisibility(View.GONE);
    }

    public static void showIn(View container, int icon, int text) {
        if (container == null) return;
        ImageView iv = null;
        TextView tv = null;
        if (container instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) container;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c instanceof ImageView) iv = (ImageView) c;
                else if (c instanceof TextView) tv = (TextView) c;
            }
        }
        if (iv != null) iv.setImageResource(icon);
        if (tv != null) tv.setText(text);
        container.setVisibility(View.VISIBLE);
    }

    public static void hideIn(View container) {
        if (container != null) container.setVisibility(View.GONE);
    }
}
