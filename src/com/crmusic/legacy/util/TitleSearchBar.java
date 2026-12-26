package com.crmusic.legacy.util;

import android.app.Activity;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.crmusic.legacy.R;

public class TitleSearchBar {

    public interface Listener {

        void onQueryChanged(String keyword);
    }

    private static final long HAPTIC_GAP_MS = 80;

    private final Activity activity;
    private final View btnBack;
    private final TextView title;
    private final EditText input;
    private final View btnSearch;
    private final View btnClose;
    private final View iconStatic;
    private final View btnMore;
    private final Listener listener;

    private boolean active;
    private long lastHapticAt;
    private int moreVisibility = View.GONE;

    private TitleSearchBar(Activity activity, View btnBack, TextView title, EditText input,
                           View btnSearch, View btnClose, View iconStatic, View btnMore, Listener listener) {
        this.activity = activity;
        this.btnBack = btnBack;
        this.title = title;
        this.input = input;
        this.btnSearch = btnSearch;
        this.btnClose = btnClose;
        this.iconStatic = iconStatic;
        this.btnMore = btnMore;
        this.listener = listener;
    }

    public static TitleSearchBar install(Activity activity, Listener listener) {
        if (activity == null) return null;
        View bar = activity.findViewById(R.id.title_bar);
        View btnBack = activity.findViewById(R.id.btn_back);
        TextView title = (TextView) activity.findViewById(R.id.title_text);
        EditText input = (EditText) activity.findViewById(R.id.search_input);
        View btnSearch = activity.findViewById(R.id.btn_search);
        View btnClose = activity.findViewById(R.id.btn_search_close);
        View btnMore = activity.findViewById(R.id.btn_more);
        View iconStatic = activity.findViewById(R.id.search_icon_static);
        if (bar == null || btnBack == null || title == null
                || input == null || btnSearch == null || btnClose == null) {
            return null;
        }

        TitleSearchBar s = new TitleSearchBar(activity, btnBack, title, input,
                btnSearch, btnClose, iconStatic, btnMore, listener);
        s.bind();
        return s;
    }

    private void bind() {

        tint(btnSearch);
        tint(btnClose);
        if (iconStatic instanceof ImageView) {
            ((ImageView) iconStatic).setColorFilter(new PorterDuffColorFilter(
                    ThemeColors.get(activity, R.attr.accent), PorterDuff.Mode.SRC_IN));
        }

        btnSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                enter();
            }
        });
        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exit();
            }
        });

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (listener != null) {
                    listener.onQueryChanged(s == null ? "" : s.toString().trim());
                }
                haptic();
            }
        });
    }

    private void tint(View v) {
        if (!(v instanceof ImageButton)) return;
        ((ImageButton) v).setColorFilter(new PorterDuffColorFilter(
                ThemeColors.get(activity, R.attr.accent), PorterDuff.Mode.SRC_IN));
    }

    private void haptic() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastHapticAt < HAPTIC_GAP_MS) return;
        lastHapticAt = now;
        try {
            input.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Throwable ignored) {
        }
    }

    public boolean isActive() {
        return active;
    }

    public void setTitle(CharSequence text) {
        if (title != null) title.setText(text);
    }

    public String getQuery() {
        return input == null ? "" : input.getText().toString().trim();
    }

    public boolean handleBack() {
        if (!active) return false;
        exit();
        return true;
    }

    public void enter() {
        if (active) return;
        active = true;
        btnBack.setVisibility(View.GONE);
        title.setVisibility(View.GONE);
        btnSearch.setVisibility(View.GONE);
        btnClose.setVisibility(View.VISIBLE);
        if (iconStatic != null) iconStatic.setVisibility(View.VISIBLE);
        input.setVisibility(View.VISIBLE);
        if (btnMore != null) {
            moreVisibility = btnMore.getVisibility();
            btnMore.setVisibility(View.GONE);
        }
        input.setText("");
        input.requestFocus();

        input.post(new Runnable() {
            @Override
            public void run() {
                try {
                    InputMethodManager imm = (InputMethodManager)
                            activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public void exit() {
        if (!active) return;
        active = false;
        try {
            InputMethodManager imm = (InputMethodManager)
                    activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }

        input.setText("");
        input.setVisibility(View.GONE);
        btnClose.setVisibility(View.GONE);
        if (iconStatic != null) iconStatic.setVisibility(View.GONE);
        btnSearch.setVisibility(View.VISIBLE);
        title.setVisibility(View.VISIBLE);
        btnBack.setVisibility(View.VISIBLE);
        if (btnMore != null) btnMore.setVisibility(moreVisibility);
    }
}
