package com.crmusic.legacy.util;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.drawable.TransitionDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ProgressBar;

import com.crmusic.legacy.R;

public final class ThemeDrawables {

    static final int KIND_CARD = 1;
    static final int KIND_SEARCH_BAR = 2;
    static final int KIND_BUTTON_ACCENT = 3;
    static final int KIND_MENU_ENTRY = 4;
    static final int KIND_PLAYER_BTN_TRANS = 5;
    static final int KIND_PROGRESS = 6;
    static final int KIND_PROGRESS_TRACK = 7;
    static final int KIND_COVER = 8;
    static final int KIND_LYRICS_TOP = 9;
    static final int KIND_LYRICS_BOTTOM = 10;

    static final int KIND_LIST_ITEM = 12;

    private static volatile int sProgressAccent = 0;
    static final int KIND_BACK_TRANS = 11;
    static final int KIND_MINI_PLAYER = 13;

    private static final int[] PRESSED = { android.R.attr.state_pressed };

    private static final int[] FOCUSED = { android.R.attr.state_focused };
    private static final int[] EMPTY = new int[0];

    private static final int SECONDARY_LIGHT = 0xFFFFCCBB;

    static final int SECONDARY_DARK = 0xFF6E5F9E;

    private static final int SECONDARY_BW_LIGHT = 0xFFB4B4B4;
    private static final int SECONDARY_BW_DARK = 0xFF3A3A3A;

    private static int progressSecondary(Context c) {
        return ThemeManager.isDarkMode(c) ? SECONDARY_BW_DARK : SECONDARY_BW_LIGHT;
    }

    private ThemeDrawables() { }

    public static void watch(final Activity activity) {
        if (activity == null) return;
        try {
            final View decor = activity.getWindow().getDecorView();
            decor.getViewTreeObserver().addOnGlobalLayoutListener(
                    new ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            applyTree(decor);
                        }
                    });
            applyTree(decor);
        } catch (Throwable t) {

        }

        TouchTarget.expandBackButton(activity);
    }

    public static void applyTree(View view) {
        if (view == null) return;
        applyOne(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int n = group.getChildCount();
            for (int i = 0; i < n; i++) {
                applyTree(group.getChildAt(i));
            }
        }
    }

    private static void applyOne(View view) {
        try {

            if (view instanceof ProgressBar) {
                int kind = kindOf(((ProgressBar) view).getProgressDrawable());
                if (kind != 0) {
                    ((ProgressBar) view).setProgressDrawable(build(view.getContext(), kind));
                }
            }

            int kind = kindOf(view.getBackground());
            if (kind != 0) {

                int pl = view.getPaddingLeft(), pt = view.getPaddingTop();
                int pr = view.getPaddingRight(), pb = view.getPaddingBottom();
                view.setBackgroundDrawable(build(view.getContext(), kind));
                view.setPadding(pl, pt, pr, pb);
            }
        } catch (Throwable t) {
        }
    }

    static int kindOf(Drawable d) {
        if (!(d instanceof LayerDrawable)) return 0;
        LayerDrawable ld = (LayerDrawable) d;
        if (ld.getNumberOfLayers() < 1) return 0;
        int id = ld.getId(0);
        if (id == R.id.ph_card) return KIND_CARD;
        if (id == R.id.ph_list_item) return KIND_LIST_ITEM;
        if (id == R.id.ph_search_bar) return KIND_SEARCH_BAR;
        if (id == R.id.ph_button_accent) return KIND_BUTTON_ACCENT;
        if (id == R.id.ph_menu_entry) return KIND_MENU_ENTRY;
        if (id == R.id.ph_player_button_transition) return KIND_PLAYER_BTN_TRANS;
        if (id == R.id.ph_progress) return KIND_PROGRESS;
        if (id == R.id.ph_progress_track) return KIND_PROGRESS_TRACK;
        if (id == R.id.ph_cover_placeholder) return KIND_COVER;
        if (id == R.id.ph_lyrics_fade_top) return KIND_LYRICS_TOP;
        if (id == R.id.ph_lyrics_fade_bottom) return KIND_LYRICS_BOTTOM;
        if (id == R.id.ph_back_button_transition) return KIND_BACK_TRANS;
        if (id == R.id.ph_mini_player) return KIND_MINI_PLAYER;
        return 0;
    }

    public static Drawable build(Context c, int kind) {
        switch (kind) {
            case KIND_CARD: return card(c);
            case KIND_LIST_ITEM: return listItem(c);
            case KIND_SEARCH_BAR: return searchBar(c);
            case KIND_BUTTON_ACCENT: return buttonAccent(c);
            case KIND_MENU_ENTRY: return menuEntry(c);
            case KIND_PLAYER_BTN_TRANS: return playerBtnTrans(c);
            case KIND_PROGRESS: return progress(c);
            case KIND_PROGRESS_TRACK: return progressTrack(c);
            case KIND_COVER: return cover(c);
            case KIND_LYRICS_TOP: return lyricsFade(c, true);
            case KIND_LYRICS_BOTTOM: return lyricsFade(c, false);
            case KIND_BACK_TRANS: return backTrans(c);
            case KIND_MINI_PLAYER: return miniPlayer(c);
            default: return null;
        }
    }

    private static Drawable card(Context c) {
        Drawable normal;
        if (useRipple()) {
            normal = Ripple.wrap(rect(color(c, R.attr.pageBg)), color(c, R.attr.ripple));
        } else {
            StateListDrawable inner = new StateListDrawable();
            inner.addState(PRESSED, rect(color(c, R.attr.pressed)));
            inner.addState(EMPTY, rect(color(c, R.attr.pageBg)));
            normal = inner;
        }

        StateListDrawable sld = new StateListDrawable();
        sld.addState(FOCUSED, rect(color(c, R.attr.hoverBg)));
        sld.addState(EMPTY, normal);
        return sld;
    }

    private static Drawable listItem(Context c) {
        Drawable normal;

        int base = color(c, R.attr.pageBg);
        if (useRipple()) {
            normal = Ripple.wrap(rect(base), color(c, R.attr.ripple));
        } else {
            StateListDrawable inner = new StateListDrawable();
            inner.addState(PRESSED, rect(color(c, R.attr.pressed)));
            inner.addState(EMPTY, rect(base));
            normal = inner;
        }
        StateListDrawable sld = new StateListDrawable();
        sld.addState(FOCUSED, rect(color(c, R.attr.hoverBg)));
        sld.addState(EMPTY, normal);
        return sld;
    }

    public static Drawable transparentListItem(Context c) {
        int rippleColor = color(c, R.attr.ripple);
        if (useRipple()) {
            return Ripple.wrap(rect(android.graphics.Color.TRANSPARENT), rippleColor, rect(0xFF000000));
        }
        StateListDrawable inner = new StateListDrawable();
        inner.addState(PRESSED, rect(color(c, R.attr.pressed)));
        inner.addState(EMPTY, rect(android.graphics.Color.TRANSPARENT));
        StateListDrawable sld = new StateListDrawable();
        sld.addState(FOCUSED, rect(color(c, R.attr.hoverBg)));
        sld.addState(EMPTY, inner);
        return sld;
    }

    private static Drawable searchBar(Context c) {
        return rounded(color(c, R.attr.inputBg), dp(c, 24));
    }

    private static Drawable buttonAccent(Context c) {
        if (useRipple()) {
            return Ripple.wrap(rounded(color(c, R.attr.accent), dp(c, 24)), color(c, R.attr.ripple));
        }
        StateListDrawable sld = new StateListDrawable();
        sld.addState(PRESSED, rounded(color(c, R.attr.accentPressed), dp(c, 24)));
        sld.addState(EMPTY, rounded(color(c, R.attr.accent), dp(c, 24)));
        return sld;
    }

    private static Drawable menuEntry(Context c) {
        Drawable normal;
        if (useRipple()) {
            normal = Ripple.wrap(rounded(color(c, R.attr.controlBg), dp(c, 24)), color(c, R.attr.ripple));
        } else {
            StateListDrawable inner = new StateListDrawable();
            inner.addState(PRESSED, rounded(color(c, R.attr.pressed), dp(c, 24)));
            inner.addState(EMPTY, rounded(color(c, R.attr.controlBg), dp(c, 24)));
            normal = inner;
        }
        StateListDrawable sld = new StateListDrawable();
        sld.addState(FOCUSED, rounded(color(c, R.attr.hoverBg), dp(c, 24)));
        sld.addState(EMPTY, normal);
        return sld;
    }

    private static Drawable playerBtnTrans(Context c) {

        int size = c.getResources().getDimensionPixelSize(R.dimen.play_button_size);
        GradientDrawable base = oval(color(c, R.attr.controlBg));
        base.setSize(size, size);
        GradientDrawable pressed = oval(color(c, R.attr.pressed));
        pressed.setSize(size, size);
        return new TransitionDrawable(new Drawable[] { base, pressed });
    }

    private static Drawable progress(Context c) {
        int secondary = progressSecondary(c);
        LayerDrawable ld = new LayerDrawable(new Drawable[] {
                rounded(color(c, R.attr.divider), dp(c, 2)),
                clip(rounded(secondary, dp(c, 2))),
                clip(rounded(color(c, R.attr.accent), dp(c, 2)))
        });
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.secondaryProgress);
        ld.setId(2, android.R.id.progress);
        return ld;
    }

private static Drawable progressTrack(Context c) {
int base = color(c, R.attr.ripple) & 0x00FFFFFF;
        int accent = sProgressAccent & 0x00FFFFFF;
        if (accent != 0) {

            boolean dark = ThemeManager.isDarkMode(c);
            float[] hsv = new float[3];
            Color.colorToHSV(accent, hsv);
            float s = hsv[1], v = hsv[2];
            float dimV, litV;
            if (dark) {
                dimV = v * 0.50f;
                litV = v * 0.50f + 0.50f;
            } else {

                dimV = v * 0.28f + 0.47f;
                litV = v * 0.25f + 0.70f;
            }
            float[] dim = {hsv[0], s * 0.90f, dimV};
            float[] lit = {hsv[0], Math.min(1f, s * (dark ? 1.25f : 0.85f)), litV};
            base = Color.HSVToColor(dim) & 0x00FFFFFF;
            int litRgb = Color.HSVToColor(lit);
            LayerDrawable ld = new LayerDrawable(new Drawable[] {
                    rounded(0x50000000 | base, dp(c, 2)),
                    clip(rounded(0x80000000 | (litRgb & 0x00FFFFFF), dp(c, 2))),
                    clip(rounded(0xFF000000 | litRgb, dp(c, 2)))
            });
            ld.setId(0, android.R.id.background);
            ld.setId(1, android.R.id.secondaryProgress);
            ld.setId(2, android.R.id.progress);
            return ld;
        }
        LayerDrawable ld = new LayerDrawable(new Drawable[] {
                rounded(0x30000000 | base, dp(c, 2)),
                clip(rounded(0x60000000 | base, dp(c, 2))),
                clip(rounded(0xFF000000 | base, dp(c, 2)))
        });
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.secondaryProgress);
        ld.setId(2, android.R.id.progress);
        return ld;
    }

    public static void setProgressAccent(int color) {
        sProgressAccent = color;
    }

    public static int getProgressAccent() {
        return sProgressAccent;
    }

    public static void refreshProgressTrack(Activity activity) {
        try {
            android.widget.SeekBar bar = (android.widget.SeekBar) activity.findViewById(R.id.progress_bar);
            if (bar != null) bar.setProgressDrawable(progressTrack(activity));
        } catch (Throwable ignored) {
        }
    }

    private static Drawable miniPlayer(Context c) {
        float radius = dp(c, 28);
        int bg = color(c, R.attr.cardBg);
        int edge = color(c, R.attr.divider);
        int stroke = Math.max(1, (int) dp(c, 1));

        GradientDrawable base = rounded(bg, radius);
        base.setStroke(stroke, edge);

        if (useRipple()) {
            return Ripple.wrap(base, color(c, R.attr.ripple));
        }
        GradientDrawable pressed = rounded(color(c, R.attr.pressed), radius);
        pressed.setStroke(stroke, edge);
        StateListDrawable sld = new StateListDrawable();
        sld.addState(PRESSED, pressed);
        sld.addState(EMPTY, base);
        return sld;
    }

    private static Drawable cover(Context c) {
        return rect(color(c, R.attr.iconPlaceholder));
    }

    private static Drawable lyricsFade(Context c, boolean top) {
        int page = color(c, R.attr.pageBg);
        int transparent = page & 0x00FFFFFF;
        GradientDrawable.Orientation ori = top
                ? GradientDrawable.Orientation.TOP_BOTTOM
                : GradientDrawable.Orientation.BOTTOM_TOP;
        return new GradientDrawable(ori, new int[] { page, transparent });
    }

    private static Drawable backTrans(Context c) {
        int overlay = 0x20000000 | (color(c, R.attr.textPrimary) & 0x00FFFFFF);
        return new TransitionDrawable(new Drawable[] {
                rect(Color.TRANSPARENT),
                rect(overlay)
        });
    }

    private static boolean useRipple() {
        return Sdk.VER >= 21;
    }

    private static int color(Context c, int attr) {
        return ThemeColors.get(c, attr, 0);
    }

    private static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    private static GradientDrawable rect(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        return d;
    }

    private static GradientDrawable rounded(int color, float radius) {
        GradientDrawable d = rect(color);
        d.setCornerRadius(radius);
        return d;
    }

    private static GradientDrawable oval(int color) {
        GradientDrawable d = rect(color);
        d.setShape(GradientDrawable.OVAL);
        return d;
    }

    private static ClipDrawable clip(Drawable inner) {
        return new ClipDrawable(inner, Gravity.LEFT | Gravity.FILL_VERTICAL, ClipDrawable.HORIZONTAL);
    }

    public static Drawable rippleOver(Drawable content, int rippleColor, Drawable mask) {
        if (!useRipple()) return content;
        return Ripple.wrap(content, rippleColor, mask);
    }

    private static final class Ripple {
        static Drawable wrap(Drawable content, int rippleColor) {
            return wrap(content, rippleColor, null);
        }

        static Drawable wrap(Drawable content, int rippleColor, Drawable mask) {
            return new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(rippleColor), content, mask);
        }
    }
}
