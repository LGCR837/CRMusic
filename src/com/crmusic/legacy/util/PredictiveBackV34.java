package com.crmusic.legacy.util;

import android.app.Activity;
import android.graphics.Outline;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.OvershootInterpolator;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedDispatcher;

final class PredictiveBackV34 {

    private static final float MAX_SHIFT_RATIO = 0.10f;

    private static final float MAX_SHRINK = 0.04f;

    private static final float MAX_CORNER_DP = 24f;

    static void attach(final Activity activity, final PredictiveBack.Action action,
                       final boolean animate, final int animViewId) {
        activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                new OnBackAnimationCallback() {

                    private View content;
                    private int width;
                    private boolean fromLeft = true;
                    private final float[] radius = new float[1];

                    private final ViewOutlineProvider outline = new ViewOutlineProvider() {
                        @Override
                        public void getOutline(View v, Outline o) {
                            o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius[0]);
                        }
                    };

                    private View content() {
                        if (content == null) {
                            content = activity.findViewById(animViewId);
                        }
                        return content;
                    }

                    @Override
                    public void onBackStarted(BackEvent event) {
                        View v = content();
                        if (v == null) return;
                        width = v.getWidth();
                        v.animate().cancel();
                        v.setTranslationX(0f);
                        v.setScaleX(1f);
                        v.setScaleY(1f);
                        if (animate) {
                            v.setOutlineProvider(outline);
                            v.setClipToOutline(true);
                        }
                    }

                    @Override
                    public void onBackProgressed(BackEvent event) {
                        if (!animate) return;
                        View v = content();
                        if (v == null || width <= 0) return;

                        float progress = event.getProgress();
                        fromLeft = event.getSwipeEdge() == BackEvent.EDGE_LEFT;

                        v.setPivotX(fromLeft ? 0f : v.getWidth());
                        v.setPivotY(v.getHeight() / 2f);

                        float shift = progress * width * MAX_SHIFT_RATIO;
                        v.setTranslationX(fromLeft ? shift : -shift);

                        float scale = 1f - MAX_SHRINK * progress;
                        v.setScaleX(scale);
                        v.setScaleY(scale);

                        radius[0] = progress * MAX_CORNER_DP
                                * v.getResources().getDisplayMetrics().density;
                        v.invalidateOutline();
                    }

                    @Override
                    public void onBackCancelled() {
                        if (animate) reset();
                    }

                    @Override
                    public void onBackInvoked() {
                        boolean consumed;
                        try {
                            consumed = action.onBack();
                        } catch (Throwable t) {
                            consumed = false;
                        }
                        PredictiveBack.finishIfNeeded(activity, action, consumed);

                        if (consumed && animate) reset();
                    }

                    private void reset() {
                        final View v = content();
                        if (v == null) return;
                        radius[0] = 0f;
                        v.invalidateOutline();
                        v.animate()
                                .translationX(0f)
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(280)
                                .setInterpolator(new OvershootInterpolator(1.1f))
                                .withEndAction(new Runnable() {
                                    @Override
                                    public void run() {
                                        v.setClipToOutline(false);
                                    }
                                })
                                .start();
                    }
                });
    }

    private PredictiveBackV34() {
    }
}
