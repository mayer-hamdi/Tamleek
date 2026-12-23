package com.meyer.unified;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Calendar;
import java.util.concurrent.TimeUnit;

public class MeyerWidget extends AppWidgetProvider {
    public static final String ACTION_TOGGLE = "com.meyer.unified.WIDGET_TOGGLE";
    public static final String ACTION_CLICK = "com.meyer.unified.WIDGET_CLICK";

    public static void updateAll(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        int[] ids = m.getAppWidgetIds(new ComponentName(ctx, MeyerWidget.class));
        for (int id : ids) update(ctx, m, id);
        if (ids.length > 0) m.notifyAppWidgetViewDataChanged(ids, rid(ctx, "widget_list"));
    }

    static int rid(Context c, String n) {
        return c.getResources().getIdentifier(n, "id", c.getPackageName());
    }

    static void update(Context ctx, AppWidgetManager m, int id) {
        String pkg = ctx.getPackageName();
        RemoteViews v = new RemoteViews(pkg,
                ctx.getResources().getIdentifier("widget_meyer", "layout", pkg));

        Calendar start = Calendar.getInstance();
        start.set(2026, 11, 23, 0, 0, 0); start.set(Calendar.MILLISECOND, 0);
        Calendar now = Calendar.getInstance();
        now.set(Calendar.HOUR_OF_DAY, 0); now.set(Calendar.MINUTE, 0);
        now.set(Calendar.SECOND, 0); now.set(Calendar.MILLISECOND, 0);
        long day = TimeUnit.MILLISECONDS.toDays(now.getTimeInMillis() - start.getTimeInMillis()) + 1;
        v.setTextViewText(rid(ctx, "widget_day"),
                day < 1 ? "مهام النهاردة · الرود ماب تبدأ 23 ديسمبر 2026"
                        : "مهام النهاردة · يوم " + day + " من 742" + (day <= 28 ? " · تدريبات عملية" : ""));

        SharedPreferences p = ctx.getSharedPreferences("meyer_widget", Context.MODE_PRIVATE);
        JSONArray arr;
        try { arr = new JSONArray(p.getString("tasks_json", "[]")); }
        catch (Exception e) { arr = new JSONArray(); }
        int done = 0;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject t = arr.optJSONObject(i);
            if (t != null && t.optBoolean("done", false)) done++;
        }
        v.setTextViewText(rid(ctx, "widget_progress"),
                arr.length() == 0 ? "0/0" : done + "/" + arr.length() + " خلص");

        Intent svc = new Intent(ctx, WidgetService.class)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
        v.setRemoteAdapter(rid(ctx, "widget_list"), svc);
        v.setEmptyView(rid(ctx, "widget_list"), rid(ctx, "widget_empty"));

        Intent click = new Intent(ctx, MeyerWidget.class).setAction(ACTION_CLICK);
        PendingIntent template = PendingIntent.getBroadcast(ctx, 4000, click,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        v.setPendingIntentTemplate(rid(ctx, "widget_list"), template);

        Intent home = new Intent(ctx, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(rid(ctx, "widget_title"),
                PendingIntent.getActivity(ctx, 3000, home,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(id, v);
    }

    private void toggle(Context ctx, int idx) {
        if (idx < 0) return;
        SharedPreferences p = ctx.getSharedPreferences("meyer_widget", Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(p.getString("tasks_json", "[]"));
            if (idx >= arr.length()) return;
            JSONObject t = arr.getJSONObject(idx);
            boolean done = !t.optBoolean("done", false);
            t.put("done", done);
            JSONArray pending;
            try { pending = new JSONArray(p.getString("pending", "[]")); }
            catch (Exception e) { pending = new JSONArray(); }
            JSONObject act = new JSONObject();
            act.put("src", t.optString("src", "daily"));
            act.put("date", t.optString("date", ""));
            act.put("id", t.optString("id", ""));
            act.put("done", done);
            pending.put(act);
            p.edit().putString("tasks_json", arr.toString())
                    .putString("pending", pending.toString()).apply();
        } catch (Exception ignored) {}
        updateAll(ctx);
    }

    @Override public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        String action = intent.getAction();
        if (ACTION_TOGGLE.equals(action)) {
            toggle(ctx, intent.getIntExtra("index", -1));
        } else if (ACTION_CLICK.equals(action)) {
            String kind = intent.getStringExtra("kind");
            if ("toggle".equals(kind)) {
                toggle(ctx, intent.getIntExtra("index", -1));
            } else {
                Intent open = new Intent(ctx, MainActivity.class)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        .putExtra("section", intent.getStringExtra("section"))
                        .putExtra("taskId", intent.getStringExtra("taskId"))
                        .putExtra("date", intent.getStringExtra("date"));
                ctx.startActivity(open);
            }
        }
    }

    @Override public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(ctx, m, id);
        m.notifyAppWidgetViewDataChanged(ids, rid(ctx, "widget_list"));
    }
}
