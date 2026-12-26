package com.crmusic.legacy.util;

import android.app.Activity;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

final class PredictiveBackV33 {

    static void attach(final Activity activity, final PredictiveBack.Action action) {
        activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                new OnBackInvokedCallback() {
                    @Override
                    public void onBackInvoked() {
                        boolean consumed;
                        try {
                            consumed = action.onBack();
                        } catch (Throwable t) {
                            consumed = false;
                        }
                        PredictiveBack.finishIfNeeded(activity, action, consumed);
                    }
                });
    }

    private PredictiveBackV33() {
    }
}
