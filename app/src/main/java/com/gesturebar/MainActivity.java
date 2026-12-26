package com.gesturebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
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
            text(c, "제스처 동작 (눌러서 변경)");
            String[] arrows = i == 0 ? new String[]{"↑ 위", "→ 직선", "↗ 대각선 위", "↘ 대각선 아래"}
                    : new String[]{"↑ 위", "← 직선", "↖ 대각선 위", "↙ 대각선 아래"};
            for (int g = 0; g < 4; g++) gesture(c, side, g, arrows[g]);
            gesture(c, side, 4, "● 한 번 탭");
            gesture(c, side, 5, "◉ 길게 누르기");
            slider(c, side, "margin", "가장자리 여백", 0, 100, "dp");
            slider(c, side, "width", "바 너비", 4, 50, "dp");
            slider(c, side, "height", "바 높이", 60, 600, "dp");
            slider(c, side, "pos", "상하 위치 (+는 아래)", -40, 40, "%");
            slider(c, side, "clear", "투명도 (100%는 안 보임)", 0, 100, "%");
        }

        LinearLayout panel = card(root);
        text(panel, "앱 패널");
        panelSlider(panel, "panelMargin", "가장자리 여백", 0, 120, 20, "dp");
        panelSlider(panel, "panelHeight", "패널 높이", 50, 95, 85, "%");
        for (String side : BarService.SIDES) {
            Button preview = new Button(this);
            preview.setText(side.equals("L") ? "왼쪽에서 미리보기" : "오른쪽에서 미리보기");
            preview.setOnClickListener(v -> {
                if (!enabled()) Toast.makeText(this, "접근성 권한을 먼저 켜주세요", Toast.LENGTH_SHORT).show();
                else prefs.edit().putString("panelSide", side)
                        .putLong("panelTest", System.currentTimeMillis()).apply();
            });
            panel.addView(preview);
        }
        Button add = new Button(this);
        add.setText("🔍 패널에 앱 추가");
        add.setOnClickListener(v -> pickApp(app -> {
            List<String> entries = Apps.panel(prefs);
            if (!entries.contains(app.entry)) entries.add(app.entry);
            savePanel(entries);
        }));
        panel.addView(add);
        Button secure = new Button(this);
        secure.setText("🔒 보안폴더 앱 추가 (아이콘 위치 지정)");
        secure.setOnClickListener(v -> {
            EditText name = new EditText(this);
            name.setHint("패널에 표시할 이름");
            name.setSingleLine();
            new AlertDialog.Builder(this).setTitle("보안폴더 앱 이름").setView(name)
                    .setPositiveButton("위치 지정", (dialog, w) -> {
                        String value = name.getText().toString().trim();
                        if (!enabled()) Toast.makeText(this, "접근성 권한을 먼저 켜주세요", Toast.LENGTH_SHORT).show();
                        else if (!value.isEmpty()) prefs.edit().putString("captureName", value)
                                .putLong("capture", System.currentTimeMillis()).apply();
                    }).show();
        });
        panel.addView(secure);
        panelList = new LinearLayout(this);
        panelList.setOrientation(LinearLayout.VERTICAL);
        panel.addView(panelList);
        drawPanelList();

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B1022);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
    }

    private void panelSlider(LinearLayout parent, String key, String name, int min, int max, int def, String unit) {
        int now = prefs.getInt(key, def);
        TextView label = text(parent, name + "  " + now + unit);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(now);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                label.setText(name + "  " + v + unit);
                prefs.edit().putInt(key, v).apply();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        parent.addView(bar);
    }

    private static final String[] ACTIONS = {"뒤로가기", "홈 화면", "최근 앱", "앱 패널", "앱 열기", "사용 안 함"};

    private void gesture(LinearLayout parent, String side, int g, String arrow) {
        Button button = new Button(this);
        button.setAllCaps(false);
        label(button, side, g, arrow);
        button.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(arrow)
                .setItems(ACTIONS, (d, which) -> {
                    if (which == 4) pickApp(app -> {
                        prefs.edit().putInt(side + "a" + g, 4).putString(side + "p" + g, app.entry)
                                .putString(side + "n" + g, app.label).apply();
                        label(button, side, g, arrow);
                    });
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

    private void pickApp(Consumer<Apps.App> picked) {
        List<Apps.App> apps = Apps.all(this);
        List<Apps.App> shown = new ArrayList<>();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        Consumer<String> filter = q -> {
            shown.clear();
            adapter.clear();
            for (Apps.App app : apps) {
                if (app.label.toLowerCase().contains(q.toLowerCase().trim())) {
                    shown.add(app);
                    adapter.add(app.label);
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
            picked.accept(shown.get(position));
            dialog.dismiss();
        });
    }

    private LinearLayout panelList;

    private void savePanel(List<String> entries) {
        prefs.edit().putString("panel", String.join("\n", entries)).apply();
        drawPanelList();
    }

    private void drawPanelList() {
        panelList.removeAllViews();
        List<Apps.App> apps = Apps.all(this);
        List<String> entries = Apps.panel(prefs);
        for (int i = 0; i < entries.size(); i++) {
            int at = i;
            Apps.App app = Apps.find(apps, entries.get(i));
            LinearLayout row = new LinearLayout(this);
            row.setBackgroundColor(0xFF2A344F);
            TextView handle = cell("☰");
            TextView name = cell(app == null ? "(사용할 수 없는 앱)" : app.label);
            name.setGravity(Gravity.CENTER_VERTICAL);
            TextView remove = cell("✕");
            row.addView(handle, dp(56), dp(52));
            row.addView(name, new LinearLayout.LayoutParams(0, dp(52), 1));
            row.addView(remove, dp(52), dp(52));
            remove.setOnClickListener(v -> {
                entries.remove(at);
                savePanel(entries);
            });
            handle.setOnTouchListener(dragRow(row, entries, at));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(4);
            panelList.addView(row, lp);
        }
    }

    private TextView cell(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(16);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine();
        return t;
    }

    // ☰ 를 잡고 위아래로 끌어 순서 변경
    private View.OnTouchListener dragRow(View row, List<String> entries, int from) {
        float[] start = new float[2];
        return (v, e) -> {
            ScrollView scroll = (ScrollView) panelList.getParent().getParent().getParent();
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                start[0] = e.getRawY();
                start[1] = scroll.getScrollY();
                v.getParent().requestDisallowInterceptTouchEvent(true);
                row.setTranslationZ(dp(8));
                row.setAlpha(.8f);
                return true;
            }
            float moved = e.getRawY() - start[0] + scroll.getScrollY() - start[1];
            if (action == MotionEvent.ACTION_MOVE) {
                row.setTranslationY(moved);
                int height = getResources().getDisplayMetrics().heightPixels;
                if (e.getRawY() > height - dp(90)) scroll.scrollBy(0, dp(8));
                else if (e.getRawY() < dp(90)) scroll.scrollBy(0, -dp(8));
            } else if (action == MotionEvent.ACTION_UP) {
                int to = from + Math.round(moved / (row.getHeight() + dp(4)));
                to = Math.max(0, Math.min(entries.size() - 1, to));
                entries.add(to, entries.remove(from));
                panelList.post(() -> savePanel(entries));
            } else if (action == MotionEvent.ACTION_CANCEL) {
                panelList.post(this::drawPanelList);
            }
            return true;
        };
    }

    private boolean enabled() {
        String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(getPackageName() + "/");
    }

    @Override protected void onResume() {
        super.onResume();
        drawPanelList();
        if (!enabled() && master.isChecked()) master.setChecked(false);
    }
}
