package com.vibe.schoolwidget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.RemoteViews;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Рисует оба виджета из кэша (без интернета). */
final class Render {
    static final String ACTION_REFRESH = "com.vibe.schoolwidget.REFRESH";
    static final String ACTION_TICK = "com.vibe.schoolwidget.TICK";

    private static final int[] N_NAME = {R.id.n1_name, R.id.n2_name, R.id.n3_name};
    private static final int[] N_INFO = {R.id.n1_info, R.id.n2_info, R.id.n3_info};
    private static final int[] M_ROW = {R.id.m1, R.id.m2, R.id.m3, R.id.m4, R.id.m5};
    private static final int[] M_VAL = {R.id.m1_val, R.id.m2_val, R.id.m3_val, R.id.m4_val, R.id.m5_val};
    private static final int[] M_SUB = {R.id.m1_sub, R.id.m2_sub, R.id.m3_sub, R.id.m4_sub, R.id.m5_sub};
    private static final int[] M_INFO = {R.id.m1_info, R.id.m2_info, R.id.m3_info, R.id.m4_info, R.id.m5_info};

    private Render() {}

    static void updateAll(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        Store s = new Store(ctx);
        List<Schedule.Lesson> lessons = Schedule.lessons(s.eventsJson());
        List<Schedule.Mark> marks = Schedule.marks(s.marksJson());
        Schedule.Now now = Schedule.pick(lessons, ZonedDateTime.now());

        int[] lessonIds = mgr.getAppWidgetIds(new ComponentName(ctx, LessonWidget.class));
        if (lessonIds.length > 0) {
            mgr.updateAppWidget(lessonIds, lessonViews(ctx, s, now, marks));
            scheduleTick(ctx, now.nextChangeAt);
        }
        int[] markIds = mgr.getAppWidgetIds(new ComponentName(ctx, MarksWidget.class));
        if (markIds.length > 0) mgr.updateAppWidget(markIds, marksViews(ctx, s, marks));
    }

    /** Превью виджета для экрана выбора темы (на реальных данных, если они есть). */
    static RemoteViews preview(Context ctx, boolean marksWidget) {
        Store s = new Store(ctx);
        List<Schedule.Mark> marks = Schedule.marks(s.marksJson());
        if (marksWidget) return marksViews(ctx, s, marks);
        Schedule.Now now = Schedule.pick(Schedule.lessons(s.eventsJson()), ZonedDateTime.now());
        return lessonViews(ctx, s, now, marks);
    }

    // ---------- Темы ----------

    private static final int[] L_TEXT = {R.id.subject, R.id.time, R.id.n1_name, R.id.n2_name, R.id.n3_name, R.id.next_empty};
    private static final int[] L_CAPS = {R.id.header, R.id.next_title};
    private static final int[] L_MUTED = {R.id.n1_info, R.id.n2_info, R.id.n3_info, R.id.marks_line};

    private static void themeLesson(RemoteViews v, Theme t) {
        v.setInt(R.id.root, "setBackgroundResource", t.bg);
        v.setInt(R.id.panel, "setBackgroundResource", t.panel());
        v.setInt(R.id.emoji, "setBackgroundResource", t.icon());
        v.setInt(R.id.room, "setBackgroundResource", t.pill());
        v.setTextColor(R.id.room, t.pillText());
        for (int id : L_TEXT) v.setTextColor(id, t.text);
        for (int id : L_CAPS) v.setTextColor(id, t.caps);
        for (int id : L_MUTED) v.setTextColor(id, t.muted);
        v.setTextColor(R.id.when, t.accent);
    }

    private static void themeMarks(RemoteViews v, Theme t) {
        v.setInt(R.id.root, "setBackgroundResource", t.bg);
        v.setTextColor(R.id.marks_title, t.caps);
        v.setTextColor(R.id.updated, t.caps);
        v.setTextColor(R.id.marks_empty, t.text);
        for (int id : M_SUB) v.setTextColor(id, t.text);
        for (int id : M_INFO) v.setTextColor(id, t.muted);
    }

    // ---------- Виджет «Следующий урок» ----------

    private static RemoteViews lessonViews(Context ctx, Store s, Schedule.Now now, List<Schedule.Mark> marks) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_lesson);
        v.setOnClickPendingIntent(R.id.root, tapIntent(ctx, s, LessonWidget.class));
        Theme theme = Theme.get(s.theme());
        themeLesson(v, theme);

        if (s.needLogin() && s.eventsJson() == null) {
            v.setTextViewText(R.id.header, "МОЯ ШКОЛА");
            v.setTextViewText(R.id.emoji, "🔑");
            v.setTextViewText(R.id.subject, "Войди в аккаунт");
            v.setViewVisibility(R.id.room, View.GONE);
            v.setTextViewText(R.id.time, "Нажми сюда");
            v.setTextViewText(R.id.when, "чтобы подключить дневник");
            fillNext(v, null, "Тут появятся следующие уроки");
            v.setTextViewText(R.id.marks_line, "");
            return v;
        }

        if (now.main == null) {
            v.setTextViewText(R.id.header, "РАСПИСАНИЕ");
            v.setTextViewText(R.id.emoji, "🌴");
            v.setTextViewText(R.id.subject, "Уроков нет");
            v.setViewVisibility(R.id.room, View.GONE);
            v.setTextViewText(R.id.time, "Отдыхай");
            v.setTextViewText(R.id.when, "на ближайшую неделю пусто");
            fillNext(v, null, "Нажми, чтобы обновить");
        } else {
            Schedule.Lesson l = now.main;
            v.setTextViewText(R.id.header, now.ongoing ? "СЕЙЧАС УРОК" : "СЛЕДУЮЩИЙ УРОК");
            v.setTextViewText(R.id.emoji, Subjects.emoji(l.name));
            v.setTextViewText(R.id.subject, Subjects.nice(l.name));
            if (l.room.isEmpty()) {
                v.setViewVisibility(R.id.room, View.GONE);
            } else {
                v.setViewVisibility(R.id.room, View.VISIBLE);
                v.setTextViewText(R.id.room, "каб. " + l.room);
            }
            v.setTextViewText(R.id.time, l.timeRange());
            v.setTextViewText(R.id.when, now.when);
            fillNext(v, now.after, "Это последний урок 🎉");
        }
        v.setTextViewText(R.id.marks_line, marksLine(marks, s, theme));
        return v;
    }

    private static void fillNext(RemoteViews v, List<Schedule.Lesson> after, String emptyText) {
        int n = after == null ? 0 : after.size();
        for (int i = 0; i < 3; i++) {
            if (i < n) {
                Schedule.Lesson l = after.get(i);
                v.setViewVisibility(N_NAME[i], View.VISIBLE);
                v.setViewVisibility(N_INFO[i], View.VISIBLE);
                v.setTextViewText(N_NAME[i], Subjects.emoji(l.name) + " " + Subjects.nice(l.name));
                v.setTextViewText(N_INFO[i], l.startText() + (l.room.isEmpty() ? "" : " · каб. " + l.room));
            } else {
                v.setViewVisibility(N_NAME[i], View.GONE);
                v.setViewVisibility(N_INFO[i], View.GONE);
            }
        }
        v.setViewVisibility(R.id.next_empty, n == 0 ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.next_empty, emptyText);
    }

    private static CharSequence marksLine(List<Schedule.Mark> marks, Store s, Theme t) {
        SpannableStringBuilder b = new SpannableStringBuilder();
        if (marks.isEmpty()) {
            b.append(s.error() != null ? "⚠ " + s.error() : "Свежих оценок пока нет");
            return b;
        }
        b.append("ОЦЕНКИ  ");
        b.setSpan(new StyleSpan(Typeface.BOLD), 0, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int count = Math.min(6, marks.size());
        for (int i = 0; i < count; i++) {
            Schedule.Mark m = marks.get(i);
            if (i > 0) b.append("  ");
            int st = b.length();
            b.append(m.value);
            b.setSpan(new ForegroundColorSpan(t.markColor(m.value)), st, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setSpan(new StyleSpan(Typeface.BOLD), st, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.append(" ").append(Subjects.abbr(m.subject).toLowerCase(Locale.ROOT));
        }
        return b;
    }

    // ---------- Виджет «Оценки» ----------

    private static RemoteViews marksViews(Context ctx, Store s, List<Schedule.Mark> marks) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_marks);
        v.setOnClickPendingIntent(R.id.root, tapIntent(ctx, s, MarksWidget.class));
        themeMarks(v, Theme.get(s.theme()));
        long last = s.lastSync();
        v.setTextViewText(R.id.updated, last == 0 ? "" : "обн. " + DateTimeFormatter.ofPattern("H:mm")
                .format(Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault())));

        for (int i = 0; i < M_ROW.length; i++) {
            if (i < marks.size()) {
                Schedule.Mark m = marks.get(i);
                v.setViewVisibility(M_ROW[i], View.VISIBLE);
                v.setTextViewText(M_VAL[i], m.value);
                v.setInt(M_VAL[i], "setBackgroundResource", markBg(m.value));
                v.setTextViewText(M_SUB[i], Subjects.emoji(m.subject) + " " + Subjects.nice(m.subject));
                String info = shortDate(m.date);
                if (!m.form.isEmpty()) info += " · " + m.form;
                v.setTextViewText(M_INFO[i], info);
            } else {
                v.setViewVisibility(M_ROW[i], View.GONE);
            }
        }
        String empty = s.needLogin() && s.eventsJson() == null ? "Нажми, чтобы войти в аккаунт"
                : s.error() != null && marks.isEmpty() ? "⚠ " + s.error() : "Свежих оценок пока нет";
        v.setViewVisibility(R.id.marks_empty, marks.isEmpty() ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.marks_empty, empty);
        return v;
    }

    private static String shortDate(String iso) {
        try {
            LocalDate d = LocalDate.parse(iso.length() > 10 ? iso.substring(0, 10) : iso);
            LocalDate t = LocalDate.now();
            if (d.equals(t)) return "сегодня";
            if (d.equals(t.minusDays(1))) return "вчера";
            return DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("ru")).format(d).replace(".", "");
        } catch (Exception e) {
            return iso;
        }
    }

    private static int markBg(String v) {
        switch (v.trim()) {
            case "5": return R.drawable.mark_5;
            case "4": return R.drawable.mark_4;
            case "3": return R.drawable.mark_3;
            case "2": case "1": return R.drawable.mark_2;
            default: return R.drawable.mark_other;
        }
    }

    // ---------- Нажатия и таймер ----------

    private static PendingIntent tapIntent(Context ctx, Store s, Class<?> provider) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        if (s.needLogin()) {
            Intent i = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return PendingIntent.getActivity(ctx, 1, i, flags);
        }
        Intent i = new Intent(ctx, provider).setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(ctx, provider == LessonWidget.class ? 2 : 3, i, flags);
    }

    /** Перерисовать виджет, когда начнётся/закончится урок или наступит полночь. */
    private static void scheduleTick(Context ctx, long at) {
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        if (am == null) return;
        Intent i = new Intent(ctx, LessonWidget.class).setAction(ACTION_TICK);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 10, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long when = Math.max(at, System.currentTimeMillis() + 30_000);
        am.setWindow(AlarmManager.RTC, when, 60_000, pi);
    }
}
