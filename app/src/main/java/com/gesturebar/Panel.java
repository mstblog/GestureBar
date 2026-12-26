package com.gesturebar;

import android.content.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.List;

class Panel {
    private final Context c;
    private final SharedPreferences p;
    private final Runnable close;
    private final float d;
    private GridLayout grid;
    private ScrollView scroll;

    private Panel(Context c, Runnable close) {
        this.c = c;
        this.close = close;
        p = c.getSharedPreferences("s", Context.MODE_PRIVATE);
        d = c.getResources().getDisplayMetrics().density;
    }

    static View create(Context c, String side, Runnable close) {
        return new Panel(c, close).build(side.equals("L"));
    }

    private int dp(int v) { return Math.round(v * d); }

    private TextView text(String value, int size) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(0xFF333333);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private View build(boolean left) {
        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(0x22000000);
        root.setOnClickListener(v -> close.run());

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClickable(true);
        box.setPadding(dp(5), dp(18), dp(5), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF2F4F2F1);
        bg.setCornerRadius(30 * d);
        box.setBackground(bg);
        box.setElevation(12 * d);

        grid = new GridLayout(c);
        grid.setColumnCount(3);
        scroll = new ScrollView(c);
        scroll.addView(grid);
        box.addView(scroll, new LinearLayout.LayoutParams(-2, 0, 1));

        TextView edit = text("✎ 편집", 15);
        edit.setOnClickListener(v -> {
            close.run();
            c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        });
        box.addView(edit, dp(180), dp(42));
        fill();

        int screen = c.getResources().getDisplayMetrics().heightPixels;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(190),
                screen * p.getInt("panelHeight", 85) / 100,
                (left ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL);
        int margin = dp(p.getInt("panelMargin", 20));
        lp.setMargins(left ? margin : 0, 0, left ? 0 : margin, 0);
        root.addView(box, lp);
        box.setTranslationX((left ? -220 : 220) * d);
        box.animate().translationX(0).setDuration(180);
        return root;
    }

    private void fill() {
        grid.removeAllViews();
        List<Apps.App> apps = Apps.all(c);
        for (String entry : Apps.panel(p)) {
            Apps.App app = Apps.find(apps, entry);
            if (app == null) continue;
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, dp(6), 0, dp(6));
            ImageView icon = new ImageView(c);
            icon.setImageDrawable(icon(apps, app));
            cell.addView(icon, dp(44), dp(44));
            cell.addView(text(app.info == null ? app.label : app.info.getLabel().toString(), 11), -1, -2);
            cell.setOnClickListener(v -> {
                close.run();
                Apps.launch(c, entry);
            });
            grid.addView(cell, new ViewGroup.LayoutParams(dp(60), -2));
        }
    }

    private Drawable icon(List<Apps.App> apps, Apps.App app) {
        if (app.info != null) return app.info.getBadgedIcon(0);
        String name = Apps.name(app.entry);
        for (Apps.App other : apps) // 같은 이름의 개인용 앱 아이콘을 빌려 씀
            if (other.label.equals(name)) return other.info.getBadgedIcon(0);
        return c.getDrawable(android.R.drawable.ic_lock_lock);
    }
}
