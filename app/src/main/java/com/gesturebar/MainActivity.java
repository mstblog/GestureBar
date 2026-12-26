package com.gesturebar;

import android.app.Activity;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private Switch master;

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout card(LinearLayout root) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(14), dp(18), dp(14));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF1B2338);
        g.setCornerRadius(dp(22));
        c.setBackground(g);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(14);
        root.addView(c, p);
        return c;
    }

    private Switch toggle(LinearLayout parent, String title, String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextSize(19);
        s.setTextColor(0xFFFFFFFF);
        s.setChecked(prefs.getBoolean(key, def));
        s.setOnCheckedChangeListener((b, on) -> prefs.edit().putBoolean(key, on).apply());
        parent.addView(s);
        return s;
    }

    private TextView text(LinearLayout parent, String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(15);
        t.setPadding(0, dp(12), 0, dp(4));
        parent.addView(t);
        return t;
    }

    private void slider(LinearLayout parent, String side, String key, String name, int min, int max, String unit) {
        int now = BarService.get(prefs, side, key);
        TextView label = text(parent, name + "  " + now + unit);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(now);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                label.setText(name + "  " + v + unit);
                prefs.edit().putInt(side + key, v).apply();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        parent.addView(bar);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("s", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(20), dp(18), dp(20));

        master = toggle(card(root), "제스처 바 켜기", "on", false);
        master.setOnCheckedChangeListener((v, on) -> {
            prefs.edit().putBoolean("on", on).apply();
            if (on && !enabled()) {
                Toast.makeText(this, "설치된 앱에서 '제스처 바'를 켜주세요", Toast.LENGTH_LONG).show();
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });

        String[] names = {"왼쪽 바", "오른쪽 바"};
        for (int i = 0; i < 2; i++) {
            String side = BarService.SIDES[i];
            LinearLayout c = card(root);
            toggle(c, names[i], side + "use", true);
            text(c, "위로 스와이프하면");
            RadioGroup group = new RadioGroup(this);
            group.setOrientation(LinearLayout.HORIZONTAL);
            String[] actions = {"뒤로가기", "홈 화면", "최근 앱"};
            for (int a = 0; a < 3; a++) {
                RadioButton r = new RadioButton(this);
                r.setId(100 + a);
                r.setText(actions[a]);
                r.setTextColor(0xFFFFFFFF);
                group.addView(r, new RadioGroup.LayoutParams(0, -2, 1));
            }
            group.check(100 + BarService.get(prefs, side, "action"));
            group.setOnCheckedChangeListener((g, id) -> prefs.edit().putInt(side + "action", id - 100).apply());
            c.addView(group);
            slider(c, side, "margin", "가장자리 여백", 0, 100, "dp");
            slider(c, side, "width", "바 너비", 4, 50, "dp");
            slider(c, side, "height", "바 높이", 60, 600, "dp");
            slider(c, side, "pos", "상하 위치 (+는 아래)", -40, 40, "%");
            slider(c, side, "clear", "투명도 (100%는 안 보임)", 0, 100, "%");
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B1022);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
    }

    private boolean enabled() {
        String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(getPackageName() + "/");
    }

    @Override protected void onResume() {
        super.onResume();
        if (!enabled() && master.isChecked()) master.setChecked(false);
    }
}
