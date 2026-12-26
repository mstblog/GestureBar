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
        if ("edgeTest".equals(key)) testEdge();
        else refresh();
    }

    // 밀기 시작점을 빨간 점으로 보여준 뒤 실행
    private void testEdge() {
        Rect screen = wm.getMaximumWindowMetrics().getBounds();
        View dot = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xFFFF1744);
        dot.setBackground(g);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(dp(28), dp(28),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = (prefs.getInt("edgeSide", 0) == 0 ? Gravity.LEFT : Gravity.RIGHT) | Gravity.TOP;
        lp.y = screen.height() * prefs.getInt("edgePos", 25) / 100 - dp(14);
        wm.addView(dot, lp);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            wm.removeView(dot);
            openEdgePanel();
        }, 2000);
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
        return (v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                down[0] = e.getRawX();
                down[1] = e.getRawY();
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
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
        else if (action == 3) openEdgePanel();
        else {
            Intent app = getPackageManager().getLaunchIntentForPackage(prefs.getString(side + "p" + gesture, ""));
            if (app == null) Toast.makeText(this, "앱을 다시 지정해 주세요", Toast.LENGTH_SHORT).show();
            else startActivity(app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    static int action(SharedPreferences p, String side, int gesture) {
        return p.getInt(side + "a" + gesture, gesture == 0 ? 0 : 5);
    }

    // 삼성은 엣지패널 호출 API가 없어, 핸들을 안쪽으로 미는 동작을 대신 실행
    private void openEdgePanel() {
        Rect screen = wm.getMaximumWindowMetrics().getBounds();
        boolean left = prefs.getInt("edgeSide", 0) == 0;
        float x = left ? 1 : screen.width() - 2;
        float y = screen.height() * prefs.getInt("edgePos", 25) / 100f;
        Path path = new Path();
        path.moveTo(x, y);
        path.lineTo(x + (left ? dp(220) : -dp(220)), y);
        passThrough(true);
        Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(() -> dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 350)).build(), new GestureResultCallback() {
            @Override public void onCancelled(GestureDescription d) {
                Toast.makeText(BarService.this, "밀기 동작이 취소됐어요", Toast.LENGTH_SHORT).show();
            }
        }, null), 150);
        handler.postDelayed(() -> passThrough(false), 700);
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
