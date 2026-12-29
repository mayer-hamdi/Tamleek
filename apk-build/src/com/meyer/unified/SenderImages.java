package com.meyer.unified;
import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import org.json.*;
import java.io.*;
import java.util.*;

/**
 * Sender gap: up to 5 images per WhatsApp send (old tamleek-sender behaviour).
 *
 * Drop-in file: copy to apk-build/src/com/meyer/unified/ (see INTEGRATION.md).
 * It does NOT replace SenderEngine: tier selection, duplicate protection,
 * blocked exclusion and the daily cap all stay in SenderEngine. This class
 * only (a) stores the picked images inside the app cache, and (b) opens the
 * WhatsApp chat with those images + the message as caption. Counting a send
 * still happens exactly once per lead in SenderEngine.onSendClicked(), no
 * matter how many images (1..5) were attached.
 *
 * How the chat is opened:
 *   ACTION_SEND (1 image) / ACTION_SEND_MULTIPLE (2..5), type image/*,
 *   setPackage(chosen WhatsApp), EXTRA_STREAM = content:// URIs served by
 *   SenderFilesProvider, EXTRA_TEXT = caption, and the "jid" extra
 *   (<number>@s.whatsapp.net) which WhatsApp honours to target that chat.
 *   WhatsApp then shows its media-preview screen; the existing
 *   SenderAccessibility already clicks the send button there
 *   (id/send, id/conversation_send_button, "Send"/"إرسال"), so a batch run
 *   keeps flowing lead -> preview -> send -> back -> next lead.
 *   If the share intent fails for any reason we fall back to the existing
 *   text deep link (SenderEngine.openChat) so a batch never stalls on images.
 */
public class SenderImages {
    static final int MAX_IMAGES = 5;
    static final long MAX_BYTES_EACH = 16L * 1024 * 1024; // WhatsApp media cap
    static final int REQ_PICK_IMAGES = 43;                // MainActivity onActivityResult

    static File dir(Context c) {
        File d = new File(c.getCacheDir(), "sender-images");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** File names (not paths) of the currently attached images, in order. */
    static List<String> names(Context c) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(SenderEngine.p(c).getString("image_files", "[]"));
            for (int i = 0; i < a.length() && out.size() < MAX_IMAGES; i++) {
                String n = a.optString(i, "");
                if (!n.isEmpty() && new File(dir(c), n).exists()) out.add(n);
            }
        } catch (Exception ignored) {}
        return out;
    }

    static String imgCacheKey=null; static boolean imgCacheVal=false;
    static boolean hasImages(Context c) {
        String raw=SenderEngine.p(c).getString("image_files","[]");
        if(raw.equals(imgCacheKey))return imgCacheVal;
        imgCacheKey=raw; imgCacheVal=!names(c).isEmpty(); return imgCacheVal;
    }
    static int count(Context c) { return names(c).size(); }

    static JSONObject state(Context c) {
        JSONObject o = new JSONObject();
        try {
            JSONArray a = new JSONArray();
            for (String n : names(c)) {
                File f = new File(dir(c), n);
                JSONObject x = new JSONObject();
                x.put("name", n);
                x.put("size", f.length());
                x.put("mime", SenderFilesProvider.mimeFor(n));
                a.put(x);
            }
            o.put("count", a.length());
            o.put("max", MAX_IMAGES);
            o.put("images", a);
        } catch (Exception ignored) {}
        return o;
    }

    /** Picker intent for MainActivity: multiple images, read grant. */
    static Intent pickIntent() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return i;
    }

    static String displayName(Context c, Uri uri) {
        String n = "";
        try {
            Cursor cur = c.getContentResolver().query(uri, null, null, null, null);
            if (cur != null) {
                if (cur.moveToFirst()) {
                    int idx = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) n = cur.getString(idx);
                }
                cur.close();
            }
        } catch (Exception ignored) {}
        return n == null ? "" : n;
    }

    static String extFor(String mime, String name) {
        if (name != null) {
            int dot = name.lastIndexOf('.');
            if (dot >= 0 && dot < name.length() - 1) {
                String e = name.substring(dot + 1).toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
                if (!e.isEmpty() && e.length() <= 5) return e;
            }
        }
        if ("image/png".equals(mime)) return "png";
        if ("image/webp".equals(mime)) return "webp";
        if ("image/gif".equals(mime)) return "gif";
        return "jpg";
    }

    /**
     * Copy picked URIs into cache/sender-images (max 5, images only).
     * Replaces the previous selection, like the old sender. Returns state JSON
     * plus "error" when something was rejected, so the UI can say why.
     */
    static JSONObject setFromUris(Context c, List<Uri> uris) {
        JSONObject o = state(c);
        try {
            if (uris == null || uris.isEmpty()) { o.put("error", "ما اخترتش صور"); return o; }
            clear(c, false);
            JSONArray kept = new JSONArray();
            StringBuilder err = new StringBuilder();
            int slot = 0;
            for (Uri uri : uris) {
                if (kept.length() >= MAX_IMAGES) {
                    err.append("الحد الأقصى ").append(MAX_IMAGES).append(" صور، الزيادة اتشالت. ");
                    break;
                }
                String mime = c.getContentResolver().getType(uri);
                if (mime == null || !mime.startsWith("image/")) {
                    err.append("ملف مش صورة اتشال. ");
                    continue;
                }
                String name = "img" + (++slot) + "." + extFor(mime, displayName(c, uri));
                File dst = new File(dir(c), name);
                long total = 0;
                InputStream in = c.getContentResolver().openInputStream(uri);
                if (in == null) { err.append("صورة ما اتفتحتش. "); continue; }
                OutputStream out = new FileOutputStream(dst);
                byte[] buf = new byte[65536];
                int r;
                while ((r = in.read(buf)) > 0) {
                    total += r;
                    if (total > MAX_BYTES_EACH) break;
                    out.write(buf, 0, r);
                }
                out.flush(); out.close(); in.close();
                if (total > MAX_BYTES_EACH) {
                    dst.delete();
                    err.append("صورة أكبر من 16MB اتشالت. ");
                    continue;
                }
                if (total == 0) { dst.delete(); err.append("صورة فاضية اتشالت. "); continue; }
                kept.put(name);
            }
            SenderEngine.p(c).edit().putString("image_files", kept.toString()).apply();
            o = state(c);
            if (err.length() > 0) o.put("error", err.toString().trim());
            SenderEngine.p(c).edit().putString("last",
                kept.length() > 0
                    ? "اتجهزت " + kept.length() + " صورة للإرسال مع الرسالة"
                    : "مفيش صور متجهزة").apply();
            BubbleService.update(c);
        } catch (Exception e) {
            try { o.put("error", "غلطة تجهيز الصور: " + e.getMessage()); } catch (Exception ignored) {}
        }
        return o;
    }

    /** Handle the picker result; call from MainActivity.onActivityResult (req 43). */
    static JSONObject onPickResult(Context c, int resultCode, Intent data) {
        List<Uri> uris = new ArrayList<>();
        if (resultCode == Activity.RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) {
                    Uri u = clip.getItemAt(i).getUri();
                    if (u != null) uris.add(u);
                }
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
        }
        return setFromUris(c, uris);
    }

    static void clear(Context c, boolean announce) {
        for (String n : names(c)) new File(dir(c), n).delete();
        // also sweep leftovers from a previous selection with other extensions
        File[] all = dir(c).listFiles();
        if (all != null) for (File f : all) f.delete();
        SenderEngine.p(c).edit().putString("image_files", "[]").apply();
        if (announce) {
            SenderEngine.p(c).edit().putString("last", "اتشالت الصور، الإرسال نص بس").apply();
            BubbleService.update(c);
        }
    }

    /**
     * Open the chat for `num` with the attached images + caption.
     * Returns true when the share intent was fired, false when there are no
     * images (caller should use the plain text deep link). Throws only when
     * both the share intent and the fallback fail, mirroring openChat().
     */
    static boolean openChatWithImages(Context c, String num, String caption) {
        List<String> files = names(c);
        if (files.isEmpty()) return false;
        String wa = SenderEngine.waPackage(c);
        String digits = SenderEngine.digits(num);
        try {
            ArrayList<Uri> uris = new ArrayList<>();
            for (String n : files) {
                Uri u = SenderFilesProvider.imageUri(n);
                uris.add(u);
                try {
                    c.grantUriPermission(wa, u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {}
            }
            Intent i;
            if (uris.size() == 1) {
                i = new Intent(Intent.ACTION_SEND);
                i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
            } else {
                i = new Intent(Intent.ACTION_SEND_MULTIPLE);
                i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            }
            i.setType("image/*");
            i.setPackage(wa);
            i.putExtra(Intent.EXTRA_TEXT, caption == null ? "" : caption);
            // WhatsApp-specific: target this exact chat instead of the picker.
            i.putExtra("jid", digits + "@s.whatsapp.net");
            ClipData clip = null;
            for (Uri u : uris) {
                if (clip == null) clip = ClipData.newUri(c.getContentResolver(), "images", u);
                else clip.addItem(new ClipData.Item(u));
            }
            if (clip != null) i.setClipData(clip);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            // Never stall a batch on images: fall back to the text deep link.
            SenderEngine.openChat(c, digits, caption == null ? "" : caption);
            return true;
        }
    }

    /**
     * The one-line SenderEngine.next() hook (see INTEGRATION.md):
     * images attached -> share intent, otherwise the existing deep link.
     */
    static void openChatAuto(final Context c, final String num, final String msg) {
        if (SenderVd.active(c)) {
            // background: launch on the virtual display via Shizuku shell.
            // Binder+shell block, so off the main thread; any failure falls
            // back to the normal on-screen flow for this lead.
            final List<String> files = names(c);
            new Thread(new Runnable() { public void run() {
                boolean ok;
                if (files.isEmpty()) {
                    ok = SenderVd.launchText(c, num, msg);
                } else {
                    StringBuilder csv = new StringBuilder();
                    for (int i = 0; i < files.size(); i++) {
                        if (i > 0) csv.append(',');
                        csv.append(SenderFilesProvider.imageUri(files.get(i)).toString());
                        try { c.grantUriPermission(SenderEngine.waPackage(c),
                            SenderFilesProvider.imageUri(files.get(i)),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
                    }
                    ok = SenderVd.launchImages(c, num, msg, csv.toString());
                }
                if (ok) SenderEngine.p(c).edit()
                    .putLong("launched_at", System.currentTimeMillis()).apply();
                if (!ok) {
                    new android.os.Handler(android.os.Looper.getMainLooper())
                        .post(new Runnable() { public void run() {
                            SenderEngine.stop(c, "الإرسال في الخلفية ما فتحش الشات ("+SenderVd.lastLaunchResult+") — وقفنا من غير ما نفتح واتساب قدامك ومن غير ما نتخطى الرقم. شغّل Shizuku ودوس ابدأ تاني");
                        }});
                }
            }}).start();
            return;
        }
        if (!SenderVd.modeOn(c)) {
            SenderEngine.p(c).edit().putLong("launched_at", System.currentTimeMillis()).apply();
            if (!openChatWithImages(c, num, msg)) SenderEngine.openChat(c, num, msg);
        }
    }

    /** Reopen the same chat WITHOUT text/images (watchdog inspection). */
    static void reopenChatAuto(final Context c, final String num) {
        if (SenderVd.active(c)) {
            new Thread(new Runnable() { public void run() {
                boolean ok = SenderVd.launchText(c, num, "");
                if (ok) SenderEngine.p(c).edit()
                    .putLong("launched_at", System.currentTimeMillis()).apply();
            }}).start();
            return;
        }
        if (!SenderVd.modeOn(c)) {
            SenderEngine.p(c).edit().putLong("launched_at", System.currentTimeMillis()).apply();
            SenderEngine.openChat(c, num, "");
        }
    }

    /**
     * Media preview can take a little longer to render than a text chat, so
     * the "no send happened" watchdog in SenderEngine.next() should use this
     * instead of the hardcoded 20000 when images are attached.
     */
    static long openTimeoutMs(Context c) { return hasImages(c) ? 22000L : 12000L; }
}
