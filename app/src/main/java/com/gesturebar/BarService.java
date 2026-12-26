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
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.TextView;
import java.util.List;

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
        if ("capture".equals(key)) capture(prefs.getString("captureName", ""));
        else if ("captureName".equals(key)) return;
        else if ("panelTest".equals(key)) showPanel(prefs.getString("panelSide", "L"));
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
            int screen = wm.getMaximumWindowMetrics().getBounds().height();
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    dp(get(prefs, side, "width")),
                    Math.min(dp(get(prefs, side, "height")), screen),
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = (i == 0 ? Gravity.LEFT : Gravity.RIGHT) | Gravity.TOP;
            lp.x = dp(get(prefs, side, "margin")); // 화면 가장자리에서 띄우는 여백
            int top = (screen - lp.height) / 2 + screen * get(prefs, side, "pos") / 100;
            top = Math.max(0, Math.min(top, screen - lp.height));
            if (keyboardTop < screen) { // 키보드가 열리면 그 위로 이동
                lp.height = Math.min(lp.height, keyboardTop);
                top = Math.min(top, keyboardTop - lp.height);
            }
            lp.y = top;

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

    // 홈 화면으로 이동한 뒤, 저장해 둔 아이콘 위치를 대신 누름
    void tapAt(String entry) {
        String[] a = entry.substring(4).split(",", 3);
        Path path = new Path();
        path.moveTo(Float.parseFloat(a[0]), Float.parseFloat(a[1]));
        performGlobalAction(GLOBAL_ACTION_HOME);
        Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(() -> {
            passThrough(true);
            handler.postDelayed(() -> dispatchGesture(new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(path, 0, 60)).build(), null, null), 100);
            handler.postDelayed(() -> passThrough(false), 500);
        }, 900);
    }

    private void passThrough(boolean on) {
        for (View bar : bars) {
            if (bar == null) continue;
            WindowManager.LayoutParams lp = (WindowManager.LayoutParams) bar.getLayoutParams();
            if (on) lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            else lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            wm.updateViewLayout(bar, lp);
        }
    }

    // 홈 화면에서 아이콘을 한 번 누르게 해 위치를 저장
    private void capture(String name) {
        performGlobalAction(GLOBAL_ACTION_HOME);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            TextView guide = new TextView(this);
            guide.setText("\n\n\n'" + name + "' 아이콘의 가운데를 한 번 누르세요");
            guide.setTextSize(18);
            guide.setTextColor(0xFFFFFFFF);
            guide.setShadowLayer(8, 0, 0, 0xFF000000);
            guide.setGravity(Gravity.CENTER_HORIZONTAL);
            guide.setBackgroundColor(0x33000000);
            guide.setOnTouchListener((v, e) -> {
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    wm.removeView(v);
                    List<String> entries = Apps.panel(prefs);
                    entries.add("tap:" + e.getRawX() + "," + e.getRawY() + "," + name);
                    prefs.edit().putString("panel", String.join("\n", entries)).apply();
                    Toast.makeText(this, "패널에 추가했어요", Toast.LENGTH_SHORT).show();
                }
                return true;
            });
            wm.addView(guide, new WindowManager.LayoutParams(-1, -1,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT));
        }, 700);
    }

    private int keyboardTop = Integer.MAX_VALUE;

    private void checkKeyboard() {
        int top = Integer.MAX_VALUE;
        for (AccessibilityWindowInfo window : getWindows()) {
            if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                Rect bounds = new Rect();
                window.getBoundsInScreen(bounds);
                if (bounds.height() > 0) top = bounds.top;
            }
        }
        if (top != keyboardTop) {
            keyboardTop = top;
            refresh();
        }
    }

    private void remove(int i) {
        if (bars[i] != null) { wm.removeView(bars[i]); bars[i] = null; }
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        closePanel();
        if (prefs != null) refresh();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (prefs != null) checkKeyboard();
    }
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
