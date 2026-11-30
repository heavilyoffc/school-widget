package com.vibe.schoolwidget;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Внутренний API «Моей школы» (Московская область, authedu.mosreg.ru).
 * Официального публичного API нет — адреса взяты из открытого приложения OctoDiary.
 */
final class Api {
    static final String BASE = "https://authedu.mosreg.ru/";
    static final String REDIRECT = "dnevnik-mes://authRegionRedirect";

    static String loginUrl(String state) {
        return BASE + "v3/auth/kauth/login?redirect_url=" + REDIRECT + "&state=" + state;
    }

    static String esiaUrl(String state) {
        return BASE + "v3/auth/esia/login?redirect_url=" + REDIRECT + "&state=" + state;
    }

    static final class Resp {
        final int code;
        final String body;
        Resp(int code, String body) { this.code = code; this.body = body; }
        boolean ok() { return code >= 200 && code < 300; }
        boolean unauthorized() { return code == 401 || code == 403; }
    }

    /** Обмен кода из редиректа на токен. */
    static String exchangeCode(String code, String state) throws IOException {
        Resp r = request(BASE + "v3/auth/token?code=" + enc(code) + "&state=" + enc(state), null);
        if (!r.ok()) throw new IOException("Не удалось получить токен (HTTP " + r.code + ")");
        try {
            return new JSONObject(r.body).getString("token");
        } catch (Exception e) {
            throw new IOException("Неожиданный ответ сервера при входе");
        }
    }

    /** Продление токена. Возвращает новый токен или null. */
    static String refresh(String token) {
        try {
            Resp r = request(BASE + "v2/token/refresh", new String[][]{
                    {"Authorization", "Bearer " + token}});
            if (!r.ok()) return null;
            String b = r.body.trim();
            if (b.startsWith("{")) b = new JSONObject(b).optString("token", "");
            b = b.replace("\"", "").trim();
            return b.length() > 20 ? b : null;
        } catch (Exception e) {
            return null;
        }
    }

    static Resp profile(String token) throws IOException {
        return request(BASE + "api/family/mobile/v1/profile", new String[][]{
                {"auth-token", token},
                {"X-Mes-Subsystem", "familymp"}});
    }

    static Resp events(String token, String guid, String from, String to) throws IOException {
        return request(BASE + "api/eventcalendar/v1/api/events?person_ids=" + enc(guid)
                + "&begin_date=" + from + "&end_date=" + to + "&expand=marks", new String[][]{
                {"Authorization", "Bearer " + token},
                {"X-Mes-Subsystem", "familymp"},
                {"X-Mes-Role", "student"},
                {"Client-Type", "diary-mobile"}});
    }

    static Resp marks(String token, long studentId, String from, String to) throws IOException {
        return request(BASE + "api/family/mobile/v1/marks?student_id=" + studentId
                + "&from=" + from + "&to=" + to, new String[][]{
                {"auth-token", token},
                {"X-Mes-Subsystem", "familymp"}});
    }

    private static Resp request(String url, String[][] headers) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "SchoolWidget/1.0 (Android)");
            if (headers != null) for (String[] h : headers) c.setRequestProperty(h[0], h[1]);
            int code = c.getResponseCode();
            InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            return new Resp(code, is == null ? "" : read(is));
        } finally {
            c.disconnect();
        }
    }

    private static String read(InputStream is) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
        is.close();
        return out.toString(StandardCharsets.UTF_8.name());
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }
}
