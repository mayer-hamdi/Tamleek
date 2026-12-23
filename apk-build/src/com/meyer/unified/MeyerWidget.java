package com.meyer.unified;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Static RemoteViews widget (no ListView/RemoteViewsService): robust on Samsung launchers. */
public class MeyerWidget extends AppWidgetProvider {
    public static final String ACTION_TOGGLE = "com.meyer.unified.WIDGET_TOGGLE";
    public static final String ACTION_CLICK = "com.meyer.unified.WIDGET_CLICK";
    public static final String ACTION_REFRESH = "com.meyer.unified.WIDGET_REFRESH";
    private static final int MAX_ROWS = 14;

    public static void updateAll(Context ctx) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(ctx);
            int[] ids = m.getAppWidgetIds(new ComponentName(ctx, MeyerWidget.class));
            for (int id : ids) update(ctx, m, id);
        } catch (Exception ignored) {}
    }
    static String secKey(String sec) {
        String[] keys = {"khalwa","sales","invest","brands","speech","reading","listen","work","content","gym","ideas","personal","review"};
        for (String k : keys) if (k.equals(sec)) return k;
        return "other";
    }
    static String accentFor(String sec) {
        switch (secKey(sec)) {
            case "khalwa": return "#F2C879"; case "sales": return "#8EB4F0";
            case "invest": return "#6FD3A7"; case "brands": return "#C4A6F2";
            case "speech": return "#F2A6C0"; case "reading": return "#F2B879";
            case "listen": return "#7AD1E8"; case "work": return "#A8C0D8";
            case "content": return "#E8A6F2"; case "gym": return "#F29B79";
            case "ideas": return "#F2E279"; case "personal": return "#A6E8C8";
            case "review": return "#B8C8F2"; default: return "#9FB3C8";
        }
    }
    static int drawableId(Context c, String n) {
        return c.getResources().getIdentifier(n, "drawable", c.getPackageName());
    }
    static int rid(Context c, String n) {
        return c.getResources().getIdentifier(n, "id", c.getPackageName());
    }
    private static PendingIntent openIntent(Context ctx, int req, String section, String taskId, String date) {
        Intent open = new Intent(ctx, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("section", section).putExtra("taskId", taskId).putExtra("date", date);
        return PendingIntent.getActivity(ctx, req, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static void update(Context ctx, AppWidgetManager m, int id) {
        try { updateInner(ctx, m, id); }
        catch (Exception e) {
            // Fallback: minimal static layout, never leave a broken/empty widget.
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
        Map<String, List<Integer>> groups = new LinkedHashMap<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject t = arr.optJSONObject(i); if (t == null) continue;
            if (t.optBoolean("done", false)) done++;
            String cat = t.optString("cat", ""); if (cat.isEmpty()) cat = "أخرى";
            List<Integer> g = groups.get(cat);
            if (g == null) { g = new ArrayList<>(); groups.put(cat, g); }
            g.add(i);
        }
        v.setTextViewText(rid(ctx, "widget_progress"),
                arr.length() == 0 ? "0/0" : done + "/" + arr.length() + " خلص");
        v.setViewVisibility(rid(ctx, "widget_empty"), arr.length() == 0 ? View.VISIBLE : View.GONE);
        try { v.setProgressBar(rid(ctx, "widget_progress_bar"), 100,
                arr.length() == 0 ? 0 : (done * 100 / arr.length()), false); } catch (Exception ignored) {}
        v.setOnClickPendingIntent(rid(ctx, "widget_title"), openIntent(ctx, 3000, "daily", "", ""));
        Intent add = new Intent(ctx, QuickAddActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(rid(ctx, "widget_add"),
                PendingIntent.getActivity(ctx, 3001, add,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        Intent ref = new Intent(ctx, MeyerWidget.class).setAction(ACTION_REFRESH);
        v.setOnClickPendingIntent(rid(ctx, "widget_refresh"),
                PendingIntent.getBroadcast(ctx, 3002, ref,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        int row = 0; int shownTasks = 0;
        outer:
        for (Map.Entry<String, List<Integer>> e : groups.entrySet()) {
            if (row >= MAX_ROWS) break;
            int gd = 0;
            for (int idx : e.getValue()) {
                JSONObject t = arr.optJSONObject(idx);
                if (t != null && t.optBoolean("done", false)) gd++;
            }
            // section header row: distinct tinted band + accent per section
            String sec = "other";
            if (!e.getValue().isEmpty()) {
                JSONObject first = arr.optJSONObject(e.getValue().get(0));
                if (first != null) sec = secKey(first.optString("sec", "other"));
            }
            String accent = accentFor(sec);
            v.setViewVisibility(rid(ctx, "row" + row), View.VISIBLE);
            v.setInt(rid(ctx, "row" + row), "setBackgroundResource", drawableId(ctx, "widget_sec_" + sec));
            v.setTextViewText(rid(ctx, "check" + row), "●");
            v.setTextColor(rid(ctx, "check" + row), Color.parseColor(accent));
            v.setTextViewText(rid(ctx, "task" + row), e.getKey() + "   " + gd + "/" + e.getValue().size());
            v.setTextColor(rid(ctx, "task" + row), Color.parseColor(accent));
            v.setOnClickPendingIntent(rid(ctx, "row" + row), openIntent(ctx, 3100 + row, "daily", "", ""));
            row++;
            for (int idx : e.getValue()) {
                if (row >= MAX_ROWS) break outer;
                JSONObject t = arr.optJSONObject(idx); if (t == null) continue;
                boolean isDone = t.optBoolean("done", false);
                String text = t.optString("text", "");
                if (t.optBoolean("carried", false) && !isDone) text = "↩ " + text;
                String tsec = secKey(t.optString("sec", "other"));
                v.setViewVisibility(rid(ctx, "row" + row), View.VISIBLE);
                v.setInt(rid(ctx, "row" + row), "setBackgroundResource", drawableId(ctx, "widget_task_" + tsec));
                v.setTextViewText(rid(ctx, "check" + row), isDone ? "☑" : "☐");
                v.setTextColor(rid(ctx, "check" + row), Color.parseColor(isDone ? "#6FD3A7" : accentFor(tsec)));
                v.setTextViewText(rid(ctx, "task" + row), text);
                v.setTextColor(rid(ctx, "task" + row), Color.parseColor(isDone ? "#7E93AB" : "#F2F6FC"));
                Intent tog = new Intent(ctx, MeyerWidget.class).setAction(ACTION_TOGGLE)
                        .putExtra("index", idx);
                v.setOnClickPendingIntent(rid(ctx, "check" + row),
                        PendingIntent.getBroadcast(ctx, 4000 + idx, tog,
                                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
                v.setOnClickPendingIntent(rid(ctx, "task" + row),
                        openIntent(ctx, 5000 + idx, t.optString("section", "daily"),
                                t.optString("id", ""), t.optString("date", "")));
                row++; shownTasks++;
            }
        }
        if (arr.length() > shownTasks && row > 0) {
            int last = Math.min(row, MAX_ROWS) - 1;
            v.setViewVisibility(rid(ctx, "row" + last), View.VISIBLE);
            v.setTextViewText(rid(ctx, "check" + last), "…");
            v.setTextViewText(rid(ctx, "task" + last),
                    "+" + (arr.length() - shownTasks + 1) + " مهام تانية — دوس افتح التطبيق");
            v.setTextColor(rid(ctx, "task" + last), Color.parseColor("#9FB3C8"));
            v.setOnClickPendingIntent(rid(ctx, "row" + last), openIntent(ctx, 3200, "daily", "", ""));
        }
        for (int i = row; i < MAX_ROWS; i++)
            v.setViewVisibility(rid(ctx, "row" + i), View.GONE);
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
        try {
            String action = intent.getAction();
            if (ACTION_REFRESH.equals(action)) updateAll(ctx);
            else if (ACTION_TOGGLE.equals(action)) toggle(ctx, intent.getIntExtra("index", -1));
            else if (ACTION_CLICK.equals(action)) {
                Intent open = new Intent(ctx, MainActivity.class)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        .putExtra("section", intent.getStringExtra("section"))
                        .putExtra("taskId", intent.getStringExtra("taskId"))
                        .putExtra("date", intent.getStringExtra("date"));
                ctx.startActivity(open);
            }
        } catch (Exception ignored) {}
    }
    @Override public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(ctx, m, id);
    }
    @Override public void onEnabled(Context ctx) { updateAll(ctx); }
}
