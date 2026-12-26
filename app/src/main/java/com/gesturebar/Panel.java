package com.gesturebar;

import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.List;

class Panel {
    static View create(Context c, String side, Runnable close) {
        SharedPreferences p = c.getSharedPreferences("s", Context.MODE_PRIVATE);
        float d = c.getResources().getDisplayMetrics().density;
        boolean left = side.equals("L");

        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(0x22000000);
        root.setOnClickListener(v -> close.run()); // 바깥을 누르면 닫힘

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClickable(true);
        box.setPadding((int) (5 * d), (int) (18 * d), (int) (5 * d), (int) (6 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF2F4F2F1);
        bg.setCornerRadius(30 * d);
        box.setBackground(bg);
        box.setElevation(12 * d);

        GridLayout grid = new GridLayout(c);
        grid.setColumnCount(3);
        List<Apps.App> apps = Apps.all(c);
        for (String entry : Apps.panel(p)) {
            Apps.App app = Apps.find(apps, entry);
            if (app == null) continue;
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, (int) (6 * d), 0, (int) (6 * d));
            ImageView icon = new ImageView(c);
            icon.setImageDrawable(app.info.getBadgedIcon(0));
            cell.addView(icon, (int) (44 * d), (int) (44 * d));
            TextView name = new TextView(c);
            name.setText(app.info.getLabel());
            name.setTextSize(11);
            name.setTextColor(0xFF333333);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER);
            cell.addView(name, -1, -2);
            cell.setOnClickListener(v -> {
                Apps.launch(c, entry);
                close.run();
            });
            grid.addView(cell, new ViewGroup.LayoutParams((int) (60 * d), -2));
        }
        ScrollView scroll = new ScrollView(c);
        scroll.addView(grid);
        box.addView(scroll, new LinearLayout.LayoutParams(-2, 0, 1));

        TextView edit = new TextView(c);
        edit.setText("✎ 편집");
        edit.setTextSize(15);
        edit.setTextColor(0xFF444444);
        edit.setGravity(Gravity.CENTER);
        edit.setOnClickListener(v -> {
            c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            close.run();
        });
        box.addView(edit, (int) (180 * d), (int) (42 * d));

        int screen = c.getResources().getDisplayMetrics().heightPixels;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (190 * d),
                screen * p.getInt("panelHeight", 85) / 100,
                (left ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL);
        int margin = (int) (p.getInt("panelMargin", 20) * d);
        lp.setMargins(left ? margin : 0, 0, left ? 0 : margin, 0);
        root.addView(box, lp);
        box.setTranslationX((left ? -220 : 220) * d);
        box.animate().translationX(0).setDuration(180);
        return root;
    }
}
