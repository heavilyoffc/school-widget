package com.vibe.schoolwidget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

public class LessonWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        Render.updateAll(ctx);
        Sync.schedule(ctx);
        if (new Store(ctx).lastSync() == 0) Sync.now(ctx);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        handle(ctx, intent);
    }

    static void handle(Context ctx, Intent intent) {
        String a = intent.getAction();
        if (Render.ACTION_REFRESH.equals(a)) {
            Toast.makeText(ctx, "Обновляю расписание…", Toast.LENGTH_SHORT).show();
            Sync.now(ctx);
        } else if (Render.ACTION_TICK.equals(a)) {
            Render.updateAll(ctx);
        }
    }
}
