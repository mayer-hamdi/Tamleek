package com.meyer.unified;
import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.webkit.JavascriptInterface;
import org.json.*;
import java.io.*;
import java.util.*;

/**
 * Sender gaps that need native access, in one drop-in file:
 *   - blocked list API (SenderEngine.setQueue already excludes "blocked",
 *     but nothing could add/remove/list entries)
 *   - tier + type + section filters / facets over the bundled leads DB
 *   - Manual desk (its own queue, never clobbers the batch queue)
 *   - queue / report import data + file sharing for CSV/XLSX export
 *   - the JS bridge object "MeyerSenderGaps" (see INTEGRATION.md)
 *
 * Invariants preserved from the current build, on purpose:
 *   - A queue is always built for ONE chosen tier: queueFiltered() and
 *     importQueue() both go through SenderEngine.setQueue(json, tier), which
 *     drops any lead whose tier differs, plus duplicates, sent_before and
 *     blocked numbers. Nothing here writes the batch queue directly.
 *   - The daily cap stays SenderEngine's: batch start/next enforce it, and
 *     manual-desk "mark sent" refuses to go past the same cap/day_count.
 *   - No lead data leaves the device: exports are user-triggered share
 *     intents of files in the app cache, exactly like the report export.
 *
 * Type/section columns: the bundled DB schema is
 * leads(number,name,tier,area,project). If a future DB adds real
 * type/section columns they are used automatically (PRAGMA check);
 * until then type = project (المشروعات) and section = area (المناطق),
 * and facets() reports which column backs each filter so the UI can
 * label it honestly.
 */
public class SenderGaps {
    static final int REQ_IMPORT_FILE = 44; // MainActivity onActivityResult

    // ---------- schema helpers ----------
    static Set<String> columns(Context c) {
        Set<String> cols = new HashSet<>();
        try {
            SQLiteDatabase db = new LeadsDb(c).getReadableDatabase();
            Cursor cur = db.rawQuery("PRAGMA table_info(leads)", null);
            while (cur.moveToNext()) cols.add(cur.getString(1));
            cur.close();
        } catch (Exception ignored) {}
        return cols;
    }
    static String typeColumn(Context c) {
        Set<String> cols = columns(c);
        return cols.contains("type") ? "type" : "project";
    }
    static String sectionColumn(Context c) {
        Set<String> cols = columns(c);
        return cols.contains("section") ? "section" : "area";
    }

    // ---------- facets + filtered query ----------
    static JSONArray facetValues(Context c, String column, String tier) {
        JSONArray a = new JSONArray();
        try {
            SQLiteDatabase db = new LeadsDb(c).getReadableDatabase();
            String sql = "SELECT " + column + ",COUNT(*) FROM leads WHERE "
                + column + " IS NOT NULL AND TRIM(" + column + ")<>''"
                + (tier != null && !tier.isEmpty() ? " AND tier=?" : "")
                + " GROUP BY " + column + " ORDER BY COUNT(*) DESC LIMIT 300";
            Cursor cur = tier != null && !tier.isEmpty()
                ? db.rawQuery(sql, new String[]{tier}) : db.rawQuery(sql, null);
            while (cur.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("value", cur.getString(0));
                o.put("count", cur.getInt(1));
                a.put(o);
            }
            cur.close();
        } catch (Exception ignored) {}
        return a;
    }

    static JSONObject facets(Context c, String tier) {
        JSONObject o = new JSONObject();
        try {
            String tc = typeColumn(c), sc = sectionColumn(c);
            o.put("tier", tier == null ? "" : tier);
            o.put("typeColumn", tc);
            o.put("sectionColumn", sc);
            o.put("types", facetValues(c, tc, tier));
            o.put("sections", facetValues(c, sc, tier));
        } catch (Exception ignored) {}
        return o;
    }

    /**
     * Leads matching tier/type/section/search. Same row shape as
     * LeadsDb.query plus "type"/"section". When unsentOnly, sent_before and
     * blocked numbers are excluded (paged scan, like queryUnsent).
     */
    static JSONArray queryFiltered(Context c, String tier, String type, String section,
                                   String search, int limit, int offset, boolean unsentOnly) {
        JSONArray out = new JSONArray();
        int want = limit > 0 ? limit : 50;
        try {
            String tc = typeColumn(c), sc = sectionColumn(c);
            Set<String> sent = SenderEngine.p(c)
                .getStringSet("sent_before", new HashSet<String>());
            Set<String> blocked = SenderEngine.p(c)
                .getStringSet("blocked", new HashSet<String>());
            SQLiteDatabase db = new LeadsDb(c).getReadableDatabase();
            StringBuilder sql = new StringBuilder(
                "SELECT number,name,tier,area,project," + tc + "," + sc
                + " FROM leads WHERE 1=1");
            List<String> args = new ArrayList<>();
            if (tier != null && !tier.isEmpty()) { sql.append(" AND tier=?"); args.add(tier); }
            if (type != null && !type.isEmpty()) { sql.append(" AND " + tc + "=?"); args.add(type); }
            if (section != null && !section.isEmpty()) { sql.append(" AND " + sc + "=?"); args.add(section); }
            if (search != null && !search.trim().isEmpty()) {
                String s = "%" + search.trim().replace("%", "").replace("_", "") + "%";
                sql.append(" AND (name LIKE ? OR number LIKE ? OR area LIKE ? OR project LIKE ?)");
                args.add(s); args.add(s); args.add(s); args.add(s);
            }
            sql.append(" ORDER BY tier,name");
            int pageSize = unsentOnly ? 500 : want;
            int off = Math.max(0, offset);
            while (out.length() < want) {
                List<String> pageArgs = new ArrayList<>(args);
                pageArgs.add("" + pageSize);
                pageArgs.add("" + off);
                Cursor cur = db.rawQuery(sql + " LIMIT ? OFFSET ?",
                    pageArgs.toArray(new String[0]));
                int rows = 0;
                while (cur.moveToNext() && out.length() < want) {
                    rows++;
                    String num = cur.getString(0);
                    if (unsentOnly && (sent.contains(num) || blocked.contains(num))) continue;
                    JSONObject o = new JSONObject();
                    o.put("number", num);
                    o.put("name", cur.getString(1));
                    o.put("tier", cur.getString(2));
                    o.put("area", cur.getString(3));
                    o.put("project", cur.getString(4));
                    o.put("type", cur.getString(5));
                    o.put("section", cur.getString(6));
                    out.put(o);
                }
                cur.close();
                if (!unsentOnly || rows < pageSize) break;
                off += pageSize;
            }
        } catch (Exception ignored) {}
        return out;
    }

    /**
     * Build the BATCH queue from tier+type+section. Tier is mandatory and
     * SenderEngine.setQueue re-validates every row against it, so a filter
     * can only narrow the chosen tier, never leak another tier in.
     */
    static JSONObject queueFiltered(Context c, String tier, String type,
                                    String section, int limit) {
        JSONObject o;
        if (tier == null || tier.isEmpty()) {
            o = SenderEngine.state(c);
            try { o.put("error", "اختار التير الأول — الطابور لازم يكون من تير واحد"); }
            catch (Exception ignored) {}
            return o;
        }
        JSONArray leads = queryFiltered(c, tier, type, section, "",
            limit > 0 ? limit : 50, 0, true);
        SenderEngine.setQueue(c, leads.toString(), tier);
        o = SenderEngine.state(c);
        try {
            o.put("filterType", type == null ? "" : type);
            o.put("filterSection", section == null ? "" : section);
        } catch (Exception ignored) {}
        return o;
    }

    // ---------- blocked list ----------
    static JSONObject blockedMeta(Context c) {
        try { return new JSONObject(SenderEngine.p(c).getString("blocked_meta", "{}")); }
        catch (Exception e) { return new JSONObject(); }
    }

    static String lookupName(Context c, String number) {
        try {
            SQLiteDatabase db = new LeadsDb(c).getReadableDatabase();
            Cursor cur = db.rawQuery(
                "SELECT name,tier FROM leads WHERE number=? LIMIT 1",
                new String[]{number});
            String s = "";
            if (cur.moveToFirst())
                s = cur.getString(0) + (cur.getString(1) == null ? "" : "|" + cur.getString(1));
            cur.close();
            return s;
        } catch (Exception e) { return ""; }
    }

    static JSONArray blockedList(Context c) {
        JSONArray out = new JSONArray();
        try {
            Set<String> blocked = SenderEngine.p(c)
                .getStringSet("blocked", new HashSet<String>());
            JSONObject meta = blockedMeta(c);
            List<String> nums = new ArrayList<>(blocked);
            Collections.sort(nums);
            for (String n : nums) {
                JSONObject m = meta.optJSONObject(n);
                JSONObject o = new JSONObject();
                o.put("number", n);
                String name = m == null ? "" : m.optString("name", "");
                String tier = m == null ? "" : m.optString("tier", "");
                if (name.isEmpty()) {
                    String found = lookupName(c, n);
                    int bar = found.indexOf('|');
                    if (bar >= 0) { name = found.substring(0, bar); tier = found.substring(bar + 1); }
                    else name = found;
                }
                o.put("name", name);
                o.put("tier", tier);
                o.put("reason", m == null ? "" : m.optString("reason", ""));
                o.put("ts", m == null ? 0 : m.optLong("ts", 0));
                out.put(o);
            }
        } catch (Exception ignored) {}
        return out;
    }

    static boolean isBlocked(Context c, String number) {
        Set<String> blocked = SenderEngine.p(c)
            .getStringSet("blocked", new HashSet<String>());
        return blocked.contains(LeadsDb.digits(number))
            || blocked.contains(SenderEngine.digits(number));
    }

    /** Block a number (any Egyptian format). Excluded from every future queue. */
    static JSONArray block(Context c, String number, String name, String reason) {
        String n = LeadsDb.digits(number);
        if (n.length() >= 10) {
            Set<String> blocked = new HashSet<>(SenderEngine.p(c)
                .getStringSet("blocked", new HashSet<String>()));
            blocked.add(n);
            JSONObject meta = blockedMeta(c);
            try {
                JSONObject m = new JSONObject();
                m.put("name", name == null ? "" : name);
                m.put("reason", reason == null ? "" : reason);
                m.put("ts", System.currentTimeMillis());
                meta.put(n, m);
            } catch (Exception ignored) {}
            SenderEngine.p(c).edit().putStringSet("blocked", blocked)
                .putString("blocked_meta", meta.toString())
                .putString("last", "اتحظر " + n + " — مش هيدخل أي طابور تاني").apply();
            BubbleService.update(c);
        }
        return blockedList(c);
    }

    static JSONArray unblock(Context c, String number) {
        Set<String> blocked = new HashSet<>(SenderEngine.p(c)
            .getStringSet("blocked", new HashSet<String>()));
        blocked.remove(LeadsDb.digits(number));
        blocked.remove(SenderEngine.digits(number));
        JSONObject meta = blockedMeta(c);
        meta.remove(LeadsDb.digits(number));
        SenderEngine.p(c).edit().putStringSet("blocked", blocked)
            .putString("blocked_meta", meta.toString()).apply();
        return blockedList(c);
    }

    /** Block the batch lead currently on screen; skips it if a run is live. */
    static JSONObject blockCurrent(Context c) {
        JSONObject lead = SenderEngine.currentLead(c);
        JSONObject o = new JSONObject();
        try {
            if (lead == null) { o.put("error", "مفيش ليد حالي في الطابور"); return o; }
            block(c, lead.optString("number"), lead.optString("name"), "اتحظر من السندر");
            SenderEngine.addReport(c, lead, "محظور", "اتضاف لقائمة المحظورين");
            if (SenderEngine.running(c)) SenderEngine.skipCurrent(c);
            o = SenderEngine.state(c);
            o.put("blocked", blockedList(c));
        } catch (Exception ignored) {}
        return o;
    }

    // ---------- manual desk ----------
    static JSONArray manualQueue(Context c) {
        try { return new JSONArray(SenderEngine.p(c).getString("manual_queue", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    /**
     * Load the manual-desk list from tier+type+section (unsent, unblocked).
     * Separate prefs keys: loading the desk never touches the batch queue,
     * its index, or a running batch.
     */
    static JSONObject manualLoad(Context c, String tier, String type,
                                 String section, int limit) {
        JSONObject o;
        if (tier == null || tier.isEmpty()) {
            o = manualState(c);
            try { o.put("error", "اختار التير الأول للمكتب اليدوي"); }
            catch (Exception ignored) {}
            return o;
        }
        JSONArray leads = queryFiltered(c, tier, type, section, "",
            limit > 0 ? limit : 50, 0, true);
        // same validation shape as setQueue: one tier, no dup/sent/blocked
        JSONArray out = new JSONArray();
        Set<String> seen = new HashSet<>();
        Set<String> sent = SenderEngine.p(c).getStringSet("sent_before", new HashSet<String>());
        Set<String> blocked = SenderEngine.p(c).getStringSet("blocked", new HashSet<String>());
        for (int i = 0; i < leads.length(); i++) {
            JSONObject l = leads.optJSONObject(i);
            if (l == null) continue;
            String n = SenderEngine.digits(l.optString("number"));
            if (n.isEmpty() || seen.contains(n) || sent.contains(n) || blocked.contains(n)) continue;
            if (!tier.equals(l.optString("tier", ""))) continue;
            seen.add(n);
            out.put(l);
        }
        SenderEngine.p(c).edit().putString("manual_queue", out.toString())
            .putInt("manual_idx", 0).putString("manual_tier", tier).apply();
        return manualState(c);
    }

    static JSONObject manualLeadAt(Context c, int i) {
        JSONArray q = manualQueue(c);
        return i >= 0 && i < q.length() ? q.optJSONObject(i) : null;
    }

    static JSONObject manualState(Context c) {
        JSONObject o = new JSONObject();
        try {
            JSONArray q = manualQueue(c);
            int idx = SenderEngine.p(c).getInt("manual_idx", 0);
            if (idx > q.length()) idx = q.length();
            o.put("queue", q.length());
            o.put("idx", idx);
            o.put("tier", SenderEngine.p(c).getString("manual_tier", ""));
            o.put("remaining", Math.max(0, q.length() - idx));
            JSONObject cur = manualLeadAt(c, idx);
            JSONObject nxt = manualLeadAt(c, idx + 1);
            JSONObject prv = manualLeadAt(c, idx - 1);
            o.put("current", cur == null ? JSONObject.NULL : cur);
            o.put("next", nxt == null ? JSONObject.NULL : nxt);
            o.put("prev", prv == null ? JSONObject.NULL : prv);
            o.put("sentToday", SenderEngine.sentToday(c));
            o.put("cap", SenderEngine.p(c).getInt("cap", 50));
            o.put("images", SenderImages.count(c));
        } catch (Exception ignored) {}
        return o;
    }

    static JSONObject manualMove(Context c, int delta) {
        JSONArray q = manualQueue(c);
        int idx = SenderEngine.p(c).getInt("manual_idx", 0) + delta;
        idx = Math.max(0, Math.min(idx, q.length()));
        SenderEngine.p(c).edit().putInt("manual_idx", idx).apply();
        return manualState(c);
    }

    /** Open WhatsApp for the desk's current lead (images+caption if attached). */
    static String manualOpen(Context c, String msg) {
        JSONObject lead = manualLeadAt(c, SenderEngine.p(c).getInt("manual_idx", 0));
        if (lead == null) return "المكتب اليدوي فاضي — حمّل قائمة الأول";
        String wa = SenderEngine.waPackage(c);
        if (!SenderEngine.isInstalled(c, wa))
            return SenderEngine.waName(wa) + " مش متثبت على الجهاز";
        if (SenderVd.modeOn(c) && !SenderVd.active(c))
            return "الإرسال في الخلفية مش جاهز (" + SenderVd.status + ") — ما فتحناش واتساب قدامك. فعّل الخلفية الأول أو غيّر طريقة الإرسال لعادي";
        try {
            SenderImages.openChatAuto(c, lead.optString("number"), msg == null ? "" : msg);
            return "فاتح شات " + lead.optString("name", lead.optString("number"))
                + (SenderImages.hasImages(c)
                    ? " مع " + SenderImages.count(c) + " صورة" : "");
        } catch (Exception e) {
            return "غلطة فتح شات واتساب: " + e.getMessage();
        }
    }

    /**
     * Mark the desk's current lead sent and move on. Counts toward the same
     * day_count/cap as the batch sender and refuses past the cap, so the
     * manual desk cannot be used to blow through the daily limit.
     */
    static JSONObject manualMarkSent(Context c) {
        JSONObject o;
        int cap = SenderEngine.p(c).getInt("cap", 50);
        if (SenderEngine.sentToday(c) >= cap) {
            o = manualState(c);
            try {
                o.put("error", "وصلت حد النهاردة: اتبعت " + SenderEngine.sentToday(c)
                    + " من " + cap + " — زوّد «حد النهاردة» الأول لو عايز تكمل");
            } catch (Exception ignored) {}
            return o;
        }
        JSONObject lead = manualLeadAt(c, SenderEngine.p(c).getInt("manual_idx", 0));
        if (lead == null) {
            o = manualState(c);
            try { o.put("error", "مفيش ليد حالي في المكتب اليدوي"); }
            catch (Exception ignored) {}
            return o;
        }
        SenderEngine.markSent(c, lead.optString("number"));
        SenderEngine.addReport(c, lead, "اتبعت يدوي", "Manual desk");
        SenderEngine.p(c).edit()
            .putInt("manual_idx", SenderEngine.p(c).getInt("manual_idx", 0) + 1).apply();
        return manualState(c);
    }

    /** Skip without marking sent: the lead can come back in a later list. */
    static JSONObject manualSkip(Context c) {
        JSONObject lead = manualLeadAt(c, SenderEngine.p(c).getInt("manual_idx", 0));
        if (lead != null) {
            SenderEngine.addReport(c, lead, "اتخطى يدوي", "Manual desk");
            SenderEngine.p(c).edit()
                .putInt("manual_idx", SenderEngine.p(c).getInt("manual_idx", 0) + 1).apply();
        }
        return manualState(c);
    }

    static JSONObject manualBlock(Context c) {
        JSONObject lead = manualLeadAt(c, SenderEngine.p(c).getInt("manual_idx", 0));
        if (lead != null) {
            block(c, lead.optString("number"), lead.optString("name"), "اتحظر من المكتب اليدوي");
            SenderEngine.addReport(c, lead, "محظور", "Manual desk");
            SenderEngine.p(c).edit()
                .putInt("manual_idx", SenderEngine.p(c).getInt("manual_idx", 0) + 1).apply();
        }
        return manualState(c);
    }

    // ---------- queue / report import-export data ----------
    static JSONObject queueJson(Context c) {
        JSONObject o = new JSONObject();
        try {
            o.put("tier", SenderEngine.p(c).getString("queue_tier", ""));
            o.put("idx", SenderEngine.p(c).getInt("idx", 0));
            o.put("queue", SenderEngine.queue(c));
        } catch (Exception ignored) {}
        return o;
    }

    /** Import a queue (rows parsed in JS). Tier validation stays in setQueue. */
    static JSONObject importQueue(Context c, String rowsJson, String tier) {
        JSONObject o;
        if (tier == null || tier.isEmpty()) {
            o = SenderEngine.state(c);
            try { o.put("error", "اختار التير قبل استيراد الطابور"); }
            catch (Exception ignored) {}
            return o;
        }
        SenderEngine.setQueue(c, rowsJson == null ? "[]" : rowsJson, tier);
        return SenderEngine.state(c);
    }

    /** Merge imported report rows into report_<date>, de-duped. */
    static JSONObject importReport(Context c, String rowsJson, String date) {
        JSONObject o = new JSONObject();
        String d = date == null || date.isEmpty() ? SenderEngine.today() : date;
        int added = 0, skipped = 0;
        try {
            JSONArray rows = new JSONArray(rowsJson == null ? "[]" : rowsJson);
            JSONArray cur = SenderEngine.report(c, d);
            Set<String> keys = new HashSet<>();
            for (int i = 0; i < cur.length(); i++) {
                JSONObject x = cur.optJSONObject(i);
                if (x != null) keys.add(x.optString("number") + "|"
                    + x.optString("status") + "|" + x.optString("time"));
            }
            for (int i = 0; i < rows.length(); i++) {
                JSONObject r = rows.optJSONObject(i);
                if (r == null) { skipped++; continue; }
                String num = LeadsDb.digits(r.optString("number",
                    r.optString("phone", r.optString("mobile", ""))));
                if (num.length() < 10) { skipped++; continue; }
                JSONObject x = new JSONObject();
                x.put("ts", r.optLong("ts", System.currentTimeMillis()));
                x.put("time", r.optString("time", SenderEngine.nowTime()));
                x.put("date", d);
                x.put("name", r.optString("name", ""));
                x.put("number", num);
                x.put("tier", r.optString("tier", ""));
                x.put("area", r.optString("area", r.optString("section", "")));
                x.put("project", r.optString("project", r.optString("type", "")));
                x.put("source", r.optString("source", "استيراد Excel/CSV"));
                x.put("status", r.optString("status", "اتبعت"));
                x.put("note", r.optString("note", ""));
                x.put("wa", r.optString("wa", SenderEngine.waName(SenderEngine.waPackage(c))));
                String key = num + "|" + x.optString("status") + "|" + x.optString("time");
                if (keys.contains(key)) { skipped++; continue; }
                keys.add(key);
                cur.put(x);
                added++;
            }
            SenderEngine.p(c).edit().putString("report_" + d, cur.toString()).apply();
            o.put("date", d);
            o.put("added", added);
            o.put("skipped", skipped);
            o.put("total", cur.length());
        } catch (Exception e) {
            try { o.put("error", "غلطة استيراد التقرير: " + e.getMessage()); }
            catch (Exception ignored) {}
        }
        return o;
    }

    // ---------- export file sharing (CSV text / XLSX base64 from JS) ----------
    static File exportDir(Context c) {
        File d = new File(c.getCacheDir(), "sender-files");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static String shareBytes(Context c, String fileName, String mime, byte[] bytes) {
        try {
            String safe = SenderFilesProvider.safeName(fileName);
            File f = new File(exportDir(c), safe);
            FileOutputStream out = new FileOutputStream(f);
            out.write(bytes);
            out.close();
            Uri uri = SenderFilesProvider.fileUri(safe);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(mime == null || mime.isEmpty()
                ? SenderFilesProvider.mimeFor(safe) : mime);
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.putExtra(Intent.EXTRA_SUBJECT, safe);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(i, "صدّر الملف");
            if (!(c instanceof Activity)) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(chooser);
            return "ok";
        } catch (Exception e) {
            return "غلطة تصدير: " + e.getMessage();
        }
    }

    // ---------- combined state for the UI ----------
    static JSONObject gapsState(Context c) {
        JSONObject o = new JSONObject();
        try {
            o.put("images", SenderImages.state(c));
            o.put("blockedCount", SenderEngine.p(c)
                .getStringSet("blocked", new HashSet<String>()).size());
            o.put("notifListener", SenderReplyListener.isEnabled(c));
            o.put("notifConnected", SenderReplyListener.connected);
            o.put("replyTrackAll", SenderEngine.p(c).getBoolean("reply_track_all", false));
            o.put("repliesToday", SenderReplyListener.repliesToday(c));
            o.put("repliesTotal", SenderReplyListener.log(c).length());
            o.put("manual", manualState(c));
            o.put("typeColumn", typeColumn(c));
            o.put("sectionColumn", sectionColumn(c));
        } catch (Exception ignored) {}
        return o;
    }

    /**
     * MainActivity.onActivityResult hook: returns a JS snippet to evaluate,
     * or null when the request code is not ours. Keeps MainActivity's edit
     * to three lines (see INTEGRATION.md).
     */
    static String activityResultJs(Context c, int req, int res, Intent data) {
        try {
            if (req == SenderImages.REQ_PICK_IMAGES) {
                JSONObject st = SenderImages.onPickResult(c, res, data);
                return "window.onSenderImages&&onSenderImages("
                    + JSONObject.quote(st.toString()) + ")";
            }
            if (req == REQ_IMPORT_FILE) {
                if (res != Activity.RESULT_OK || data == null || data.getData() == null)
                    return "window.onSenderImportFile&&onSenderImportFile('', 'cancel', '')";
                Uri uri = data.getData();
                String name = SenderImages.displayName(c, uri);
                InputStream in = c.getContentResolver().openInputStream(uri);
                if (in == null)
                    return "window.onSenderImportFile&&onSenderImportFile("
                        + JSONObject.quote(name) + ",'error','مش قادر أفتح الملف')";
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int r;
                while ((r = in.read(buf)) > 0) {
                    bos.write(buf, 0, r);
                    if (bos.size() > 20 * 1024 * 1024) break;
                }
                in.close();
                byte[] bytes = bos.toByteArray();
                String lower = name.toLowerCase(Locale.US);
                boolean binary = lower.endsWith(".xlsx") || lower.endsWith(".xls");
                String kind = binary ? "base64" : "text";
                String payload = binary
                    ? android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                    : new String(bytes, "UTF-8");
                return "window.onSenderImportFile&&onSenderImportFile("
                    + JSONObject.quote(name) + "," + JSONObject.quote(kind) + ","
                    + JSONObject.quote(payload) + ")";
            }
        } catch (Exception e) {
            return "window.showMsg&&showMsg("
                + JSONObject.quote("غلطة ملف: " + e.getMessage()) + ")";
        }
        return null;
    }

    // ---------- JS bridge: window.MeyerSenderGaps ----------
    public static class Bridge {
        final Activity activity;
        public Bridge(Activity a) { activity = a; }
        Context c() { return activity; }

        @JavascriptInterface public String state() { return gapsState(c()).toString(); }

        // images (up to 5)
        @JavascriptInterface public void pickImages() {
            activity.runOnUiThread(new Runnable() { public void run() {
                activity.startActivityForResult(
                    SenderImages.pickIntent(), SenderImages.REQ_PICK_IMAGES);
            }});
        }
        @JavascriptInterface public String clearImages() {
            SenderImages.clear(c(), true);
            return SenderImages.state(c()).toString();
        }
        @JavascriptInterface public String imagesState() {
            return SenderImages.state(c()).toString();
        }

        // reply tracking
        @JavascriptInterface public void openNotificationSettings() {
            SenderReplyListener.openSettings(c());
        }
        @JavascriptInterface public String setReplyTrackAll(boolean on) {
            SenderEngine.p(c()).edit().putBoolean("reply_track_all", on).apply();
            return gapsState(c()).toString();
        }
        @JavascriptInterface public String replies(String search, int limit) {
            return SenderReplyListener.replies(c(), search, limit > 0 ? limit : 200).toString();
        }
        @JavascriptInterface public String clearReplies() {
            SenderReplyListener.clearLog(c());
            return gapsState(c()).toString();
        }

        // filters
        @JavascriptInterface public String facets(String tier) {
            return SenderGaps.facets(c(), tier).toString();
        }
        @JavascriptInterface public String queryFiltered(String tier, String type,
                String section, String search, int limit, int offset, boolean unsentOnly) {
            return SenderGaps.queryFiltered(c(), tier, type, section, search,
                limit, offset, unsentOnly).toString();
        }
        @JavascriptInterface public String queueFiltered(String tier, String type,
                String section, int limit) {
            return SenderGaps.queueFiltered(c(), tier, type, section, limit).toString();
        }

        // blocked list
        @JavascriptInterface public String blockedList() {
            return SenderGaps.blockedList(c()).toString();
        }
        @JavascriptInterface public String block(String number, String name, String reason) {
            return SenderGaps.block(c(), number, name, reason).toString();
        }
        @JavascriptInterface public String unblock(String number) {
            return SenderGaps.unblock(c(), number).toString();
        }
        @JavascriptInterface public String blockCurrent() {
            return SenderGaps.blockCurrent(c()).toString();
        }

        // manual desk
        @JavascriptInterface public String manualLoad(String tier, String type,
                String section, int limit) {
            return SenderGaps.manualLoad(c(), tier, type, section, limit).toString();
        }
        @JavascriptInterface public String manualState() {
            return SenderGaps.manualState(c()).toString();
        }
        @JavascriptInterface public String manualMove(int delta) {
            return SenderGaps.manualMove(c(), delta).toString();
        }
        @JavascriptInterface public String manualOpen(final String msg) {
            final String[] out = new String[1];
            // startActivity is safe off the UI thread with NEW_TASK, but keep
            // it on the UI thread like the rest of the sender bridge.
            activity.runOnUiThread(new Runnable() { public void run() {
                out[0] = SenderGaps.manualOpen(c(), msg);
            }});
            return out[0] == null ? "بيفتح واتساب…" : out[0];
        }
        @JavascriptInterface public String manualMarkSent() {
            return SenderGaps.manualMarkSent(c()).toString();
        }
        @JavascriptInterface public String manualSkip() {
            return SenderGaps.manualSkip(c()).toString();
        }
        @JavascriptInterface public String manualBlock() {
            return SenderGaps.manualBlock(c()).toString();
        }

        // queue / report import-export
        @JavascriptInterface public String queueJson() {
            return SenderGaps.queueJson(c()).toString();
        }
        @JavascriptInterface public String importQueue(String rowsJson, String tier) {
            return SenderGaps.importQueue(c(), rowsJson, tier).toString();
        }
        @JavascriptInterface public String importReport(String rowsJson, String date) {
            return SenderGaps.importReport(c(), rowsJson, date).toString();
        }
        @JavascriptInterface public String shareText(final String fileName,
                final String mime, final String content) {
            activity.runOnUiThread(new Runnable() { public void run() {
                try {
                    shareBytes(c(), fileName, mime,
                        (content == null ? "" : content).getBytes("UTF-8"));
                } catch (Exception ignored) {}
            }});
            return "ok";
        }
        @JavascriptInterface public String shareBase64(final String fileName,
                final String mime, final String base64) {
            activity.runOnUiThread(new Runnable() { public void run() {
                try {
                    shareBytes(c(), fileName, mime, android.util.Base64.decode(
                        base64 == null ? "" : base64, android.util.Base64.DEFAULT));
                } catch (Exception ignored) {}
            }});
            return "ok";
        }
        @JavascriptInterface public void pickImportFile() {
            activity.runOnUiThread(new Runnable() { public void run() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.setType("*/*");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "text/csv", "text/tab-separated-values", "text/plain",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"});
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                activity.startActivityForResult(i, REQ_IMPORT_FILE);
            }});
        }
    }
}
