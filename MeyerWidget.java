package com.meyer.unified;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Calendar;
import java.util.concurrent.TimeUnit;

/** Scrollable collection widget (ListView + RemoteViewsService), our colours
 *  only (black + baby blue). Root cause of the earlier Samsung
 *  "Couldn't add widget": WidgetService existed but was never declared in
 *  the manifest and the layout had no ListView. Both are fixed; the service
 *  is declared with BIND_REMOTEVIEWS permission and the adapter intent has
 *  a unique data URI per widget id. */
public class MeyerWidget extends AppWidgetProvider {
    public static final String ACTION_ITEM = "com.meyer.unified.WIDGET_ITEM";
    public static final String ACTION_REFRESH = "com.meyer.unified.WIDGET_REFRESH";

    public static void updateAll(Context ctx) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(ctx);
            int[] ids = m.getAppWidgetIds(new ComponentName(ctx, MeyerWidget.class));
            for (int id : ids) update(ctx, m, id);
            if (ids.length > 0)
                m.notifyAppWidgetViewDataChanged(ids, rid(ctx, "widget_list"));
        } catch (Exception ignored) {}
    }
    /** Logical day starts 06:00: before 6am it is still yesterday. */
    static Calendar logicalNow() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.HOUR_OF_DAY, -6);
        return c;
    }
    static String logicalTodayIso() {
        Calendar c = logicalNow();
        return String.format(java.util.Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH));
    }
    static int rid(Context c, String n) {
        return c.getResources().getIdentifier(n, "id", c.getPackageName());
    }
    private static PendingIntent openIntent(Context ctx, int req, String section, String taskId, String date) {
        Intent open = new Intent(ctx, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                // Unique data URI: PendingIntent equality ignores extras, so
                // without this different destinations can collapse into one.
                .setData(Uri.parse("meyerlife://open/" + req + "/"
                        + Uri.encode(section == null ? "" : section) + "/"
                        + Uri.encode(taskId == null ? "" : taskId)))
                .putExtra("section", section).putExtra("taskId", taskId).putExtra("date", date);
        return PendingIntent.getActivity(ctx, req, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static void update(Context ctx, AppWidgetManager m, int id) {
        try { updateInner(ctx, m, id); }
        catch (Exception e) {
            try {
                RemoteViews v = new RemoteViews(ctx.getPackageName(),
                        ctx.getResources().getIdentifier("widget_meyer", "layout", ctx.getPackageName()));
                v.setTextViewText(rid(ctx, "widget_title"), "🔑 Meyer Life");
                v.setTextViewText(rid(ctx, "widget_day"), "مهام النهاردة — دوس افتح التطبيق");
                v.setViewVisibility(rid(ctx, "widget_empty"), View.VISIBLE);
                v.setOnClickPendingIntent(rid(ctx, "widget_root"),
                        openIntent(ctx, 3000, "daily", "", ""));
                m.updateAppWidget(id, v);
            } catch (Exception ignored) {}
        }
    }
    private static void updateInner(Context ctx, AppWidgetManager m, int id) {
        String pkg = ctx.getPackageName();
        RemoteViews v = new RemoteViews(pkg,
                ctx.getResources().getIdentifier("widget_meyer", "layout", pkg));
        Calendar start = Calendar.getInstance();
        start.set(2026, 11, 30, 0, 0, 0); start.set(Calendar.MILLISECOND, 0);
        Calendar now = logicalNow();
        now.set(Calendar.HOUR_OF_DAY, 0); now.set(Calendar.MINUTE, 0);
        now.set(Calendar.SECOND, 0); now.set(Calendar.MILLISECOND, 0);
        long day = TimeUnit.MILLISECONDS.toDays(now.getTimeInMillis() - start.getTimeInMillis()) + 1;
        v.setTextViewText(rid(ctx, "widget_day"),
                day < 1 ? "مهام النهاردة · الرود ماب تبدأ 30 ديسمبر 2026"
                        : "مهام النهاردة · يوم " + day + " من 742" + (day <= 28 ? " · تدريبات عملية" : ""));
        SharedPreferences p = ctx.getSharedPreferences("meyer_widget", Context.MODE_PRIVATE);
        JSONArray arr;
        try { arr = new JSONArray(p.getString("tasks_json", "[]")); }
        catch (Exception e) { arr = new JSONArray(); }
        String logicalToday = logicalTodayIso();
        // Payload holds 14 days; count only logical today's slice so the
        // widget rolls to the new day at 06:00 without opening the app.
        int done = 0, totalToday = 0;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject t = arr.optJSONObject(i);
            if (t == null) continue;
            String td = t.optString("date", "");
            if (!td.isEmpty() && !logicalToday.equals(td)) continue;
            totalToday++;
            if (t.optBoolean("done", false)) done++;
        }
        v.setTextViewText(rid(ctx, "widget_progress"),
                totalToday == 0 ? "0/0" : done + "/" + totalToday + " خلص");
        try { v.setProgressBar(rid(ctx, "widget_progress_bar"), 100,
                totalToday == 0 ? 0 : (done * 100 / totalToday), false); } catch (Exception ignored) {}
        v.setOnClickPendingIntent(rid(ctx, "widget_title"), openIntent(ctx, 3000, "daily", "", ""));
        v.setOnClickPendingIntent(rid(ctx, "widget_day"), openIntent(ctx, 3003, "daily", "", ""));
        v.setOnClickPendingIntent(rid(ctx, "widget_progress"), openIntent(ctx, 3004, "daily", "", ""));
        v.setOnClickPendingIntent(rid(ctx, "widget_empty"), openIntent(ctx, 3005, "daily", "", ""));
        Intent add = new Intent(ctx, QuickAddActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(rid(ctx, "widget_add"),
                PendingIntent.getActivity(ctx, 3001, add,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        Intent ref = new Intent(ctx, MeyerWidget.class).setAction(ACTION_REFRESH);
        v.setOnClickPendingIntent(rid(ctx, "widget_refresh"),
                PendingIntent.getBroadcast(ctx, 3002, ref,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        // Scrollable list adapter. Unique data URI per widget id so each
        // widget instance gets its own factory (required on Samsung/OneUI).
        Intent svc = new Intent(ctx, WidgetService.class);
        svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
        v.setRemoteAdapter(rid(ctx, "widget_list"), svc);
        v.setEmptyView(rid(ctx, "widget_list"), rid(ctx, "widget_empty"));

        // One mutable DIRECT-ACTIVITY template; each row fills in
        // kind/index/section/taskId/date. The old broadcast template +
        // startActivity() from the receiver is blocked by Android 12+/
        // Samsung background activity-launch restrictions (tap did nothing).
        Intent item = new Intent(ctx, WidgetActionActivity.class)
                .setAction(ACTION_ITEM)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent template = PendingIntent.getActivity(ctx, 3100, item,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        v.setPendingIntentTemplate(rid(ctx, "widget_list"), template);
        m.updateAppWidget(id, v);
        m.notifyAppWidgetViewDataChanged(id, rid(ctx, "widget_list"));
    }
    static void toggleTask(Context ctx, int idx) {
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
        try {
            String action = intent.getAction();
            if (ACTION_REFRESH.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                    || Intent.ACTION_BOOT_COMPLETED.equals(action)) { updateAll(ctx); scheduleDayRoll(ctx); }
            else if (ACTION_ITEM.equals(action)) {
                if ("toggle".equals(intent.getStringExtra("kind")))
                    toggleTask(ctx, intent.getIntExtra("index", -1));
                else {
                    Intent open = new Intent(ctx, MainActivity.class)
                            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            .putExtra("section", intent.getStringExtra("section"))
                            .putExtra("taskId", intent.getStringExtra("taskId"))
                            .putExtra("date", intent.getStringExtra("date"));
                    ctx.startActivity(open);
                }
            }
        } catch (Exception ignored) {}
    }
    @Override public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(ctx, m, id);
        scheduleDayRoll(ctx);
    }
    /** Wake at next 06:00 so the widget rolls to the new logical day
     *  itself (updatePeriodMillis alone can lag up to 30 minutes). */
    static void scheduleDayRoll(Context ctx) {
        try {
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 6); c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 5); c.set(Calendar.MILLISECOND, 0);
            if (c.getTimeInMillis() <= System.currentTimeMillis())
                c.add(Calendar.DAY_OF_YEAR, 1);
            Intent ref = new Intent(ctx, MeyerWidget.class).setAction(ACTION_REFRESH);
            PendingIntent pi = PendingIntent.getBroadcast(ctx, 3002, ref,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    c.getTimeInMillis(), pi);
        } catch (Exception ignored) {}
    }
    @Override public void onEnabled(Context ctx) { updateAll(ctx); scheduleDayRoll(ctx); }
}
