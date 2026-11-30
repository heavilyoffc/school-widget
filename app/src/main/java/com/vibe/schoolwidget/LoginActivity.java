package com.vibe.schoolwidget;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.util.UUID;

/**
 * Вход на официальной странице authedu.mosreg.ru внутри приложения.
 * Пароль вводится на сайте школы — приложение его не видит и не хранит.
 * После входа сайт перенаправляет на dnevnik-mes://authRegionRedirect?code=…,
 * мы перехватываем код и меняем его на токен.
 */
public class LoginActivity extends Activity {
    static final String EXTRA_ESIA = "esia";

    private String state;
    private boolean done;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        state = UUID.randomUUID().toString();

        WebView web = new WebView(this);
        setContentView(web);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return intercept(req.getUrl());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                // Запасной путь: если сайт вместо редиректа просто положил токен в cookie.
                if (done) return;
                String token = cookieToken("https://authedu.mosreg.ru");
                if (token == null) token = cookieToken("https://myschool.mosreg.ru");
                if (token != null && url != null && !url.contains("/auth/")) {
                    finishWithToken(token);
                }
            }
        });

        boolean esia = getIntent().getBooleanExtra(EXTRA_ESIA, false);
        web.loadUrl(esia ? Api.esiaUrl(state) : Api.loginUrl(state));
    }

    private boolean intercept(Uri uri) {
        if (uri == null || !"dnevnik-mes".equals(uri.getScheme())) return false;
        if (done) return true;
        String code = uri.getQueryParameter("code");
        if (code == null) {
            Toast.makeText(this, "Вход не завершён, попробуй ещё раз", Toast.LENGTH_LONG).show();
            finish();
            return true;
        }
        done = true;
        new Thread(() -> {
            try {
                String token = Api.exchangeCode(code, state);
                ui.post(() -> finishWithToken(token));
            } catch (Exception e) {
                ui.post(() -> {
                    Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
                    finish();
                });
            }
        }).start();
        return true;
    }

    private void finishWithToken(String token) {
        done = true;
        Store s = new Store(this);
        s.logout();          // сбросить старый профиль/кэш
        s.setToken(token);
        s.setNeedLogin(false);
        Toast.makeText(this, "Готово! Загружаю расписание…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            Sync.run(getApplicationContext());
            Sync.schedule(getApplicationContext());
        }).start();
        setResult(RESULT_OK);
        finish();
    }

    private static String cookieToken(String url) {
        String c = CookieManager.getInstance().getCookie(url);
        if (c == null) return null;
        for (String part : c.split(";")) {
            String p = part.trim();
            if (p.startsWith("aupd_token=")) {
                String t = p.substring("aupd_token=".length());
                return t.length() > 20 ? t : null;
            }
        }
        return null;
    }
}
