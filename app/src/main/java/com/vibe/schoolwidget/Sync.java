package com.vibe.schoolwidget;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;

/** Загрузка расписания и оценок + планирование фонового обновления. */
final class Sync {
    private static final int JOB_PERIODIC = 1;
    private static final int JOB_NOW = 2;

    private Sync() {}

    private interface Call { Api.Resp run(String token) throws Exception; }

    /** Синхронно загружает данные. Возвращает null при успехе или текст ошибки. */
    static synchronized String run(Context ctx) {
        Store s = new Store(ctx);
        String result;
        try {
            if (s.token() == null) {
                s.setNeedLogin(true);
                result = "Нужно войти в аккаунт";
            } else {
                result = doSync(s);
            }
        } catch (Exception e) {
            result = "Нет связи с сервером: " + e.getClass().getSimpleName();
        }
        if (result != null) s.setError(result);
        Render.updateAll(ctx);
        return result;
    }

    private static String doSync(Store s) throws Exception {
        if (s.personGuid() == null || s.studentId() == 0) {
            Api.Resp r = call(s, Api::profile);
            if (r == null) return loginExpired(s);
            if (!r.ok()) return "Ошибка профиля (HTTP " + r.code + ")";
            JSONArray children = new JSONObject(r.body).getJSONArray("children");
            if (children.length() == 0) return "В профиле нет ученика";
            JSONObject ch = children.getJSONObject(0);
            s.setProfile(ch.getString("contingent_guid"), ch.getLong("id"),
                    ch.optString("first_name", ""), ch.optString("class_name", ""));
        }

        LocalDate today = LocalDate.now();
        String from = today.toString();
        String to = today.plusDays(8).toString();
        final String guid = s.personGuid();
        Api.Resp ev = call(s, t -> Api.events(t, guid, from, to));
        if (ev == null) return loginExpired(s);
        if (!ev.ok()) return "Ошибка расписания (HTTP " + ev.code + ")";
        JSONArray events = new JSONObject(ev.body).optJSONArray("response");
        if (events == null) events = new JSONArray();

        final long sid = s.studentId();
        JSONArray marks = new JSONArray();
        Api.Resp mr = call(s, t -> Api.marks(t, sid, today.minusDays(40).toString(), today.toString()));
        if (mr != null && mr.ok()) {
            JSONArray p = new JSONObject(mr.body).optJSONArray("payload");
            if (p != null) marks = p;
        } else if (mr == null) {
            return loginExpired(s);
        }

        s.saveData(events.toString(), marks.toString());
        s.setNeedLogin(false);
        return null;
    }

    /** Выполняет запрос; при 401 пробует продлить токен и повторить. null = токен умер. */
    private static Api.Resp call(Store s, Call c) throws Exception {
        Api.Resp r = c.run(s.token());
        if (!r.unauthorized()) return r;
        String fresh = Api.refresh(s.token());
        if (fresh == null) return null;
        s.setToken(fresh);
        r = c.run(fresh);
        return r.unauthorized() ? null : r;
    }

    private static String loginExpired(Store s) {
        s.setNeedLogin(true);
        return "Сессия истекла — войди заново";
    }

    /** Периодическое обновление раз в час, когда есть интернет. */
    static void schedule(Context ctx) {
        JobScheduler js = ctx.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(JOB_PERIODIC) != null) return;
        js.schedule(new JobInfo.Builder(JOB_PERIODIC, new ComponentName(ctx, SyncJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(60L * 60 * 1000, 15L * 60 * 1000)
                .setPersisted(true)
                .build());
    }

    /** Обновить как можно скорее (по нажатию на виджет). */
    static void now(Context ctx) {
        JobScheduler js = ctx.getSystemService(JobScheduler.class);
        if (js == null) return;
        js.schedule(new JobInfo.Builder(JOB_NOW, new ComponentName(ctx, SyncJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setOverrideDeadline(5000)
                .build());
    }

    static void cancelAll(Context ctx) {
        JobScheduler js = ctx.getSystemService(JobScheduler.class);
        if (js != null) js.cancelAll();
    }
}
