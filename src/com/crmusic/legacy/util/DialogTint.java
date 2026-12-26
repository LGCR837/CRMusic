package com.crmusic.legacy.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckedTextView;
import android.widget.CompoundButton;
import android.widget.ListView;
import android.widget.ProgressBar;

public final class DialogTint {

    private static volatile int sDynamicAccent;

    private DialogTint() {
    }

    public static void setDynamicAccent(int color) {
        sDynamicAccent = color;
    }

    public static int dynamicAccent() {
        return sDynamicAccent;
    }

    public static void applyAuto(Activity activity, AlertDialog dialog) {
        if (dialog == null) return;
        int raw = sDynamicAccent;
        boolean dark = false;
        try {
            dark = activity != null && ThemeManager.isDarkMode(activity);
        } catch (Throwable ignored) {
        }
        if (raw != 0) {
            apply(dialog, raw, true, dark);
            return;
        }
        int color = 0;
        if (activity != null) {
            try {
                color = ThemeColors.get(activity, com.crmusic.legacy.R.attr.accent);
            } catch (Throwable ignored) {
                color = 0;
            }
        }
        apply(dialog, color, false, dark);
    }

    public static void apply(final AlertDialog dialog, final int color) {
        apply(dialog, color, false, false);
    }

    private static void apply(final AlertDialog dialog, final int rawColor,
                              final boolean dynamic, final boolean dark) {
        if (dialog == null || rawColor == 0) return;
        final int color = dynamic ? vivid(rawColor, dark) : rawColor;

        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                tintNow(dialog, color, dynamic, dark);
            }
        });
        if (dialog.isShowing()) {
            tintNow(dialog, color, dynamic, dark);
        }
    }

    private static void tintNow(AlertDialog dialog, int color, boolean dynamic, boolean dark) {
        int[] ids = {
                DialogInterface.BUTTON_POSITIVE,
                DialogInterface.BUTTON_NEGATIVE,
                DialogInterface.BUTTON_NEUTRAL
        };
        for (int i = 0; i < ids.length; i++) {
            try {
                Button b = dialog.getButton(ids[i]);
                if (b != null) b.setTextColor(color);
            } catch (Throwable ignored) {
            }
        }
        try {
            ListView lv = dialog.getListView();
            if (lv != null) {
                for (int i = 0; i < lv.getChildCount(); i++) {
                    tintRow(lv.getChildAt(i), color);
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            Window w = dialog.getWindow();
            if (w != null) {
                if (dynamic) tintProgress(w.getDecorView(), color);
                tintBackground(w, color, dark, dynamic);
            }
        } catch (Throwable ignored) {
        }
    }

    private static int vivid(int raw, boolean dark) {
        try {
            float[] hsv = new float[3];
            Color.colorToHSV(raw, hsv);
            if (dark) {
                hsv[1] = clamp(hsv[1] * 1.15f + 0.05f, 0.35f, 0.92f);
                hsv[2] = clamp(hsv[2] * 1.05f + 0.08f, 0.72f, 0.98f);
            } else {
                hsv[1] = clamp(hsv[1] * 1.20f + 0.06f, 0.40f, 0.95f);
                hsv[2] = clamp(hsv[2] * 0.82f, 0.52f, 0.78f);
            }
            return Color.HSVToColor(hsv);
        } catch (Throwable t) {
            return raw;
        }
    }

    private static float clamp(float v, float min, float max) {
        return v < min ? min : (v > max ? max : v);
    }

    private static void tintProgress(View root, int color) {
        if (root == null) return;
        if (root instanceof ProgressBar) {
            if (Sdk.VER >= 21) {
                try {
                    ColorStateList cs = ColorStateList.valueOf(color);
                    ((ProgressBar) root).setProgressTintList(cs);
                    if (root instanceof android.widget.SeekBar) {
                        ((android.widget.SeekBar) root).setThumbTintList(cs);
                    }
                } catch (Throwable ignored) {
                }
            }
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) tintProgress(g.getChildAt(i), color);
        }
    }

    private static void tintBackground(Window w, int color, boolean dark, boolean dynamic) {
        try {
            Drawable bg = w.getDecorView().getBackground();
            if (bg == null) return;
            int alpha;
            if (dynamic) {
                alpha = dark ? 0x3A : 0x2E;
            } else {
                alpha = dark ? 0x1F : 0x14;
            }
            int tint = (color & 0x00FFFFFF) | (alpha << 24);
            bg.mutate().setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_ATOP));
        } catch (Throwable ignored) {
        }
    }

    private static void tintRow(View v, int color) {
        if (v == null) return;
        if (v instanceof CompoundButton) {
            if (Sdk.VER >= 21) {
                try {
                    ((CompoundButton) v).setButtonTintList(ColorStateList.valueOf(color));
                } catch (Throwable ignored) {
                }
            }
        } else if (v instanceof CheckedTextView) {
            if (Sdk.VER >= 23) {
                try {
                    ((CheckedTextView) v).setCheckMarkTintList(ColorStateList.valueOf(color));
                } catch (Throwable ignored) {
                }
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) tintRow(g.getChildAt(i), color);
        }
    }
}
