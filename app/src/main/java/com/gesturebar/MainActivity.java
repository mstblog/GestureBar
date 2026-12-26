package com.gesturebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.text.Editable;
import android.text.TextWatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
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
            text(c, "스와이프 동작 (눌러서 변경)");
            String[] arrows = i == 0 ? new String[]{"↑ 위", "→ 직선", "↗ 대각선 위", "↘ 대각선 아래"}
                    : new String[]{"↑ 위", "← 직선", "↖ 대각선 위", "↙ 대각선 아래"};
            for (int g = 0; g < 4; g++) gesture(c, side, g, arrows[g]);
            slider(c, side, "margin", "가장자리 여백", 0, 100, "dp");
            slider(c, side, "width", "바 너비", 4, 50, "dp");
            slider(c, side, "height", "바 높이", 60, 600, "dp");
            slider(c, side, "pos", "상하 위치 (+는 아래)", -40, 40, "%");
            slider(c, side, "clear", "투명도 (100%는 안 보임)", 0, 100, "%");
        }

        LinearLayout edge = card(root);
        text(edge, "엣지패널 핸들 위치 (실제 핸들과 맞춰주세요)");
        Button edgeSide = new Button(this);
        edgeSide.setText(prefs.getInt("edgeSide", 0) == 0 ? "핸들: 왼쪽" : "핸들: 오른쪽");
        edgeSide.setOnClickListener(v -> {
            int next = 1 - prefs.getInt("edgeSide", 0);
            prefs.edit().putInt("edgeSide", next).apply();
            edgeSide.setText(next == 0 ? "핸들: 왼쪽" : "핸들: 오른쪽");
        });
        edge.addView(edgeSide);
        TextView posLabel = text(edge, "위에서부터  " + prefs.getInt("edgePos", 25) + "%");
        SeekBar pos = new SeekBar(this);
        pos.setMin(5);
        pos.setMax(95);
        pos.setProgress(prefs.getInt("edgePos", 25));
        pos.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                posLabel.setText("위에서부터  " + v + "%");
                prefs.edit().putInt("edgePos", v).apply();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        edge.addView(pos);
        Button test = new Button(this);
        test.setText("엣지패널 열기 시험 (빨간 점 = 시작 위치)");
        test.setOnClickListener(v -> {
            if (!enabled()) Toast.makeText(this, "접근성 권한을 먼저 켜주세요", Toast.LENGTH_SHORT).show();
            else prefs.edit().putLong("edgeTest", System.currentTimeMillis()).apply();
        });
        edge.addView(test);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B1022);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
    }

    private static final String[] ACTIONS = {"뒤로가기", "홈 화면", "최근 앱", "엣지패널", "앱 열기", "사용 안 함"};

    private void gesture(LinearLayout parent, String side, int g, String arrow) {
        Button button = new Button(this);
        button.setAllCaps(false);
        label(button, side, g, arrow);
        button.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(arrow)
                .setItems(ACTIONS, (d, which) -> {
                    if (which == 4) pickApp(button, side, g, arrow);
                    else {
                        prefs.edit().putInt(side + "a" + g, which).apply();
                        label(button, side, g, arrow);
                    }
                }).show());
        parent.addView(button);
    }

    private void label(Button button, String side, int g, String arrow) {
        int action = BarService.action(prefs, side, g);
        String name = action == 4 ? prefs.getString(side + "n" + g, "") + " 열기" : ACTIONS[action];
        button.setText(arrow + "  :  " + name);
    }

    private void pickApp(Button button, String side, int g, String arrow) {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        apps.sort(new ResolveInfo.DisplayNameComparator(pm));
        List<ResolveInfo> shown = new ArrayList<>();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        Consumer<String> filter = q -> {
            shown.clear();
            adapter.clear();
            for (ResolveInfo app : apps) {
                String name = app.loadLabel(pm).toString();
                if (name.toLowerCase().contains(q.toLowerCase().trim())) {
                    shown.add(app);
                    adapter.add(name);
                }
            }
        };
        filter.accept("");
        EditText search = new EditText(this);
        search.setHint("🔍 앱 이름 검색");
        search.setSingleLine();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { filter.accept(s.toString()); }
            public void afterTextChanged(Editable s) {}
        });
        ListView list = new ListView(this);
        list.setAdapter(adapter);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(search);
        box.addView(list, new LinearLayout.LayoutParams(-1, dp(360)));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("앱 선택").setView(box).show();
        list.setOnItemClickListener((parent, view, position, id) -> {
            prefs.edit().putInt(side + "a" + g, 4)
                    .putString(side + "p" + g, shown.get(position).activityInfo.packageName)
                    .putString(side + "n" + g, adapter.getItem(position)).apply();
            label(button, side, g, arrow);
            dialog.dismiss();
        });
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
