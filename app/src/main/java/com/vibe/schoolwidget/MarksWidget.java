package com.vibe.schoolwidget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;

public class MarksWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        Render.updateAll(ctx);
        Sync.schedule(ctx);
        if (new Store(ctx).lastSync() == 0) Sync.now(ctx);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        LessonWidget.handle(ctx, intent);
    }
}
