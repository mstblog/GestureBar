package com.gesturebar;

import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.os.Process;
import android.widget.Toast;
import java.util.*;

/** 개인·업무 프로필의 앱. 저장 형식: "컴포넌트|사용자번호" */
class Apps {
    static class App {
        String entry, label;
        LauncherActivityInfo info;
    }

    static List<App> all(Context c) {
        LauncherApps launcher = c.getSystemService(LauncherApps.class);
        UserManager users = c.getSystemService(UserManager.class);
        List<App> list = new ArrayList<>();
        for (UserHandle user : launcher.getProfiles()) {
            try {
                for (LauncherActivityInfo info : launcher.getActivityList(null, user)) {
                    App app = new App();
                    app.info = info;
                    app.label = info.getLabel() + (user.equals(Process.myUserHandle()) ? "" : " (업무)");
                    app.entry = info.getComponentName().flattenToString() + "|" + users.getSerialNumberForUser(user);
                    list.add(app);
                }
            } catch (SecurityException ignored) {} // 접근이 막힌 프로필은 건너뜀
        }
        list.sort((x, y) -> x.label.compareToIgnoreCase(y.label));
        return list;
    }

    static String name(String entry) {
        return entry.substring(4).split(",", 3)[2];
    }

    static List<String> panel(SharedPreferences p) {
        String s = p.getString("panel", "");
        return new ArrayList<>(s.isEmpty() ? Collections.<String>emptyList() : Arrays.asList(s.split("\n")));
    }

    static App find(List<App> apps, String entry) {
        if (entry.startsWith("tap:")) { // 홈 화면 아이콘을 대신 눌러 실행 (보안폴더)
            App app = new App();
            app.entry = entry;
            app.label = "🔒 " + name(entry);
            return app;
        }
        for (App app : apps) if (app.entry.equals(entry)) return app;
        return null;
    }

    static void launch(Context c, String entry) {
        if (entry.startsWith("tap:")) {
            if (c instanceof BarService) ((BarService) c).tapAt(entry);
            return;
        }
        App app = find(all(c), entry);
        try {
            c.getSystemService(LauncherApps.class)
                    .startMainActivity(app.info.getComponentName(), app.info.getUser(), null, null);
        } catch (RuntimeException e) {
            Toast.makeText(c, "실행할 수 없어요. 업무 공간과 앱 상태를 확인해 주세요", Toast.LENGTH_SHORT).show();
        }
    }
}
