package com.gesturebar;

import android.content.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

class Panel {
    private final Context c;
    private final SharedPreferences p;
    private final Runnable close;
    private final float d;
    private GridLayout grid;
    private ScrollView scroll;
    private boolean editing;
    private final List<String> shown = new ArrayList<>();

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

        TextView hint = text("끌어서 위치 변경", 11);
        hint.setVisibility(View.GONE);
        box.addView(hint, dp(180), dp(18));

        LinearLayout footer = new LinearLayout(c);
        TextView add = text("＋ 앱 추가", 14);
        add.setVisibility(View.GONE);
        add.setOnClickListener(v -> {
            c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            close.run();
        });
        TextView edit = text("✎ 편집", 15);
        edit.setOnClickListener(v -> {
            editing = !editing;
            edit.setText(editing ? "✓ 완료" : "✎ 편집");
            add.setVisibility(editing ? View.VISIBLE : View.GONE);
            hint.setVisibility(editing ? View.VISIBLE : View.GONE);
            fill();
        });
        footer.addView(add, new LinearLayout.LayoutParams(0, -1, 1));
        footer.addView(edit, new LinearLayout.LayoutParams(0, -1, 1));
        box.addView(footer, dp(180), dp(42));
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
        shown.clear();
        List<Apps.App> apps = Apps.all(c);
        for (String entry : Apps.panel(p)) {
            Apps.App app = Apps.find(apps, entry);
            if (app == null) continue;
            shown.add(entry);
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, dp(6), 0, dp(6));
            ImageView icon = new ImageView(c);
            icon.setImageDrawable(icon(apps, app));
            cell.addView(icon, dp(44), dp(44));
            cell.addView(text(app.info == null ? app.label : app.info.getLabel().toString(), 11), -1, -2);
            if (editing) {
                cell.setOnTouchListener(this::drag);
                cell.setTag(entry);
            } else {
                cell.setOnClickListener(v -> {
                    close.run();
                    Apps.launch(c, entry);
                });
            }
            grid.addView(cell, new ViewGroup.LayoutParams(dp(60), -2));
        }
    }

    private Drawable icon(List<Apps.App> apps, Apps.App app) {
        if (app.info != null) return app.info.getBadgedIcon(0);
        String name = app.entry.substring(5);
        for (Apps.App other : apps) // 같은 이름의 개인용 앱 아이콘을 빌려 씀
            if (other.label.equals(name)) return other.info.getBadgedIcon(0);
        return c.getDrawable(android.R.drawable.ic_lock_lock);
    }

    private boolean drag(View cell, MotionEvent e) {
        int[] at = new int[2];
        grid.getLocationOnScreen(at);
        float x = e.getRawX() - at[0], y = e.getRawY() - at[1];
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            cell.getParent().requestDisallowInterceptTouchEvent(true);
            cell.setElevation(8 * d);
            cell.setAlpha(.7f);
        } else if (action == MotionEvent.ACTION_MOVE) {
            cell.setTranslationX(x - cell.getLeft() - cell.getWidth() / 2f);
            cell.setTranslationY(y - cell.getTop() - cell.getHeight() / 2f);
            int visible = (int) y - scroll.getScrollY(); // 가장자리에서는 자동 스크롤
            if (visible > scroll.getHeight() - dp(40)) scroll.scrollBy(0, dp(8));
            else if (visible < dp(40)) scroll.scrollBy(0, -dp(8));
        } else if (action == MotionEvent.ACTION_UP) {
            int col = Math.max(0, Math.min(2, (int) (x / cell.getWidth())));
            int row = Math.max(0, (int) (y / cell.getHeight()));
            int target = Math.min(shown.size() - 1, row * 3 + col);
            List<String> entries = Apps.panel(p);
            String moved = (String) cell.getTag();
            int to = entries.indexOf(shown.get(target));
            if (to >= 0 && entries.remove(moved)) {
                entries.add(to, moved);
                p.edit().putString("panel", String.join("\n", entries)).apply();
            }
            fill();
        } else if (action == MotionEvent.ACTION_CANCEL) {
            fill();
        }
        return true;
    }
}
