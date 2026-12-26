package com.crmusic.legacy.util;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.util.StateSet;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ScrollView;

import com.crmusic.legacy.R;

import java.lang.reflect.Method;
import java.util.WeakHashMap;

public final class FocusUtil {

    private static final WeakHashMap<View, Boolean> DONE = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Boolean> CUSTOM_KEY = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Drawable> WRAPPER = new WeakHashMap<View, Drawable>();
    private static final int[] FOCUSED_STATE = new int[]{ android.R.attr.state_focused };

    private FocusUtil() { }

    public static boolean isTelevision(Context c) {
        if (c == null) return false;
        try {
            int ui = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK;
            return ui == Configuration.UI_MODE_TYPE_TELEVISION;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isKeyDevice(Context c) {
        if (c == null) return false;
        try {
            if (isTelevision(c)) return true;
            PackageManager pm = c.getPackageManager();
            return pm != null && !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void reapply(View v, Context ctx) {
        if (v == null || ctx == null) return;
        try {
            if (!isKeyDevice(ctx) && !KeyMode.isKeyActive()) return;
            Drawable cur = getBackgroundCompat(v);
            if (DONE.containsKey(v) && cur == WRAPPER.get(v)) return;
            DONE.remove(v);
            WRAPPER.remove(v);
            boolean keyDevice = isKeyDevice(ctx) || KeyMode.isKeyActive();
            if (!(v instanceof EditText) || keyDevice) {
                enhance(v, ctx, ThemeColors.get(ctx, R.attr.accent, 0xFF7C8CFF));
            }
        } catch (Throwable ignored) {
        }
    }

    public static void setListKeyListener(ListView lv, View.OnKeyListener l) {
        if (lv == null || l == null) return;
        lv.setOnKeyListener(l);
        CUSTOM_KEY.put(lv, Boolean.TRUE);
    }

    public static void applyToActivity(Activity a) {
        if (a == null) return;
        try {
            Window w = a.getWindow();
            if (w == null) return;
            View root = w.getDecorView();
            if (root == null) return;
            boolean keyDevice = isKeyDevice(a) || KeyMode.isKeyActive();
            if (!keyDevice) return;
            int accent = ThemeColors.get(a, R.attr.accent, 0xFF7C8CFF);
            walk(a, root, accent, keyDevice);
        } catch (Throwable ignored) {
        }
    }

    public static void applyToDialog(Dialog d, Context ctx) {
        if (d == null || ctx == null) return;
        try {
            Window w = d.getWindow();
            if (w == null) return;
            View root = w.getDecorView();
            if (root == null) return;
            boolean keyDevice = isKeyDevice(ctx) || KeyMode.isKeyActive();
            if (!keyDevice) return;
            int accent = ThemeColors.get(ctx, R.attr.accent, 0xFF7C8CFF);
            walk(ctx, root, accent, keyDevice);
        } catch (Throwable ignored) {
        }
    }

    private static void walk(Context ctx, View v, int accent, boolean keyDevice) {
        if (v == null) return;
        if (v instanceof AbsListView) {
            applyList((AbsListView) v, accent);
        }
        if ((isInteractive(v) || (((v instanceof android.widget.TextView)
                || (v instanceof android.widget.ImageView)) && v.isFocusable()))
                && !(v instanceof AdapterView) && !(v instanceof ScrollView)) {
            if (!(v instanceof EditText) || keyDevice) {
                enhance(v, ctx, accent);
            } else {

                try { v.setFocusable(true); } catch (Throwable ignored) {}
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                walk(ctx, vg.getChildAt(i), accent, keyDevice);
            }
        }
    }

    private static boolean isInteractive(View v) {
        try {
            return v.isClickable() || v.isLongClickable();
        } catch (Throwable t) {
            return false;
        }
    }

    private static void applyList(final AbsListView lv, final int accent) {
        try {
            GradientDrawable sel = new GradientDrawable();
            sel.setShape(GradientDrawable.RECTANGLE);
            sel.setColor(withAlpha(accent, 0x55));
            lv.setSelector(sel);
            lv.setDrawSelectorOnTop(true);
            lv.setFocusable(true);
            lv.setFocusableInTouchMode(false);
        } catch (Throwable ignored) {
        }

        try {
            lv.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, View child) {
                    if (child != null && !DONE.containsKey(child)) {
                        walk(child.getContext(), child, accent, true);
                    }
                }

                @Override
                public void onChildViewRemoved(View parent, View child) {
                }
            });
        } catch (Throwable ignored) {
        }

        if (CUSTOM_KEY.containsKey(lv)) return;
        try {
            lv.setOnKeyListener(new View.OnKeyListener() {
                @Override
                public boolean onKey(View v, int keyCode, KeyEvent event) {
                    if (event == null || event.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (keyCode != KeyEvent.KEYCODE_DPAD_UP && keyCode != KeyEvent.KEYCODE_DPAD_DOWN) {
                        return false;
                    }
                    try {
                        if (!(v instanceof ListView)) return false;
                        ListView list = (ListView) v;
                        int count = list.getCount();
                        if (count <= 0) {
                            View next = list.focusSearch(keyCode == KeyEvent.KEYCODE_DPAD_UP
                                    ? View.FOCUS_UP : View.FOCUS_DOWN);
                            if (next != null && next != list) {
                                next.requestFocus();
                                return true;
                            }
                            return false;
                        }
                        int pos = list.getSelectedItemPosition();
                        int headers = list.getHeaderViewsCount();
                        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                            if (pos >= 0 && pos <= headers) {
                                View next = list.focusSearch(View.FOCUS_UP);
                                if (next != null && next != list) {
                                    next.requestFocus();
                                    return true;
                                }
                            }
                        } else {
                            int last = count - 1;
                            if (pos >= last) {

                                View child = list.getChildAt(list.getChildCount() - 1);
                                if (child != null && child.isShown() && isInteractive(child)) {
                                    View t = findFocusableChild(child);
                                    if (t != null) {
                                        t.requestFocus();
                                        return true;
                                    }
                                }
                                View next = list.focusSearch(View.FOCUS_DOWN);
                                if (next != null && next != list) {
                                    next.requestFocus();
                                    return true;
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    return false;
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static View findFocusableChild(View root) {
        if (root == null) return null;
        if (root.isFocusable() && root.isShown() && root.isEnabled()) return root;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View r = findFocusableChild(vg.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    private static void enhance(View v, Context ctx, int accent) {
        if (v == null || DONE.containsKey(v)) return;
        try {
            v.setFocusable(true);
            v.setFocusableInTouchMode(false);
        } catch (Throwable ignored) {
            return;
        }
        try {
            Drawable orig = getBackgroundCompat(v);
            Drawable focusOverlay = makeFocusDrawable(ctx, accent, v instanceof EditText ? 12 : 8);
            StateListDrawable sld = new StateListDrawable();
            Drawable focusedOrig = cloneDrawable(orig);
            LayerDrawable focusedLayer;
            if (focusedOrig != null) {
                focusedLayer = new LayerDrawable(new Drawable[]{ focusedOrig, focusOverlay });
            } else {
                focusedLayer = new LayerDrawable(new Drawable[]{ focusOverlay });
            }
            sld.addState(FOCUSED_STATE, focusedLayer);
            Drawable fallback = orig;
            if (fallback == null) {
                GradientDrawable transparent = new GradientDrawable();
                transparent.setColor(Color.TRANSPARENT);
                fallback = transparent;
            }
            sld.addState(StateSet.WILD_CARD, fallback);
            int pl = v.getPaddingLeft(), pt = v.getPaddingTop();
            int pr = v.getPaddingRight(), pb = v.getPaddingBottom();
            v.setBackgroundDrawable(sld);
            v.setPadding(pl, pt, pr, pb);
            DONE.put(v, Boolean.TRUE);
            WRAPPER.put(v, sld);
        } catch (Throwable ignored) {
        }
    }

    private static Drawable cloneDrawable(Drawable d) {
        if (d == null) return null;
        try {
            Drawable.ConstantState cs = d.getConstantState();
            if (cs == null) return d;
            return cs.newDrawable();
        } catch (Throwable t) {
            return d;
        }
    }

    @SuppressWarnings("deprecation")
    private static Drawable getBackgroundCompat(View v) {
        if (Build.VERSION.SDK_INT >= 16) {
            try {
                return v.getBackground();
            } catch (Throwable ignored) {
            }
        }
        try {
            Method m = View.class.getMethod("getBackground");
            Object o = m.invoke(v);
            return o instanceof Drawable ? (Drawable) o : null;
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field f = View.class.getDeclaredField("mBackground");
            f.setAccessible(true);
            Object o = f.get(v);
            return o instanceof Drawable ? (Drawable) o : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Drawable makeFocusDrawable(Context ctx, int accent, int radiusDp) {
        float d = 1f;
        try {
            d = ctx.getResources().getDisplayMetrics().density;
        } catch (Throwable ignored) {
        }
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(radiusDp * d);
        g.setColor(withAlpha(accent, 0x30));
        int stroke = Math.max(2, Math.round(2.5f * d));
        g.setStroke(stroke, accent);
        return g;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    public static boolean ensureFocus(Activity a) {
        if (a == null || a.isFinishing()) return false;
        try {
            View cur = a.getCurrentFocus();
            if (cur != null && cur.isFocusable() && cur.isShown()
                    && cur.getId() != R.id.btn_back) return true;
            View root = a.findViewById(android.R.id.content);
            if (root == null) return false;
            return focusFirst(root);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean focusFirst(View root) {
        if (root == null) return false;
        View target = findFirstList(root);
        if (target == null) target = findFirstClickable(root);
        if (target == null) return false;
        try {
            return target.requestFocus();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static View findFirstList(View root) {
        if (root == null || !root.isShown()) return null;
        if (root instanceof ListView && root.getVisibility() == View.VISIBLE && root.isFocusable()) return root;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View r = findFirstList(vg.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    private static View findFirstClickable(View root) {
        if (root == null || root.getVisibility() != View.VISIBLE || !root.isShown()) return null;
        if (root.isFocusable() && root.isEnabled() && root.getId() != R.id.btn_back
                && isInteractive(root) && !(root instanceof AdapterView)
                && !(root instanceof ScrollView)) {
            return root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View r = findFirstClickable(vg.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }
}
