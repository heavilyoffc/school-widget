package com.vibe.schoolwidget;

import android.content.Context;
import android.content.SharedPreferences;

/** Всё, что приложение хранит локально: токен, профиль и кэш расписания/оценок. */
final class Store {
    private final SharedPreferences p;

    Store(Context ctx) {
        p = ctx.getApplicationContext().getSharedPreferences("school_widget", Context.MODE_PRIVATE);
    }

    String token() { return p.getString("token", null); }
    void setToken(String t) { p.edit().putString("token", t).apply(); }

    String personGuid() { return p.getString("guid", null); }
    long studentId() { return p.getLong("student_id", 0); }
    String studentName() { return p.getString("name", ""); }
    String className() { return p.getString("class", ""); }

    void setProfile(String guid, long studentId, String name, String cls) {
        p.edit().putString("guid", guid).putLong("student_id", studentId)
                .putString("name", name).putString("class", cls).apply();
    }

    String eventsJson() { return p.getString("events", null); }
    String marksJson() { return p.getString("marks", null); }
    long lastSync() { return p.getLong("last_sync", 0); }

    void saveData(String events, String marks) {
        p.edit().putString("events", events).putString("marks", marks)
                .putLong("last_sync", System.currentTimeMillis())
                .remove("error").apply();
    }

    String error() { return p.getString("error", null); }
    void setError(String e) { p.edit().putString("error", e).apply(); }

    boolean needLogin() { return p.getBoolean("need_login", true); }
    void setNeedLogin(boolean v) { p.edit().putBoolean("need_login", v).apply(); }

    String theme() { return p.getString("theme", "gold"); }
    void setTheme(String id) { p.edit().putString("theme", id).apply(); }

    /** Выход: стираем всё, кроме выбранной темы. */
    void logout() {
        String t = theme();
        p.edit().clear().putString("theme", t).apply();
    }
}
