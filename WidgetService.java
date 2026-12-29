package com.meyer.unified;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Scrollable widget list: tasks grouped under clear section headers. */
public class WidgetService extends RemoteViewsService {
    @Override public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext());
    }

    static class Row {
        boolean header;
        String name;          // section name (header)
        int done, total;      // header counters
        int index;            // task index in tasks_json (task)
        JSONObject task;      // task payload
        String cat, text;     // resolved section + clean text
    }

    static class Factory implements RemoteViewsFactory {
        private final Context ctx;
        private final List<Row> rows = new ArrayList<>();

        Factory(Context ctx) { this.ctx = ctx; }

        private int id(String name, String type) {
            return ctx.getResources().getIdentifier(name, type, ctx.getPackageName());
        }

        @Override public void onCreate() { load(); }
        @Override public void onDataSetChanged() { load(); }
        @Override public void onDestroy() { rows.clear(); }
        @Override public int getCount() { return rows.size(); }
        @Override public int getViewTypeCount() { return 2; }
        @Override public boolean hasStableIds() { return true; }
        @Override public long getItemId(int pos) {
            Row r = rows.get(pos);
            return r.header ? (100000L + (r.name == null ? pos : Math.abs(r.name.hashCode()))) : r.index;
        }
        @Override public RemoteViews getLoadingView() { return null; }

        private void load() {
            rows.clear();
            SharedPreferences p = ctx.getSharedPreferences("meyer_widget", Context.MODE_PRIVATE);
            JSONArray arr;
            try { arr = new JSONArray(p.getString("tasks_json", "[]")); }
            catch (Exception e) { arr = new JSONArray(); }

            // Group by section, preserving first-appearance order of sections
            // and original order of tasks inside each section.
            Map<String, List<Row>> groups = new LinkedHashMap<>();
            String logicalToday = MeyerWidget.logicalTodayIso();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.optJSONObject(i);
                if (t == null) continue;
                String td = t.optString("date", "");
                if (!td.isEmpty() && !logicalToday.equals(td)) continue;
                Row r = new Row();
                r.header = false;
                r.index = i;
                r.task = t;
                String text = t.optString("text", "");
                String cat = t.optString("cat", "");
                // Legacy payloads embedded the section as a "[section] " prefix.
                if (cat.isEmpty() && text.startsWith("[")) {
                    int close = text.indexOf(']');
                    if (close > 1) {
                        cat = text.substring(1, close).trim();
                        text = text.substring(close + 1).trim();
                    }
                }
                if (cat.isEmpty()) cat = "أخرى";
                r.cat = cat;
                r.text = text;
                List<Row> g = groups.get(cat);
                if (g == null) { g = new ArrayList<>(); groups.put(cat, g); }
                g.add(r);
            }
            for (Map.Entry<String, List<Row>> e : groups.entrySet()) {
                Row h = new Row();
                h.header = true;
                h.name = e.getKey();
                h.total = e.getValue().size();
                int d = 0;
                for (Row r : e.getValue()) if (r.task.optBoolean("done", false)) d++;
                h.done = d;
                rows.add(h);
                rows.addAll(e.getValue());
            }
        }

        @Override public RemoteViews getViewAt(int pos) {
            if (pos < 0 || pos >= rows.size())
            return new RemoteViews(ctx.getPackageName(), id("widget_item_header", "layout"));
            Row r = rows.get(pos);
            String pkg = ctx.getPackageName();
            if (r.header) {
                RemoteViews v = new RemoteViews(pkg, id("widget_item_header", "layout"));
                v.setTextViewText(id("header_name", "id"), r.name);
                v.setTextViewText(id("header_count", "id"), r.done + "/" + r.total);
                Intent fill = new Intent()
                        .putExtra("kind", "open")
                        .putExtra("section", "daily")
                        .putExtra("taskId", "")
                        .putExtra("date", "");
                v.setOnClickFillInIntent(id("header_root", "id"), fill);
                return v;
            }
            JSONObject t = r.task;
            boolean done = t.optBoolean("done", false);
            boolean carried = t.optBoolean("carried", false)
                    || r.text.startsWith("↩");
            String text = r.text;
            if (carried && !done && !text.startsWith("↩")) text = "↩ " + text;

            RemoteViews v = new RemoteViews(pkg, id("widget_item_task", "layout"));
            v.setTextViewText(id("item_check", "id"), done ? "☑" : "☐");
            v.setTextColor(id("item_check", "id"), Color.parseColor("#8EB4F0"));
            if (done) {
                SpannableString ss = new SpannableString(text);
                ss.setSpan(new StrikethroughSpan(), 0, text.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                v.setTextViewText(id("item_task", "id"), ss);
                v.setTextColor(id("item_task", "id"), Color.parseColor("#9AAABB"));
            } else {
                v.setTextViewText(id("item_task", "id"), text);
                v.setTextColor(id("item_task", "id"), Color.parseColor("#FFFFFF"));
            }
            Intent toggle = new Intent()
                    .putExtra("kind", "toggle")
                    .putExtra("index", r.index);
            v.setOnClickFillInIntent(id("item_check", "id"), toggle);
            Intent open = new Intent()
                    .putExtra("kind", "open")
                    .putExtra("section", t.optString("section", "daily"))
                    .putExtra("taskId", t.optString("id", ""))
                    .putExtra("date", t.optString("date", ""));
            v.setOnClickFillInIntent(id("item_task", "id"), open);
            v.setOnClickFillInIntent(id("task_root", "id"), open);
            return v;
        }
    }
}
