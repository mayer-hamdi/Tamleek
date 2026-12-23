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

/** Static RemoteViews widget, our colours only (black + baby blue).
 *  No ListView/RemoteViewsService (that failed to add on Samsung): paging
 *  with up/down buttons instead of collection scrolling. */
public class MeyerWidget extends AppWidgetProvider {
    public static final String ACTION_TOGGLE = "com.meyer.unified.WIDGET_TOGGLE";
    public static final String ACTION_CLICK = "com.meyer.unified.WIDGET_CLICK";
    public static final String ACTION_REFRESH = "com.meyer.unified.WIDGET_REFRESH";
    public static final String ACTION_PAGE = "com.meyer.unified.WIDGET_PAGE";
    private static final int PAGE_ROWS = 6;

    public static void updateAll(Context ctx) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(ctx);
            int[] ids = m.getAppWidgetIds(new ComponentName(ctx, MeyerWidget.class));
            for (int id : ids) update(ctx, m, id);
        } catch (Exception ignored) {}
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

        // Flat list: section header + its tasks, then page through it.
        List<int[]> flat = new ArrayList<>(); // {kind:0 header/1 task, taskIndex, groupDone, groupSize}
        List<String> flatText = new ArrayList<>();
        for (Map.Entry<String, List<Integer>> e : groups.entrySet()) {
            int gd = 0;
            for (int idx : e.getValue()) {
                JSONObject t = arr.optJSONObject(idx);
                if (t != null && t.optBoolean("done", false)) gd++;
            }
            flat.add(new int[]{0, -1, gd, e.getValue().size()});
            flatText.add(e.getKey());
            for (int idx : e.getValue()) { flat.add(new int[]{1, idx, 0, 0}); flatText.add(""); }
        }
        int pages = Math.max(1, (flat.size() + PAGE_ROWS - 1) / PAGE_ROWS);
        int page = p.getInt("widget_page", 0);
        if (page >= pages) page = pages - 1;
        if (page < 0) page = 0;
        p.edit().putInt("widget_page", page).apply();
        v.setViewVisibility(rid(ctx, "widget_pager"), arr.length() == 0 ? View.GONE : View.VISIBLE);
        v.setTextViewText(rid(ctx, "widget_page_label"), (page + 1) + " / " + pages);
        for (int dir = -1; dir <= 1; dir += 2) {
            Intent pg = new Intent(ctx, MeyerWidget.class).setAction(ACTION_PAGE)
                    .putExtra("dir", dir);
            v.setOnClickPendingIntent(rid(ctx, dir < 0 ? "widget_page_up" : "widget_page_down"),
                    PendingIntent.getBroadcast(ctx, dir < 0 ? 3003 : 3004, pg,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }
        float dens = ctx.getResources().getDisplayMetrics().density;
        int row = 0;
        for (int i = page * PAGE_ROWS; i < Math.min(flat.size(), (page + 1) * PAGE_ROWS); i++, row++) {
            int[] item = flat.get(i);
            int rowId = rid(ctx, "row" + row), checkId = rid(ctx, "check" + row), taskId = rid(ctx, "task" + row);
            v.setViewVisibility(rowId, View.VISIBLE);
            if (item[0] == 0) {
                // section header: small baby-blue label + divider, no card
                v.setInt(rowId, "setBackgroundResource", drawableId(ctx, "widget_sec_header"));
                v.setViewPadding(rowId, (int)(10*dens), (int)(10*dens), (int)(6*dens), (int)(4*dens));
                v.setTextViewText(checkId, "●");
                v.setTextColor(checkId, Color.parseColor("#8EB4F0"));
                v.setTextViewTextSize(checkId, 2, 12);
                v.setTextViewText(taskId, flatText.get(i) + "   " + item[2] + "/" + item[3]);
                v.setTextColor(taskId, Color.parseColor("#8EB4F0"));
                v.setTextViewTextSize(taskId, 2, 14);
                v.setOnClickPendingIntent(rowId, openIntent(ctx, 3100 + row, "daily", "", ""));
                v.setOnClickPendingIntent(checkId, openIntent(ctx, 3100 + row, "daily", "", ""));
                v.setOnClickPendingIntent(taskId, openIntent(ctx, 3100 + row, "daily", "", ""));
            } else {
                int idx = item[1];
                JSONObject t = arr.optJSONObject(idx); if (t == null) continue;
                boolean isDone = t.optBoolean("done", false);
                String text = t.optString("text", "");
                if (t.optBoolean("carried", false) && !isDone) text = "↩ " + text;
                v.setInt(rowId, "setBackgroundResource", drawableId(ctx, "widget_row_bg"));
                v.setViewPadding(rowId, (int)(10*dens), (int)(6*dens), (int)(6*dens), (int)(6*dens));
                v.setTextViewText(checkId, isDone ? "☑" : "☐");
                v.setTextColor(checkId, Color.parseColor("#8EB4F0"));
                v.setTextViewTextSize(checkId, 2, 27);
                v.setTextViewText(taskId, text);
                v.setTextColor(taskId, Color.parseColor(isDone ? "#9AAABB" : "#FFFFFF"));
                v.setTextViewTextSize(taskId, 2, 17);
                Intent tog = new Intent(ctx, MeyerWidget.class).setAction(ACTION_TOGGLE)
                        .putExtra("index", idx);
                v.setOnClickPendingIntent(checkId,
                        PendingIntent.getBroadcast(ctx, 4000 + idx, tog,
                                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
                v.setOnClickPendingIntent(taskId,
                        openIntent(ctx, 5000 + idx, t.optString("section", "daily"),
                                t.optString("id", ""), t.optString("date", "")));
                v.setOnClickPendingIntent(rowId,
                        openIntent(ctx, 5000 + idx, t.optString("section", "daily"),
                                t.optString("id", ""), t.optString("date", "")));
            }
        }
        for (int i = row; i < PAGE_ROWS; i++)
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
            else if (ACTION_PAGE.equals(action)) {
                SharedPreferences p = ctx.getSharedPreferences("meyer_widget", Context.MODE_PRIVATE);
                int page = p.getInt("widget_page", 0) + intent.getIntExtra("dir", 0);
                if (page < 0) page = 0;
                p.edit().putInt("widget_page", page).apply();
                updateAll(ctx);
            }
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
