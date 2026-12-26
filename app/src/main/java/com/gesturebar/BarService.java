package com.gesturebar;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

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

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if ("panelTest".equals(key)) showPanel(prefs.getString("panelSide", "L"));
        else if (!"panel".equals(key)) refresh();
    }

    private View panel;

    private void showPanel(String side) {
        closePanel();
        panel = Panel.create(this, side, this::closePanel);
        wm.addView(panel, new WindowManager.LayoutParams(-1, -1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT));
    }

    private void closePanel() {
        if (panel != null) { wm.removeView(panel); panel = null; }
    }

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
                bars[i].addOnLayoutChangeListener((v, l, t, r, bt, a, c, d, f) ->
                        v.setSystemGestureExclusionRects(java.util.Collections.singletonList(new Rect(0, 0, r - l, bt - t))));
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
        boolean[] state = new boolean[2]; // 0: 길게 누름 실행됨, 1: 손가락이 움직임
        Handler handler = new Handler(Looper.getMainLooper());
        View[] pressed = new View[1];
        Runnable longPress = () -> {
            state[0] = true;
            run(pressed[0], side, 5);
        };
        return (v, e) -> {
            int type = e.getActionMasked();
            int slop = ViewConfiguration.get(this).getScaledTouchSlop();
            if (type == MotionEvent.ACTION_DOWN) {
                down[0] = e.getRawX();
                down[1] = e.getRawY();
                state[0] = state[1] = false;
                pressed[0] = v;
                handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
            } else if (type == MotionEvent.ACTION_MOVE) {
                if (Math.hypot(e.getRawX() - down[0], e.getRawY() - down[1]) > slop) {
                    state[1] = true;
                    handler.removeCallbacks(longPress);
                }
            } else if (type == MotionEvent.ACTION_CANCEL) {
                handler.removeCallbacks(longPress);
            } else if (type == MotionEvent.ACTION_UP) {
                handler.removeCallbacks(longPress);
                if (state[0]) return true;
                if (!state[1]) {
                    run(v, side, 4);
                    return true;
                }
                float inward = (e.getRawX() - down[0]) * (side.equals("L") ? 1 : -1);
                float up = down[1] - e.getRawY();
                if (Math.hypot(inward, up) < dp(40)) return true;
                double angle = Math.toDegrees(Math.atan2(up, inward));
                // 0: 위, 1: 직선, 2: 대각선 위, 3: 대각선 아래
                int gesture = angle >= 67.5 && angle <= 112.5 ? 0 : Math.abs(angle) < 22.5 ? 1
                        : angle >= 22.5 && angle < 67.5 ? 2 : angle <= -22.5 && angle > -67.5 ? 3 : -1;
                if (gesture >= 0) run(v, side, gesture);
            }
            return true;
        };
    }

    private void run(View v, String side, int gesture) {
        int action = action(prefs, side, gesture);
        if (action == 5) return;
        if (action == 0) performGlobalAction(GLOBAL_ACTION_BACK);
        else if (action == 1) performGlobalAction(GLOBAL_ACTION_HOME);
        else if (action == 2) performGlobalAction(GLOBAL_ACTION_RECENTS);
        else if (action == 3) showPanel(side);
        else {
            Apps.launch(this, prefs.getString(side + "p" + gesture, ""));
        }
    }

    static int action(SharedPreferences p, String side, int gesture) {
        return p.getInt(side + "a" + gesture, gesture == 0 ? 0 : 5);
    }

    // 홈 화면에서 이름이 같은 아이콘을 찾아 누름. '보안' 표시가 있는 아이콘 우선
    void tapHome(String name) {
        performGlobalAction(GLOBAL_ACTION_HOME);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            AccessibilityNodeInfo found = null;
            if (root != null) {
                for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(name)) {
                    String all = node.getText() + " " + node.getContentDescription();
                    if (!node.isVisibleToUser()) continue;
                    boolean exact = name.contentEquals(String.valueOf(node.getText()))
                            || String.valueOf(node.getContentDescription()).startsWith(name);
                    if (all.contains("보안")) { found = node; break; }
                    if (exact) found = node;
                }
            }
            while (found != null && !found.isClickable()) found = found.getParent();
            if (found == null || !found.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                Toast.makeText(this, "홈 첫 화면에서 '" + name + "' 아이콘을 찾지 못했어요", Toast.LENGTH_LONG).show();
        }, 700);
    }

    private void remove(int i) {
        if (bars[i] != null) { wm.removeView(bars[i]); bars[i] = null; }
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        closePanel();
        if (prefs != null) refresh();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() {}
    @Override public void onDestroy() {
        if (prefs != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            closePanel();
            remove(0);
            remove(1);
        }
        super.onDestroy();
    }
}
