package com.meyer.unified;
import android.content.*;
import android.graphics.PixelFormat;
import android.hardware.display.*;
import android.media.Image;
import android.media.ImageReader;
import android.os.*;
import android.view.Surface;
import java.io.*;
import java.lang.reflect.Constructor;
import java.net.URLEncoder;

/** Runs as shell (UID 2000) via Shizuku. Creates a TRUSTED virtual display
 *  (needs ADD_TRUSTED_DISPLAY, which shell holds) and launches WhatsApp on it,
 *  so the main screen stays free while the sender batch runs. Proven on the
 *  user's phone 2026-12-24 (displayId=6, SEND clicked, main screen untouched). */
public class VdShellService extends IVdService.Stub {
    private final Context base;
    private VirtualDisplay vd;
    private ImageReader reader;
    private HandlerThread handlerThread;
    private Handler handler;
    private volatile boolean keepAwakeOn=false;
    private volatile boolean alwaysUnlocked=false;
    private volatile int vdDisplayId=-1;
    private volatile String wakeMethod="none";
    private volatile String lastPulse="لسه ما حصلش";
    private Object vdWakeLock=null;
    private final Runnable pulseLoop=new Runnable(){public void run(){
        if(!keepAwakeOn)return;
        pulseInternal();
        Handler h=handler; if(h!=null)h.postDelayed(this,4000);
    }};

    private synchronized Handler ensureHandler() {
        if (handlerThread == null || !handlerThread.isAlive()) {
            handlerThread = new HandlerThread("meyer-vd-looper");
            handlerThread.start();
            handler = new Handler(handlerThread.getLooper());
        }
        return handler;
    }

    public VdShellService(Context ctx) { this.base = ctx; }
    public VdShellService() { this.base = null; }

    static class ShellContext extends ContextWrapper {
        ShellContext(Context b) { super(b); }
        @Override public String getPackageName() { return "com.android.shell"; }
        @Override public String getOpPackageName() { return "com.android.shell"; }
    }

    private String exec(String cmd) {
        try {
            java.lang.Process p = Runtime.getRuntime().exec(new String[]{"sh", "-c", cmd});
            StringBuilder out = new StringBuilder();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            BufferedReader e = new BufferedReader(new InputStreamReader(p.getErrorStream()));
            String l; while ((l = r.readLine()) != null) out.append(l).append('\n');
            while ((l = e.readLine()) != null) out.append(l).append('\n');
            int code = p.waitFor();
            return "exit=" + code + " " + out.toString().trim();
        } catch (Exception ex) { return "exec error: " + ex; }
    }

    @Override public String createDisplay(final int width, final int height, final int dpi) {
        // Binder threads have no Looper; ImageReader/VirtualDisplay need a Handler.
        // Run the whole creation on a dedicated HandlerThread and wait for it.
        final Handler h = ensureHandler();
        if (Looper.myLooper() == h.getLooper()) return createDisplayInternal(width, height, dpi);
        final String[] result = new String[]{"createDisplay error: timeout"};
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        h.post(new Runnable() { public void run() {
            try { result[0] = createDisplayInternal(width, height, dpi); }
            catch (Exception ex) { result[0] = "createDisplay error: " + ex; }
            finally { latch.countDown(); }
        }});
        try { latch.await(15, java.util.concurrent.TimeUnit.SECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return result[0];
    }

    private String createDisplayInternal(int width, int height, int dpi) {
        try {
            releaseDisplayInternal();
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                public void onImageAvailable(ImageReader r) {
                    try { Image im = r.acquireLatestImage(); if (im != null) im.close(); }
                    catch (Exception ignored) {}
                }
            }, ensureHandler());
            Surface surface = reader.getSurface();
            Constructor<DisplayManager> ctor = DisplayManager.class.getDeclaredConstructor(Context.class);
            ctor.setAccessible(true);
            DisplayManager dm = ctor.newInstance(new ShellContext(base));
            // PUBLIC|OWN_CONTENT_ONLY|SUPPORTS_TOUCH|ROTATES_WITH_CONTENT|DESTROY_CONTENT_ON_REMOVAL
            // |TRUSTED|OWN_DISPLAY_GROUP|TOUCH_FEEDBACK_DISABLED
            // |ALWAYS_UNLOCKED (1<<12, API33+): no KeyguardPresentation on this
            // display, so WhatsApp keeps rendering/clickable after the user
            // locks the phone with the power button. OWN_DISPLAY_GROUP also
            // gives it its own PowerGroup, separate from the physical panel.
            // (+OWN_FOCUS|STEAL_TOP_FOCUS_DISABLED on API34+)
            int flags = 1 | 8 | 64 | 128 | 256 | 1024 | 2048 | 8192;
            if (Build.VERSION.SDK_INT >= 33) flags |= 4096;
            if (Build.VERSION.SDK_INT >= 34) flags |= 16384 | 32768;
            try {
                vd = dm.createVirtualDisplay("meyer-sender-vd", width, height, dpi, surface, flags);
            } catch (Exception first) {
                // keep ALWAYS_UNLOCKED in the first fallback; drop only the
                // focus/touch-feedback extras that some OEM builds reject
                int mid = 1 | 8 | 64 | 128 | 256 | 1024 | 2048
                        | (Build.VERSION.SDK_INT >= 33 ? 4096 : 0);
                try {
                    vd = dm.createVirtualDisplay("meyer-sender-vd", width, height, dpi, surface, mid);
                    vdDisplayId = vd.getDisplay().getDisplayId(); alwaysUnlocked = (mid & 4096) != 0;
                    return "displayId=" + vdDisplayId + " flags=" + mid
                         + " alwaysUnlocked=" + ((mid & 4096) != 0)
                         + " (fallback flags, first: " + first + ")";
                } catch (Exception second) {
                    int basic = 1 | 8 | 64 | 128 | 256 | 1024 | 2048;
                    vd = dm.createVirtualDisplay("meyer-sender-vd", width, height, dpi, surface, basic);
                    vdDisplayId = vd.getDisplay().getDisplayId(); alwaysUnlocked = false;
                    return "displayId=" + vdDisplayId + " flags=" + basic
                         + " alwaysUnlocked=false (basic fallback, first: " + first + ")";
                }
            }
            vdDisplayId = vd.getDisplay().getDisplayId(); alwaysUnlocked = (flags & 4096) != 0;
            return "displayId=" + vdDisplayId + " uid=" + android.os.Process.myUid()
                 + " sdk=" + Build.VERSION.SDK_INT + " flags=" + flags
                 + " alwaysUnlocked=" + ((flags & 4096) != 0);
        } catch (Exception ex) { return "createDisplay error: " + ex; }
    }

    static String normalize(String number) {
        String d = number == null ? "" : number.replaceAll("[^0-9]", "");
        if (d.startsWith("00")) d = d.substring(2);
        if (d.length() == 9 && d.startsWith("5")) return "966" + d;
        if (d.length() == 11 && d.startsWith("01")) return "20" + d.substring(1);
        return d;
    }

    @Override public String launchWhatsApp(int displayId, String pkg, String number, String text) {
        String digits = normalize(number);
        if (digits.length() < 10 || digits.length() > 15) return "bad number";
        if (!"com.whatsapp".equals(pkg) && !"com.whatsapp.w4b".equals(pkg)) return "bad pkg";
        String enc; try { enc = URLEncoder.encode(text == null ? "" : text, "UTF-8"); }
        catch (Exception e) { enc = ""; }
        String url = "https://wa.me/" + digits + "?text=" + enc;
        return exec("am start --display " + displayId
            + " -a android.intent.action.VIEW -d '" + url + "' -p " + pkg + " -f 0x10000000");
    }

    static String shq(String v) {
        return "'" + (v == null ? "" : v.replace("'", "'\\''")) + "'";
    }

    @Override public String launchImages(int displayId, String pkg, String number, String text, String urisCsv) {
        String digits = normalize(number);
        if (digits.length() < 10 || digits.length() > 15) return "bad number";
        if (!"com.whatsapp".equals(pkg) && !"com.whatsapp.w4b".equals(pkg)) return "bad pkg";
        String[] uris = (urisCsv == null || urisCsv.isEmpty()) ? new String[0] : urisCsv.split(",");
        if (uris.length == 0) return "no images";
        for (String u : uris) if (!u.startsWith("content://com.meyer.unified.senderfiles/")) return "bad uri";
        StringBuilder cmd = new StringBuilder("am start --display ").append(displayId)
            .append(" --grant-read-uri-permission")
            .append(" -a ").append(uris.length == 1
                ? "android.intent.action.SEND" : "android.intent.action.SEND_MULTIPLE")
            .append(" -t image/* -p ").append(pkg)
            .append(" --es android.intent.extra.TEXT ").append(shq(text))
            .append(" --es jid ").append(shq(digits + "@s.whatsapp.net"));
        if (uris.length == 1) {
            cmd.append(" --eu android.intent.extra.STREAM ").append(shq(uris[0]));
        } else {
            StringBuilder joined = new StringBuilder();
            for (int i = 0; i < uris.length; i++) { if (i > 0) joined.append(','); joined.append(uris[i]); }
            cmd.append(" --eua android.intent.extra.STREAM ").append(shq(joined.toString()));
        }
        cmd.append(" -f 0x10000001");
        return exec(cmd.toString());
    }

    @Override public String pressBack(int displayId) {
        // VD only: a plain "input keyevent 4" would press Back on the user's
        // main screen while they are using the phone. Never fall back to it.
        return exec("input -d " + displayId + " keyevent 4");
    }

    @Override public String releaseDisplay() {
        Handler h = handler;
        if (h == null || Looper.myLooper() == h.getLooper()) return releaseDisplayInternal();
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        h.post(new Runnable() { public void run() {
            try { releaseDisplayInternal(); } finally { latch.countDown(); }
        }});
        try { latch.await(5, java.util.concurrent.TimeUnit.SECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return "released";
    }

    private String releaseDisplayInternal() {
        keepAwakeOn=false; alwaysUnlocked=false; vdDisplayId=-1;
        releaseVdWakeLock();
        try { if (vd != null) { vd.release(); vd = null; } } catch (Exception ignored) {}
        try { if (reader != null) { reader.close(); reader = null; } } catch (Exception ignored) {}
        return "released";
    }

    // ---- per-display keep-awake (locked sending) -------------------------
    // ALWAYS_UNLOCKED removes the keyguard from this display but does NOT
    // keep its power group awake: pressing power can still put the VD to
    // sleep, WhatsApp stops rendering, accessibility windows vanish or
    // report isVisibleToUser=false, and no send press/verify happens.
    // While a batch runs we therefore hold this display awake -- ONLY
    // this display, and only when it was created OWN_DISPLAY_GROUP +
    // ALWAYS_UNLOCKED, so the physical panel is never woken.
    @Override public String setKeepAwake(boolean on) {
        if (on && (vd == null || vdDisplayId <= 0 || !alwaysUnlocked)) {
            keepAwakeOn = false;
            return "keepAwake=off reason=" + (vd == null ? "no-display" : "not-always-unlocked")
                 + " displayId=" + vdDisplayId;
        }
        boolean was = keepAwakeOn;
        keepAwakeOn = on;
        Handler h = ensureHandler();
        if (on && !was) { h.removeCallbacks(pulseLoop); h.post(pulseLoop); }
        if (!on) { h.removeCallbacks(pulseLoop); releaseVdWakeLock(); }
        return "keepAwake=" + (on ? "on" : "off") + " displayId=" + vdDisplayId
             + " method=" + wakeMethod + " last=" + lastPulse;
    }
    @Override public String pulse() { return pulseInternal(); }
    private synchronized String pulseInternal() {
        if (vd == null || vdDisplayId <= 0 || !alwaysUnlocked) {
            lastPulse = "no-vd"; return "pulse=skip displayId=" + vdDisplayId;
        }
        StringBuilder tried = new StringBuilder();
        // 1) Per-display wake lock via hidden WakeLock.acquire(timeout, displayId)
        if (tryVdWakeLock(tried)) { wakeMethod = "vd-wakelock"; }
        // 2) IPowerManager.userActivity(displayId, ...) pulse
        else if (tryUserActivity(tried)) { wakeMethod = "userActivity"; }
        // 3) Targeted WAKEUP key injection on the VD only (never main screen)
        else {
            String r = exec("input -d " + vdDisplayId + " keyevent 224");
            tried.append("input224:").append(r.startsWith("exit=0") ? "ok" : r).append(' ');
            wakeMethod = r.startsWith("exit=0") ? "input-wakeup-vd" : "none";
        }
        lastPulse = wakeMethod + " @" + System.currentTimeMillis() + " " + tried.toString().trim();
        return "pulse=" + wakeMethod + " displayId=" + vdDisplayId + " " + tried.toString().trim();
    }
    private boolean tryVdWakeLock(StringBuilder tried) {
        try {
            if (vdWakeLock == null) {
                android.os.PowerManager pm = (android.os.PowerManager)
                    new ShellContext(base).getSystemService(Context.POWER_SERVICE);
                if (pm == null) { tried.append("wl:no-pm "); return false; }
                vdWakeLock = pm.newWakeLock(
                    android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK, "MeyerLife:VdDisplay");
                vdWakeLock.getClass().getMethod("setReferenceCounted", boolean.class)
                    .invoke(vdWakeLock, false);
            }
            java.lang.reflect.Method acq = vdWakeLock.getClass()
                .getMethod("acquire", long.class, int.class);
            acq.invoke(vdWakeLock, 30000L, vdDisplayId);
            tried.append("wl:ok ");
            return true;
        } catch (Exception e) { tried.append("wl:").append(e.getClass().getSimpleName()).append(' '); return false; }
    }
    private void releaseVdWakeLock() {
        try {
            if (vdWakeLock != null) {
                Object held = vdWakeLock.getClass().getMethod("isHeld").invoke(vdWakeLock);
                if (Boolean.TRUE.equals(held))
                    vdWakeLock.getClass().getMethod("release").invoke(vdWakeLock);
            }
        } catch (Exception ignored) {}
    }
    private boolean tryUserActivity(StringBuilder tried) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Object binder = sm.getMethod("getService", String.class).invoke(null, "power");
            if (binder == null) { tried.append("ua:no-binder "); return false; }
            Class<?> stub = Class.forName("android.os.IPowerManager$Stub");
            Object pm = stub.getMethod("asInterface", android.os.IBinder.class).invoke(null, binder);
            long now = SystemClock.uptimeMillis();
            // userActivity(displayId, eventTime, eventType=OTHER(0), flags=0);
            // fall back to the older (eventTime,eventType,flags,displayId) order
            try {
                pm.getClass().getMethod("userActivity", int.class, long.class, int.class, int.class)
                    .invoke(pm, vdDisplayId, now, 0, 0);
            } catch (NoSuchMethodException e) {
                pm.getClass().getMethod("userActivity", long.class, int.class, int.class, int.class)
                    .invoke(pm, now, 0, 0, vdDisplayId);
            }
            tried.append("ua:ok ");
            return true;
        } catch (Exception e) {
            Throwable c = e instanceof java.lang.reflect.InvocationTargetException
                ? ((java.lang.reflect.InvocationTargetException) e).getCause() : e;
            tried.append("ua:").append(c == null ? "?" : c.getClass().getSimpleName()).append(' ');
            return false;
        }
    }
    @Override public void destroy() { releaseDisplay(); System.exit(0); }
}
