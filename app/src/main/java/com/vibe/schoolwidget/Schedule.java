package com.vibe.schoolwidget;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Разбор расписания и оценок из кэша + выбор «следующего урока». */
final class Schedule {
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("H:mm", Locale.ROOT);
    private static final String[] WEEKDAYS = {
            "в понедельник", "во вторник", "в среду", "в четверг",
            "в пятницу", "в субботу", "в воскресенье"};

    static final class Lesson {
        final ZonedDateTime start, end;
        final String name, room;
        Lesson(ZonedDateTime start, ZonedDateTime end, String name, String room) {
            this.start = start; this.end = end; this.name = name; this.room = room;
        }
        String startText() { return start.format(HM); }
        String timeRange() { return start.format(HM) + " – " + end.format(HM); }
        boolean sameDay(Lesson o) { return start.toLocalDate().equals(o.start.toLocalDate()); }
    }

    static final class Mark {
        final String value, subject, date, form;
        final String sortKey;
        Mark(String value, String subject, String date, String form, String sortKey) {
            this.value = value; this.subject = subject; this.date = date; this.form = form; this.sortKey = sortKey;
        }
    }

    /** Что показать на виджете в данный момент. */
    static final class Now {
        Lesson main;            // текущий или следующий урок
        boolean ongoing;        // урок идёт прямо сейчас
        String when = "";       // «Сегодня», «Завтра», «в среду», «идёт сейчас»
        final List<Lesson> after = new ArrayList<>(); // дальше в тот же день
        long nextChangeAt;      // когда перерисовать
    }

    static List<Lesson> lessons(String json) {
        List<Lesson> list = new ArrayList<>();
        if (json == null) return list;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject e = arr.getJSONObject(i);
                if (e.optBoolean("cancelled", false)) continue;
                if (e.optBoolean("is_all_day", false)) continue;
                String name = str(e, "subject_name");
                if (name.isEmpty()) name = str(e, "title");
                if (name.isEmpty()) continue;
                ZonedDateTime st = parse(e.optString("start_at"));
                ZonedDateTime en = parse(e.optString("finish_at"));
                if (st == null || en == null) continue;
                String room = str(e, "room_number");
                if (room.isEmpty()) room = str(e, "room_name");
                list.add(new Lesson(st, en, name.trim(), room.trim()));
            }
        } catch (Exception ignored) {
        }
        Collections.sort(list, (a, b) -> a.start.compareTo(b.start));
        return list;
    }

    static List<Mark> marks(String json) {
        List<Mark> list = new ArrayList<>();
        if (json == null) return list;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.getJSONObject(i);
                String v = str(m, "value");
                if (v.isEmpty()) continue;
                String date = str(m, "date");
                String key = date + " " + str(m, "created_at") + " " + str(m, "updated_at");
                list.add(new Mark(v, str(m, "subject_name"), date, str(m, "control_form_name"), key));
            }
        } catch (Exception ignored) {
        }
        Collections.sort(list, (a, b) -> b.sortKey.compareTo(a.sortKey));
        return list;
    }

    static Now pick(List<Lesson> lessons, ZonedDateTime now) {
        Now r = new Now();
        long nowMs = now.toInstant().toEpochMilli();
        long next = startOfNextDay(now);
        for (Lesson l : lessons) {
            long s = l.start.toInstant().toEpochMilli(), e = l.end.toInstant().toEpochMilli();
            if (s > nowMs) next = Math.min(next, s);
            if (e > nowMs) next = Math.min(next, e);
            if (r.main == null && e > nowMs) {
                r.main = l;
                r.ongoing = s <= nowMs;
            }
        }
        r.nextChangeAt = next;
        if (r.main == null) return r;

        boolean started = false;
        for (Lesson l : lessons) {
            if (l == r.main) { started = true; continue; }
            if (started && l.sameDay(r.main) && r.after.size() < 3) r.after.add(l);
        }

        LocalDate d = r.main.start.withZoneSameInstant(now.getZone()).toLocalDate();
        LocalDate today = now.toLocalDate();
        if (r.ongoing) r.when = "Идёт сейчас";
        else if (d.equals(today)) r.when = "Сегодня";
        else if (d.equals(today.plusDays(1))) r.when = "Завтра";
        else {
            String w = WEEKDAYS[d.getDayOfWeek().getValue() - 1];
            r.when = Character.toUpperCase(w.charAt(0)) + w.substring(1);
        }
        return r;
    }

    private static long startOfNextDay(ZonedDateTime now) {
        return now.toLocalDate().plusDays(1).atStartOfDay(now.getZone()).toInstant().toEpochMilli() + 1000;
    }

    static ZonedDateTime parse(String s) {
        if (s == null || s.isEmpty()) return null;
        ZoneId zone = ZoneId.systemDefault();
        try {
            return OffsetDateTime.parse(s).atZoneSameInstant(zone);
        } catch (Exception ignored) {
        }
        try {
            String t = s.replace(' ', 'T');
            if (t.length() > 19) t = t.substring(0, 19);
            return LocalDateTime.parse(t).atZone(zone);
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String str(JSONObject o, String key) {
        if (o.isNull(key)) return "";
        return o.optString(key, "");
    }
}
