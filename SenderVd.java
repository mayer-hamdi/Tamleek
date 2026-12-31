package com.meyer.unified;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import org.json.JSONObject;
import rikka.shizuku.Shizuku;
import java.util.regex.*;

/**
 * Background sending on a Shizuku trusted virtual display (proven on the
 * user's phone 2026-12-24 with the standalone VD prototype: displayId=6,
 * WhatsApp opened + SEND clicked there, main screen untouched).
 *
 * SenderEngine keeps owning tier/cap/queue/report. This class only owns the
 * Shizuku binding + virtual display lifecycle and launching WhatsApp on it.
 * Every failure path returns false so SenderEngine falls back to the normal
 * on-screen flow instead of stalling a batch.
 */
public class SenderVd {
    static IVdService svc;
    static int displayId = -1;
    static String status = "لسه ما اتجهزش";
    static boolean listenersRegistered = false;
    static Runnable pendingReady, pendingFail;
    static Context appCtx;
    static volatile String keepAwakeDiag = "لسه ما اتفعّلش";
    /** Hold ONLY the virtual display awake while a batch runs (locked
     *  sending). No-op unless the VD is ALWAYS_UNLOCKED in its own power
     *  group, so the physical panel is never woken. Async: binder call. */
    static void setKeepAwake(final Context c, final boolean on) {
        if (svc == null) { if (on) keepAwakeDiag = "مفيش خدمة Shizuku"; return; }
        if (on && !SenderEngine.p(c).getBoolean("vd_always_unlocked", false)) {
            keepAwakeDiag = "الشاشة الافتراضية من غير always-unlocked — مش هنصحّي الشاشة الرئيسية";
            return;
        }
        new Thread(new Runnable() { public void run() {
            try { keepAwakeDiag = svc.setKeepAwake(on); }
            catch (Throwable e) { keepAwakeDiag = "غلطة keepAwake: " + e; }
        }}).start();
    }
    static void pulse(final Context c) {
        if (svc == null || !active(c)) return;
        new Thread(new Runnable() { public void run() {
            try { keepAwakeDiag = svc.pulse(); }
            catch (Throwable e) { keepAwakeDiag = "غلطة pulse: " + e; }
        }}).start();
    }

    static boolean modeOn(Context c) {
        return SenderEngine.p(c).getBoolean("vd_mode", true);
    }
    static void setMode(Context c, boolean on) {
        SenderEngine.p(c).edit().putBoolean("vd_mode", on)
            .putString("last", on ? "الإرسال في الخلفية (شاشة افتراضية) مفعّل"
                                  : "الإرسال العادي على الشاشة").apply();
        if (!on) release(c);
        BubbleService.update(c);
    }
    static boolean active(Context c) {
        return modeOn(c) && svc != null && displayId > 0
            && SenderEngine.p(c).getBoolean("vd_active", false);
    }
    static boolean shizukuRunning() {
        try { return Shizuku.pingBinder(); } catch (Throwable e) { return false; }
    }
    static boolean shizukuPerm() {
        try { return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (Throwable e) { return false; }
    }
    static JSONObject state(Context c) {
        JSONObject o = new JSONObject();
        try {
            o.put("vdMode", modeOn(c));
            o.put("vdActive", active(c));
            o.put("vdAlwaysUnlocked", SenderEngine.p(c).getBoolean("vd_always_unlocked", false));
            o.put("vdDisplay", displayId);
            o.put("vdStatus", status);
            o.put("shizukuRunning", shizukuRunning());
            o.put("shizukuPerm", shizukuPerm());
            o.put("vdKeepAwake", keepAwakeDiag);
        } catch (Exception ignored) {}
        return o;
    }

    static final ServiceConnection conn = new ServiceConnection() {
        public void onServiceConnected(ComponentName n, IBinder b) {
            svc = IVdService.Stub.asInterface(b);
            status = "خدمة Shizuku مربوطة";
            createDisplay();
        }
        public void onServiceDisconnected(ComponentName n) {
            svc = null; displayId = -1; status = "خدمة Shizuku اتفصلت";
            if (appCtx != null) SenderEngine.p(appCtx).edit().putBoolean("vd_active", false).apply();
        }
    };

    static synchronized void registerListeners(final Context c) {
        if (listenersRegistered) return;
        listenersRegistered = true;
        try {
            Shizuku.addRequestPermissionResultListener(new Shizuku.OnRequestPermissionResultListener() {
                public void onRequestPermissionResult(int code, int result) {
                    if (result == PackageManager.PERMISSION_GRANTED) { status = "الصلاحية اتوافق عليها ✓ بيجهّز الشاشة الافتراضية…"; bind(c); }
                    else { status = "صلاحية Shizuku اترفضت — دوس فعّل تاني ووافق على Allow"; failPending(); }
                }
            });
        } catch (Throwable ignored) {}
    }

    /** User pressed the setup button: ping -> permission -> bind -> display.
     *  Status is set SYNCHRONOUSLY before returning so the state the button
     *  reads back already shows what happened (previously everything was
     *  posted async and the UI refreshed with the old status = "nothing"). */
    static void setup(final Context c) {
      try { setupInner(c); }
      catch (Throwable e) { status = "غلطة تجهيز الخلفية: " + e; }
    }
    static void setupInner(final Context c) {
        appCtx = c.getApplicationContext();
        registerListeners(c);
        status = "بيفحص Shizuku…";
        if (!shizukuRunning()) {
            status = "Shizuku مش شغال — افتح تطبيق Shizuku ودوس Start (Wireless debugging على Wi-Fi) وبعدين ارجع دوس تاني";
            return;
        }
        if (!shizukuPerm()) {
            status = "Shizuku شغال — مستني موافقتك على الصلاحية، وافق على اللي هيظهر";
            new Handler(Looper.getMainLooper()).post(new Runnable() { public void run() {
                try { Shizuku.requestPermission(7); }
                catch (Throwable e) { status = "غلطة طلب صلاحية Shizuku: " + e.getMessage(); }
            }});
            return;
        }
        status = "Shizuku شغال والصلاحية ممنوحة — بيجهّز الشاشة الافتراضية…";
        new Handler(Looper.getMainLooper()).post(new Runnable() { public void run() {
            if (svc != null && displayId > 0) {
                status = "الإرسال في الخلفية جاهز ✓ شاشة افتراضية " + displayId;
            } else if (svc != null) createDisplay(); else bind(c);
        }});
    }

    static void bind(final Context c) {
        appCtx = c.getApplicationContext();
        registerListeners(c);
        try {
            Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                new ComponentName(c.getPackageName(), VdShellService.class.getName()))
                .daemon(false).processNameSuffix("vd").debuggable(true)
                .version(7).tag("meyer-life-vd");
            Shizuku.bindUserService(args, conn);
            status = "بيربط خدمة الشاشة الافتراضية…";
        } catch (Throwable e) {
            status = "غلطة ربط Shizuku: " + e;
            failPending();
        }
    }

    static void createDisplay() {
        final Context c = appCtx;
        if (c == null || svc == null) { failPending(); return; }
        new Thread(new Runnable() { public void run() {
            try {
                android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
                // Render WhatsApp at reduced resolution on the VD: nobody sees
                // it, and full-res rendering + ImageReader frames compete
                // with the user's keyboard/apps for GPU/CPU.
                float scale=Math.min(1f,Math.min(480f/dm.widthPixels,960f/dm.heightPixels));
                int vw=Math.max(480,Math.round(dm.widthPixels*scale));
                int vh=Math.max(854,Math.round(dm.heightPixels*scale));
                int vdpi=Math.max(180,Math.round(dm.densityDpi*scale));
                String r = svc.createDisplay(vw, vh, vdpi);
                Matcher m = Pattern.compile("displayId=(\\d+)").matcher(r == null ? "" : r);
                if (!m.find()) {
                    displayId = -1; status = "الشاشة الافتراضية ما اتعملتش: " + r;
                    failPending(); return;
                }
                displayId = Integer.parseInt(m.group(1));
                boolean alwaysUnlocked = r != null && r.contains("alwaysUnlocked=true");
                SenderEngine.p(c).edit().putInt("vd_display", displayId)
                    .putBoolean("vd_active", true)
                    .putBoolean("vd_always_unlocked", alwaysUnlocked).apply();
                status = "شاشة افتراضية جاهزة (" + displayId + ") — شاشتك حرة"
                    + (alwaysUnlocked ? "، وتقدر تقفل الموبايل والإرسال يكمل" : "");
                BubbleService.update(c);
                Runnable ok;
                synchronized (SenderVd.class) { ok = pendingReady; pendingReady = null; pendingFail = null; }
                if (ok != null) new Handler(Looper.getMainLooper()).post(ok);
            } catch (Throwable e) {
                displayId = -1; status = "غلطة إنشاء الشاشة: " + e;
                failPending();
            }
        }}).start();
    }

    static void failPending() {
        Runnable f;
        synchronized (SenderVd.class) { f = pendingFail; pendingReady = null; pendingFail = null; }
        if (appCtx != null) SenderEngine.p(appCtx).edit().putBoolean("vd_active", false).apply();
        if (f != null) new Handler(Looper.getMainLooper()).post(f);
    }

    /**
     * Make sure the virtual display is up, then run onReady on the main
     * thread. Any problem (Shizuku off, no permission, bind/display error,
     * 25s timeout) runs onFail instead so the batch falls back to normal.
     */
    static void ensure(final Context c, final Runnable onReady, final Runnable onFail) {
        appCtx = c.getApplicationContext();
        if (svc != null && displayId > 0) {
            SenderEngine.p(c).edit().putBoolean("vd_active", true).apply();
            new Handler(Looper.getMainLooper()).post(onReady);
            return;
        }
        synchronized (SenderVd.class) { pendingReady = onReady; pendingFail = onFail; }
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() {
            boolean still;
            synchronized (SenderVd.class) { still = pendingFail == onFail; }
            if (still && !(svc != null && displayId > 0)) {
                status = "الشاشة الافتراضية أخدت وقت طويل";
                failPending();
            }
        }}, 25000);
        if (!shizukuRunning()) { status = "Shizuku مش شغال"; failPending(); return; }
        if (!shizukuPerm()) { status = "مستني موافقة صلاحية Shizuku… وافق عليها عشان الإرسال يفضل في الخلفية";
            try { Shizuku.requestPermission(7); } catch (Throwable e) { status = "غلطة طلب الصلاحية: " + e; failPending(); }
            return; }
        if (svc != null) createDisplay(); else bind(c);
    }

    /** Launch text chat on the VD. Blocking (binder+shell): call off main. */
    static String lastLaunchResult = "";
    static boolean launchText(Context c, String num, String msg) {
        if (!active(c)) { lastLaunchResult = "vd inactive"; return false; }
        try {
            String r = svc.launchWhatsApp(displayId, SenderEngine.waPackage(c),
                SenderEngine.normalizeNumber(num), msg);
            lastLaunchResult = r == null ? "null" : r;
            return r != null && r.startsWith("exit=0");
        } catch (Throwable e) { status = "غلطة فتح واتساب في الخلفية: " + e; return false; }
    }

    /** Launch image share on the VD. Blocking: call off main. */
    static boolean launchImages(Context c, String num, String msg, String urisCsv) {
        if (!active(c)) { lastLaunchResult = "vd inactive"; return false; }
        try {
            String r = svc.launchImages(displayId, SenderEngine.waPackage(c),
                SenderEngine.normalizeNumber(num), msg, urisCsv);
            lastLaunchResult = r == null ? "null" : r;
            return r != null && r.startsWith("exit=0");
        } catch (Throwable e) { status = "غلطة فتح الصور في الخلفية: " + e; return false; }
    }

    /** Back on the VD only — never touches the user's main screen. */
    static void pressBack(final Context c) {
        if (!active(c)) { if (!modeOn(c)) SenderAccessibility.pressBack(); return; }
        final int d = displayId;
        new Thread(new Runnable() { public void run() {
            try { if (svc != null) svc.pressBack(d); } catch (Throwable ignored) {}
        }}).start();
    }

    /** Batch stopped: keep the display + its always-unlocked capability
     *  ready for the next start. Tearing it down here cleared the
     *  capability flag and raced a quick restart into "cannot send while
     *  locked" / a display dying mid-batch. */
    static void suspend(final Context c) {
        setKeepAwake(c, false);
        SenderEngine.p(c).edit().putBoolean("vd_active", false).apply();
    }

    static void release(final Context c) {
        SenderEngine.p(c).edit().putBoolean("vd_active", false).apply();
        displayId = -1;
        if (svc == null) { return; }
        new Thread(new Runnable() { public void run() {
            try { svc.releaseDisplay(); } catch (Throwable ignored) {}
        }}).start();
    }
}
