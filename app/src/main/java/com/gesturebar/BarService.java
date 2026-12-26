package com.gesturebar;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;

public class BarService extends AccessibilityService implements SharedPreferences.OnSharedPreferenceChangeListener {
    static final String[] SIDES = {"L", "R"};
    private final View[] bars = new View[2];
    private SharedPreferences prefs;
    private WindowManager wm;

    static int get(SharedPreferences p, String side, String key) {
        int def = key.equals("width") ? 16 : key.equals("height") ? 250 : key.equals("margin") ? 20
                : key.equals("pos") ? 10 : key.equals("clear") ? 40 : 0;
        return p.getInt(side + key, def);
    }

    @Override protected void onServiceConnected() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs = getSharedPreferences("s", MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(this);
        refresh();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) { refresh(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void refresh() {
        for (int i = 0; i < 2; i++) {
            String side = SIDES[i];
            if (!prefs.getBoolean("on", false) || !prefs.getBoolean(side + "use", true)) {
                remove(i);
                continue;
            }
            int screen = getResources().getDisplayMetrics().heightPixels;
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    dp(get(prefs, side, "width")),
                    Math.min(dp(get(prefs, side, "height")), screen),
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = (i == 0 ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL;
            lp.x = dp(get(prefs, side, "margin")); // 화면 가장자리에서 띄우는 여백
            lp.y = screen * get(prefs, side, "pos") / 100;

            // 투명도 100%면 완전히 안 보이지만 터치는 동작
            float show = (100 - get(prefs, side, "clear")) / 100f;
            GradientDrawable g = new GradientDrawable();
            g.setColor((Math.round(255 * show) << 24) | 0xFFFFFF);
            g.setStroke(dp(1), Math.round(90 * show) << 24);
            g.setCornerRadius(lp.width / 2f);

            if (bars[i] == null) {
                bars[i] = new View(this);
                bars[i].setOnTouchListener(swipe(side));
                bars[i].setBackground(g);
                wm.addView(bars[i], lp);
            } else {
                bars[i].setBackground(g);
                wm.updateViewLayout(bars[i], lp);
            }
        }
    }

    private View.OnTouchListener swipe(String side) {
        float[] down = new float[2];
        return (v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                down[0] = e.getRawX();
                down[1] = e.getRawY();
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                float dx = e.getRawX() - down[0], up = down[1] - e.getRawY();
                if (up > dp(40) && up > Math.abs(dx)) {
                    int[] actions = {GLOBAL_ACTION_BACK, GLOBAL_ACTION_HOME, GLOBAL_ACTION_RECENTS};
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    performGlobalAction(actions[get(prefs, side, "action")]);
                }
            }
            return true;
        };
    }

    private void remove(int i) {
        if (bars[i] != null) { wm.removeView(bars[i]); bars[i] = null; }
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (prefs != null) refresh();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() {}
    @Override public void onDestroy() {
        if (prefs != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            remove(0);
            remove(1);
        }
        super.onDestroy();
    }
}
