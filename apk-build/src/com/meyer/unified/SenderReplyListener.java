package com.meyer.unified;
import android.app.Notification;
import android.content.*;
import android.os.Bundle;
import android.service.notification.*;
import org.json.*;
import java.util.*;

/**
 * Sender gap: reply tracking via Notification Listener (old tamleek-sender).
 *
 * Drop-in file: copy to apk-build/src/com/meyer/unified/ (see INTEGRATION.md).
 * Manifest entry needed:
 *   <service android:name=".SenderReplyListener" android:exported="false"
 *       android:label="Meyer Life — متابعة الردود"
 *       android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
 *     <intent-filter>
 *       <action android:name="android.service.notification.NotificationListenerService"/>
 *     </intent-filter>
 *   </service>
 * No new <uses-permission>: the user enables it in
 * Settings > Notifications > Notification access (openSettings() below).
 *
 * What it records, on-device only (SharedPreferences "meyer_sender"):
 *   reply_log : JSONArray, newest last, capped at 500 entries:
 *     {ts,time,date,name,number,tier,matched,chatTitle,text,wa}
 * A WhatsApp / WhatsApp Business message notification is matched to a lead by
 *   1. phone number in the notification title (unsaved contact), digits-suffix
 *      compared against sent_before / queue / recent daily reports, or
 *   2. exact/contained name match against queue + last 7 days of reports.
 * Unmatched personal chats are NOT stored by default; the UI toggle
 * "reply_track_all" (SenderGaps.setReplyTrackAll) can turn that on.
 * When a reply matches today's report row, that row gains
 * replied=true / replyTime / replyText so the daily report shows who answered.
 */
public class SenderReplyListener extends NotificationListenerService {
    static boolean connected = false;
    static final int MAX_LOG = 500;

    public void onListenerConnected() { connected = true; }
    public void onListenerDisconnected() { connected = false; }

    static boolean isEnabled(Context c) {
        if (connected) return true;
        try {
            String v = android.provider.Settings.Secure.getString(
                c.getContentResolver(), "enabled_notification_listeners");
            if (v == null) return false;
            String mine = c.getPackageName() + "/" + SenderReplyListener.class.getName();
            String flat = c.getPackageName() + "/." + SenderReplyListener.class.getSimpleName();
            return v.contains(mine) || v.contains(flat);
        } catch (Exception e) { return false; }
    }

    static void openSettings(Context c) {
        try {
            Intent i = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception ignored) {}
    }

    static JSONArray log(Context c) {
        try { return new JSONArray(SenderEngine.p(c).getString("reply_log", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    static int repliesToday(Context c) {
        JSONArray a = log(c);
        String today = SenderEngine.today();
        int n = 0;
        for (int i = 0; i < a.length(); i++)
            if (today.equals(a.optJSONObject(i) == null ? "" : a.optJSONObject(i).optString("date"))) n++;
        return n;
    }

    static JSONArray replies(Context c, String search, int limit) {
        JSONArray a = log(c), out = new JSONArray();
        String q = search == null ? "" : search.trim().toLowerCase(Locale.US);
        String qd = SenderEngine.digits(q);
        for (int i = a.length() - 1; i >= 0 && out.length() < Math.max(1, limit); i--) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (q.isEmpty()
                    || o.optString("name").toLowerCase(Locale.US).contains(q)
                    || o.optString("chatTitle").toLowerCase(Locale.US).contains(q)
                    || o.optString("text").toLowerCase(Locale.US).contains(q)
                    || (!qd.isEmpty() && o.optString("number").contains(qd)))
                out.put(o);
        }
        return out;
    }

    static void clearLog(Context c) {
        SenderEngine.p(c).edit().putString("reply_log", "[]").apply();
    }

    /** Candidates a reply can match: current queue + reports of the last 7 days. */
    static List<JSONObject> candidates(Context c) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray q = SenderEngine.queue(c);
        for (int i = 0; i < q.length(); i++) {
            JSONObject o = q.optJSONObject(i);
            if (o != null) out.add(o);
        }
        java.text.SimpleDateFormat fmt =
            new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
        Calendar cal = Calendar.getInstance();
        for (int d = 0; d < 7; d++) {
            JSONArray r = SenderEngine.report(c, fmt.format(cal.getTime()));
            for (int i = 0; i < r.length(); i++) {
                JSONObject o = r.optJSONObject(i);
                if (o != null && !o.optString("number").isEmpty()) out.add(o);
            }
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        return out;
    }

    static boolean sameNumber(String a, String b) {
        String da = SenderEngine.digits(a), db = SenderEngine.digits(b);
        if (da.length() < 9 || db.length() < 9) return false;
        // compare the last 9 digits: survives 20 / 0020 / 0 prefix differences
        return da.substring(da.length() - 9).equals(db.substring(db.length() - 9));
    }

    /** Returns the matched lead/report row, or null. Title may be a name or a number. */
    static JSONObject match(Context c, String title) {
        if (title == null || title.trim().isEmpty()) return null;
        String t = title.trim();
        List<JSONObject> cand = candidates(c);
        // 1) number in the title
        if (SenderEngine.digits(t).length() >= 9) {
            for (JSONObject o : cand)
                if (sameNumber(t, o.optString("number"))) return o;
            Set<String> sent = SenderEngine.p(c)
                .getStringSet("sent_before", new HashSet<String>());
            for (String n : sent) {
                if (sameNumber(t, n)) {
                    JSONObject o = new JSONObject();
                    try { o.put("number", n); o.put("name", ""); o.put("tier", ""); }
                    catch (Exception ignored) {}
                    return o;
                }
            }
            return null;
        }
        // 2) name match (strip WhatsApp's "Name @ Group" / unread-count decorations)
        String name = t;
        int at = name.indexOf(" @ ");
        if (at > 0) name = name.substring(0, at).trim();
        name = name.replaceAll("\\(\\d+\\s*(messages?|رسائل|رسالة)?\\)\\s*$", "").trim();
        String low = name.toLowerCase(Locale.US);
        for (JSONObject o : cand) {
            String ln = o.optString("name").trim().toLowerCase(Locale.US);
            if (!ln.isEmpty() && (ln.equals(low) || low.contains(ln) || ln.contains(low)))
                return o;
        }
        return null;
    }

    /** Flag today's report row for this number as replied. */
    static void markReportReplied(Context c, String number, String text) {
        try {
            String today = SenderEngine.today();
            JSONArray a = SenderEngine.report(c, today);
            boolean changed = false;
            for (int i = a.length() - 1; i >= 0; i--) {
                JSONObject o = a.getJSONObject(i);
                if (sameNumber(number, o.optString("number"))) {
                    o.put("replied", true);
                    o.put("replyTime", SenderEngine.nowTime());
                    o.put("replyText", text == null ? "" : text);
                    changed = true;
                    break; // newest row for that number only
                }
            }
            if (changed)
                SenderEngine.p(c).edit().putString("report_" + today, a.toString()).apply();
        } catch (Exception ignored) {}
    }

    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null || sbn.getNotification() == null) return;
            String pkg = sbn.getPackageName() == null ? "" : sbn.getPackageName();
            if (!SenderEngine.WA.equals(pkg) && !SenderEngine.W4B.equals(pkg)) return;
            Notification n = sbn.getNotification();
            // skip the group-summary notification; the per-chat ones carry the text
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
            Bundle ex = n.extras;
            if (ex == null) return;
            CharSequence titleCs = ex.getCharSequence(Notification.EXTRA_TITLE);
            String title = titleCs == null ? "" : titleCs.toString().trim();
            String text = extractText(ex);
            if (title.isEmpty() || text.isEmpty()) return;
            // WhatsApp housekeeping notifications, not a lead reply
            String lowText = text.toLowerCase(Locale.US);
            if (lowText.contains("checking for new messages")
                    || lowText.contains("backup in progress")
                    || text.contains("جارٍ التحقق من الرسائل")
                    || text.contains("النسخ الاحتياطي")) return;

            JSONObject lead = match(this, title);
            boolean trackAll = SenderEngine.p(this).getBoolean("reply_track_all", false);
            if (lead == null && !trackAll) return; // personal chat: not stored

            JSONArray a = log(this);
            long now = System.currentTimeMillis();
            // de-dupe: WhatsApp re-posts the same notification as it updates
            for (int i = Math.max(0, a.length() - 5); i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x != null && x.optString("chatTitle").equals(title)
                        && x.optString("text").equals(text)
                        && now - x.optLong("ts") < 5 * 60 * 1000L) return;
            }
            JSONObject o = new JSONObject();
            o.put("ts", now);
            o.put("time", SenderEngine.nowTime());
            o.put("date", SenderEngine.today());
            o.put("chatTitle", title);
            o.put("text", text);
            o.put("matched", lead != null);
            o.put("name", lead == null ? "" : lead.optString("name", ""));
            o.put("number", lead == null ? SenderEngine.digits(title) : lead.optString("number", ""));
            o.put("tier", lead == null ? "" : lead.optString("tier", ""));
            o.put("wa", SenderEngine.waName(pkg));
            a.put(o);
            while (a.length() > MAX_LOG) a.remove(0);
            SenderEngine.p(this).edit().putString("reply_log", a.toString()).apply();
            if (lead != null && !o.optString("number").isEmpty())
                markReportReplied(this, o.optString("number"), text);
            BubbleService.update(this);
        } catch (Exception ignored) {}
    }

    /** Message text from MessagingStyle (preferred), big text, or plain text. */
    static String extractText(Bundle ex) {
        try {
            Object msgs = ex.get(Notification.EXTRA_MESSAGES);
            if (msgs instanceof android.os.Parcelable[]) {
                android.os.Parcelable[] arr = (android.os.Parcelable[]) msgs;
                if (arr.length > 0 && arr[arr.length - 1] instanceof Bundle) {
                    CharSequence t = ((Bundle) arr[arr.length - 1])
                        .getCharSequence("text");
                    if (t != null && t.length() > 0) return t.toString().trim();
                }
            }
        } catch (Exception ignored) {}
        CharSequence big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (big != null && big.length() > 0) return big.toString().trim();
        CharSequence txt = ex.getCharSequence(Notification.EXTRA_TEXT);
        if (txt != null) {
            String s = txt.toString().trim();
            // "3 new messages" style summaries carry no reply content
            if (s.matches("^\\d+\\s+(new\\s+)?messages?$")
                    || s.matches("^\\d+\\s+(رسائل|رسالة)(\\s+جديدة)?$")) return "";
            return s;
        }
        return "";
    }
}
