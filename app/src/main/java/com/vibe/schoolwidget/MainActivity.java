package com.vibe.schoolwidget;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import android.webkit.CookieManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class MainActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        status = findViewById(R.id.status);

        findViewById(R.id.btn_login).setOnClickListener(v -> startLogin(false));
        findViewById(R.id.btn_esia).setOnClickListener(v -> startLogin(true));
        findViewById(R.id.btn_refresh).setOnClickListener(v -> refresh());
        findViewById(R.id.btn_logout).setOnClickListener(v -> {
            new Store(this).logout();
            CookieManager.getInstance().removeAllCookies(null);
            Sync.cancelAll(this);
            Render.updateAll(this);
            show();
        });
        findViewById(R.id.btn_more).setOnClickListener(v -> {
            View box = findViewById(R.id.token_box);
            box.setVisibility(box.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });
        findViewById(R.id.btn_token).setOnClickListener(v -> {
            String t = ((EditText) findViewById(R.id.token_input)).getText().toString().trim();
            if (t.length() < 20) {
                Toast.makeText(this, "Это не похоже на токен", Toast.LENGTH_SHORT).show();
                return;
            }
            Store s = new Store(this);
            s.logout();
            s.setToken(t);
            s.setNeedLogin(false);
            refresh();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
    }

    // ---------- Выбор темы ----------

    private void showThemes() {
        String current = new Store(this).theme();
        LinearLayout list = findViewById(R.id.theme_list);
        list.removeAllViews();
        for (Theme t : Theme.ALL) {
            TextView chip = new TextView(this);
            boolean sel = t.id.equals(current);
            chip.setText(sel ? "✓ " + t.name : t.name);
            chip.setTextColor(t.text);
            chip.setTextSize(14);
            chip.setTypeface(null, android.graphics.Typeface.BOLD);
            chip.setGravity(Gravity.CENTER);
            chip.setBackgroundResource(t.bg);
            chip.setAlpha(sel ? 1f : 0.8f);
            int pad = dp(14);
            chip.setPadding(pad, 0, pad, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(sel ? 60 : 54));
            lp.setMarginEnd(dp(10));
            lp.gravity = Gravity.CENTER_VERTICAL;
            chip.setOnClickListener(v -> {
                new Store(this).setTheme(t.id);
                Render.updateAll(this);
                showThemes();
            });
            list.addView(chip, lp);
        }

        FrameLayout box = findViewById(R.id.theme_preview);
        box.removeAllViews();
        try {
            RemoteViews rv = Render.preview(this, false);
            View preview = rv.apply(this, box);
            box.addView(preview, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } catch (Exception ignored) {
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void startLogin(boolean esia) {
        startActivity(new Intent(this, LoginActivity.class).putExtra(LoginActivity.EXTRA_ESIA, esia));
    }

    private void refresh() {
        status.setText("Загружаю…");
        new Thread(() -> {
            String err = Sync.run(getApplicationContext());
            Sync.schedule(getApplicationContext());
            ui.post(() -> {
                if (err != null) Toast.makeText(this, err, Toast.LENGTH_LONG).show();
                show();
            });
        }).start();
    }

    private void show() {
        Store s = new Store(this);
        boolean logged = s.token() != null && !s.needLogin();
        findViewById(R.id.login_box).setVisibility(logged ? View.GONE : View.VISIBLE);
        findViewById(R.id.btn_refresh).setVisibility(logged ? View.VISIBLE : View.GONE);
        findViewById(R.id.btn_logout).setVisibility(s.token() != null ? View.VISIBLE : View.GONE);

        StringBuilder t = new StringBuilder();
        if (!logged) {
            t.append(s.token() == null ? "Ты ещё не вошёл в «Мою школу»." : "Сессия истекла — войди ещё раз.");
        } else {
            t.append("✅ Подключено");
            if (!s.studentName().isEmpty()) t.append(": ").append(s.studentName());
            if (!s.className().isEmpty()) t.append(", ").append(s.className());
            int lessons = Schedule.lessons(s.eventsJson()).size();
            int marks = Schedule.marks(s.marksJson()).size();
            t.append("\nУроков на неделю: ").append(lessons).append(" · оценок за 40 дней: ").append(marks);
        }
        if (s.lastSync() > 0) {
            t.append("\nОбновлено: ").append(DateTimeFormatter.ofPattern("d.MM H:mm")
                    .format(Instant.ofEpochMilli(s.lastSync()).atZone(ZoneId.systemDefault())));
        }
        if (s.error() != null) t.append("\n⚠ ").append(s.error());
        status.setText(t);
        showThemes();
    }
}
