package com.crmusic.legacy;

import android.app.Activity;
import android.os.Bundle;

import com.crmusic.legacy.util.PredictiveBack;

public class BaseActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (com.crmusic.legacy.util.Sdk.VER >= 28) {
            com.crmusic.legacy.util.CutoutV28.apply(getWindow());
        }
        PredictiveBack.attach(this, new PredictiveBack.Action() {
            @Override
            public boolean onBack() {
                return onBackAction();
            }
        }, animateBack(), backAnimViewId());
    }

    @Override
    protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);

        if (!(this instanceof MainActivity) && !(this instanceof PlayerActivity)) {
            com.crmusic.legacy.util.UiForm.applyWatchTitleBar(this);
        }

        getWindow().getDecorView().post(new Runnable() {
            @Override
            public void run() {
                com.crmusic.legacy.util.FocusUtil.applyToActivity(BaseActivity.this);
                if (com.crmusic.legacy.util.KeyMode.isKeyUi(BaseActivity.this)
                        && getCurrentFocus() == null) {
                    if (BaseActivity.this instanceof PlayerActivity) {
                        android.view.View cover = findViewById(R.id.cover_image_large);
                        if (cover != null && cover.getVisibility() == android.view.View.VISIBLE && cover.isFocusable()) {
                            cover.requestFocus();
                        }
                    } else if (!(BaseActivity.this instanceof MainActivity)) {
                        com.crmusic.legacy.util.FocusUtil.ensureFocus(BaseActivity.this);
                    }
                }
            }
        });
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (event != null) {
            boolean activated = com.crmusic.legacy.util.KeyMode.noteKeyEvent(event);
            if (activated) {

                com.crmusic.legacy.util.FocusUtil.applyToActivity(this);
            }
            if (event.getAction() == android.view.KeyEvent.ACTION_DOWN
                    && com.crmusic.legacy.util.KeyMode.isKeyUi(this)) {
                if (getCurrentFocus() == null) {
                    com.crmusic.legacy.util.FocusUtil.ensureFocus(this);
                }
                int k = event.getKeyCode();
                if (k == android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                        || k == android.view.KeyEvent.KEYCODE_MEDIA_PLAY
                        || k == android.view.KeyEvent.KEYCODE_MEDIA_PAUSE) {
                    com.crmusic.legacy.player.MusicPlayerService.requestToggle(this);
                    return true;
                }
                if (k == android.view.KeyEvent.KEYCODE_MEDIA_NEXT) {
                    com.crmusic.legacy.player.MusicPlayerService.requestNext(this);
                    return true;
                }
                if (k == android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
                    com.crmusic.legacy.player.MusicPlayerService.requestPrev(this);
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    protected boolean onBackAction() {
        return false;
    }

    @Override
    public boolean dispatchGenericMotionEvent(android.view.MotionEvent ev) {
        if (ev != null && ev.getAction() == android.view.MotionEvent.ACTION_SCROLL
                && com.crmusic.legacy.util.WheelScroll.handle(this, ev)) {
            return true;
        }
        return super.dispatchGenericMotionEvent(ev);
    }

    protected boolean animateBack() {
        return true;
    }

    protected int backAnimViewId() {
        return android.R.id.content;
    }
}
