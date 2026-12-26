package com.crmusic.legacy.util;

import android.app.Activity;
import android.content.Intent;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.crmusic.legacy.PlayerActivity;
import com.crmusic.legacy.R;
import com.crmusic.legacy.player.MusicPlayerService;
import com.crmusic.legacy.widget.MiniGradientDrawable;

public final class MiniPlayerBar {

    private static final int ANIM_MS = 280;

    private final Activity activity;
    private final View card;
    private final ImageView cover;
    private final TextView title;
    private final TextView artist;
    private final ImageView toggle;
    private final MiniGradientDrawable bg;
    private final int cardHeight;
    private int style;
    private int bottomMargin;
    private final AbsListView list;
    private final int listPaddingTop;
    private final int listPaddingBottom;

    private final Handler stateHandler = new Handler();
    private final Handler glowHandler = new Handler();

    private long shownSongId = -1;

    private long toggleLockUntil;
    private boolean hidden;
    private boolean glowRunning;
    private int lastFirst;
    private float glowPhase;
    private long glowLast;

    private final Runnable stateTick = new Runnable() {
        @Override
        public void run() {
            syncState();
            stateHandler.postDelayed(this, 500);
        }
    };

    private final Runnable glowTick = new Runnable() {
        @Override
        public void run() {
            if (!MusicPlayerService.isPlayingNow()) {

                glowLast = android.os.SystemClock.elapsedRealtime();
                glowHandler.postDelayed(this, 200);
                return;
            }
            long now = android.os.SystemClock.elapsedRealtime();
            long dt = now - glowLast;
            glowLast = now;
            if (dt <= 0 || dt > 500) dt = 60;
            glowPhase += MiniGradientDrawable.glowStep(dt);
            if (glowPhase > 1f) glowPhase -= 1f;
            bg.setGlowPhase(glowPhase);
            glowHandler.postDelayed(this, 60);
        }
    };

    private MiniPlayerBar(Activity a, AbsListView list) {
        this.activity = a;
        this.list = list;
        this.cardHeight = (int) a.getResources().getDimension(R.dimen.mini_player_height);
        this.style = MiniBarStyle.get(a);
        this.bottomMargin = (style == MiniBarStyle.TIGHT)
                ? 0 : (int) a.getResources().getDimension(R.dimen.mini_player_margin_page);

        ViewGroup root = (ViewGroup) a.findViewById(android.R.id.content);
        card = LayoutInflater.from(a).inflate(R.layout.view_mini_player, root, false);
        cover = (ImageView) card.findViewById(R.id.mini_player_cover);
        title = (TextView) card.findViewById(R.id.mini_player_title);
        artist = (TextView) card.findViewById(R.id.mini_player_artist);
        toggle = (ImageView) card.findViewById(R.id.mini_player_toggle);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, cardHeight);
        lp.gravity = Gravity.BOTTOM;
        root.addView(card, lp);

        int bgColor = ThemeColors.get(a, R.attr.cardBg);
        int edge = ThemeColors.get(a, R.attr.divider);
        bg = new MiniGradientDrawable(bgColor, edge);
        bg.setThemeColors(bgColor, edge, ThemeManager.isDarkMode(a));
        applyBarStyle();

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPlayer();
            }
        });
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleLockUntil = android.os.SystemClock.elapsedRealtime() + 900;
                setToggleIcon(!isTogglePlaying());
                MusicPlayerService.requestToggle(activity);

            }
        });

        listPaddingTop = list.getPaddingTop();
        listPaddingBottom = list.getPaddingBottom();
        list.setClipToPadding(false);

        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int scrollState) {

            }

            @Override
            public void onScroll(AbsListView view, int firstVisible, int visibleCount, int total) {
                if (!MiniBarStyle.autoHide(style)) return;
                if (firstVisible > lastFirst) {
                    moveOut();
                } else if (firstVisible < lastFirst) {
                    moveIn();
                }
                lastFirst = firstVisible;
            }
        });
    }

    private void applyBarStyle() {
        if (card == null || bg == null) return;
        style = MiniBarStyle.get(activity);
        if (MiniBarStyle.isTop(style)) {
            hidden = false;
            card.setVisibility(View.GONE);
            stopGlow();
            return;
        }
        setClassicLook(false);
        bottomMargin = (style == MiniBarStyle.TIGHT)
                ? 0 : (int) activity.getResources().getDimension(R.dimen.mini_player_margin_page);

        android.view.ViewGroup.LayoutParams raw = card.getLayoutParams();
        if (!(raw instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
        lp.gravity = Gravity.BOTTOM | Gravity.FILL_HORIZONTAL;
        lp.leftMargin = (style == MiniBarStyle.TIGHT) ? 0 : dp(16);
        lp.rightMargin = lp.leftMargin;
        lp.topMargin = 0;
        lp.bottomMargin = bottomMargin;
        card.setLayoutParams(lp);

        bg.setRounded(MiniBarStyle.isRounded(style));
        int pl = card.getPaddingLeft();
        int pt = card.getPaddingTop();
        int pr = card.getPaddingRight();
        int pb = card.getPaddingBottom();
        Drawable cardBg = bg;
        if (Sdk.VER >= 21) {
            float radius = MiniBarStyle.isRounded(style) ? cardHeight / 2f : 0f;
            android.graphics.drawable.GradientDrawable mask =
                    new android.graphics.drawable.GradientDrawable();
            mask.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            mask.setCornerRadius(radius);
            mask.setColor(0xFFFFFFFF);
            bg.setPressFeedbackEnabled(false);
            cardBg = ThemeDrawables.rippleOver(
                    bg, ThemeColors.get(activity, R.attr.ripple), mask);
        }
        card.setBackgroundDrawable(cardBg);
        card.setPadding(pl, pt, pr, pb);
    }

    private void setClassicLook(boolean classic) {
        if (cover != null) {
            android.view.ViewGroup.LayoutParams lp = cover.getLayoutParams();
            if (lp != null) {
                lp.width = classic ? 0 : cardHeight;
                lp.height = classic ? 0 : cardHeight;
                cover.setLayoutParams(lp);
            }
            cover.setVisibility(classic ? View.GONE : View.INVISIBLE);
        }
        if (toggle != null) {
            toggle.setVisibility(classic ? View.GONE : View.VISIBLE);
        }
    }

    public static MiniPlayerBar install(Activity a, AbsListView list) {
        if (a == null || list == null) return null;
        try {
            return new MiniPlayerBar(a, list);
        } catch (Throwable t) {
            return null;
        }
    }

    public void onResume() {
        applyBarStyle();
        syncState();
        if (MusicPlayerService.hasPlayed()) moveIn();
        stateHandler.removeCallbacks(stateTick);
        stateHandler.postDelayed(stateTick, 500);
    }

    public void onPause() {
        stateHandler.removeCallbacks(stateTick);
        stopGlow();
    }

    private void syncState() {
        if (MiniBarStyle.isTop(style)) {
            card.setVisibility(View.GONE);
            stopGlow();
            if (list.getPaddingTop() != listPaddingTop
                    || list.getPaddingBottom() != listPaddingBottom) {
                list.setPadding(list.getPaddingLeft(), listPaddingTop,
                        list.getPaddingRight(), listPaddingBottom);
            }
            return;
        }
        boolean available = MusicPlayerService.hasPlayed();
        int inset = available
                ? Math.max(listPaddingBottom, cardHeight + bottomMargin + dp(12)) : listPaddingBottom;
        if (list.getPaddingTop() != listPaddingTop || list.getPaddingBottom() != inset) {
            list.setPadding(list.getPaddingLeft(), listPaddingTop, list.getPaddingRight(), inset);
        }
        if (!available) {
            card.setVisibility(View.GONE);
            stopGlow();
            shownSongId = -1;
            return;
        }
        card.setVisibility(hidden && Sdk.VER < 16 ? View.GONE : View.VISIBLE);
        title.setText(MusicPlayerService.getCurrentSongName());
        artist.setText(MusicPlayerService.getCurrentSongArtist());
        long id = MusicPlayerService.getCurrentSongId();
        if (id != shownSongId) {
            shownSongId = id;
            loadCover();
        }
        applyToggleIcon(MusicPlayerService.isPlayingNow());
        startGlow();
    }

    private void loadCover() {
        ImageLoader.clearImage(cover);
        bg.setCover(null);
        bg.setPalette(null);
        String url = MusicPlayerService.getCurrentCoverUrl();
        if (url == null || url.length() == 0) return;
        ImageLoader.getInstance(activity).loadImage(url, cover, cardHeight, new Runnable() {
            @Override
            public void run() {
                android.graphics.Bitmap bmp = null;
                try {
                    Drawable d = cover.getDrawable();
                    if (d instanceof android.graphics.drawable.BitmapDrawable) {
                        bmp = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
                    }
                } catch (Throwable ignored) {
                }
                if (bmp == null || bmp.isRecycled()) return;
                if (MiniBarStyle.isDynamicColor(activity)) {
                    bg.setPalette(CoverPalette.extract(bmp));
                } else {
                    bg.setPalette(null);
                }
                bg.setCover(bmp);
            }
        });
    }

    private boolean isTogglePlaying() {
        Object tag = toggle.getTag();
        return tag instanceof Boolean && ((Boolean) tag).booleanValue();
    }

    private void applyToggleIcon(boolean playing) {
        if (android.os.SystemClock.elapsedRealtime() < toggleLockUntil) return;
        if (toggle.getTag() != null && playing == isTogglePlaying()) return;
        setToggleIcon(playing);
    }

    private void setToggleIcon(boolean playing) {
        toggle.setTag(Boolean.valueOf(playing));
        toggle.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        toggle.setColorFilter(ThemeColors.get(activity, R.attr.textPrimary), PorterDuff.Mode.SRC_IN);
    }

    private void openPlayer() {
        if (!MusicPlayerService.hasPlayed()) return;
        Intent i = new Intent(activity, PlayerActivity.class);
        i.putExtra("song_id", MusicPlayerService.getCurrentSongId());
        i.putExtra("song_name", MusicPlayerService.getCurrentSongName());
        i.putExtra("song_artist", MusicPlayerService.getCurrentSongArtist());
        i.putExtra("cover_url", MusicPlayerService.getCurrentCoverUrl());
        i.putExtra("play_url", MusicPlayerService.getCurrentPlayUrl());

        java.util.ArrayList<Long> ids = MusicPlayerService.getSongIds();
        long[] arr = new long[ids == null ? 0 : ids.size()];
        for (int k = 0; k < arr.length; k++) arr[k] = ids.get(k);
        i.putExtra("song_ids", arr);
        i.putStringArrayListExtra("song_names", MusicPlayerService.getSongNames());
        i.putStringArrayListExtra("song_artists", MusicPlayerService.getSongArtists());
        i.putStringArrayListExtra("cover_urls", MusicPlayerService.getCoverUrls());
        i.putStringArrayListExtra("play_urls", MusicPlayerService.getPlayUrls());
        i.putExtra("current_index", MusicPlayerService.getStaticCurrentIndex());

        i.putExtra("auto_play", false);

        i.putExtra("roam", com.crmusic.legacy.util.RoamEngine.isRoaming());
        activity.startActivity(i);
    }

    private void moveOut() {
        if (!MiniBarStyle.autoHide(style)) return;
        if (hidden || card.getVisibility() != View.VISIBLE) return;
        hidden = true;
        stopGlow();
        if (Sdk.VER >= 16) {
            Slide.to(card, cardHeight + bottomMargin, 0f);
        } else {
            card.setVisibility(View.GONE);
        }
    }

    private void moveIn() {
        if (!MiniBarStyle.autoHide(style)) return;
        if (!hidden) return;
        hidden = false;
        if (!MusicPlayerService.hasPlayed()) return;
        card.setVisibility(View.VISIBLE);
        if (Sdk.VER >= 16) Slide.to(card, 0, 1f);
        startGlow();
    }

    private static final class Slide {
        static void to(View v, float y, float alpha) {
            v.animate().translationY(y).alpha(alpha).setDuration(ANIM_MS).start();
        }
    }

    private void startGlow() {
        boolean on = ThemeManager.isAmbientBlobsOn(activity)
                && !MiniBarStyle.isTop(style);
        bg.setGlowEnabled(on);
        if (!on || hidden || !MusicPlayerService.isPlayingNow() || card.getVisibility() != View.VISIBLE) {
            stopGlow();
            return;
        }
        if (!glowRunning) {
            glowRunning = true;
            glowLast = android.os.SystemClock.elapsedRealtime();
            glowHandler.postDelayed(glowTick, 60);
        }
    }

    private void stopGlow() {
        glowRunning = false;
        glowHandler.removeCallbacks(glowTick);
    }

    private int dp(int v) {
        return (int) (v * activity.getResources().getDisplayMetrics().density + 0.5f);
    }
}
