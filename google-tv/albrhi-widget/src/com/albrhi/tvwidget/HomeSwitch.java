package com.albrhi.tvwidget;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Makes Albrhi Home the TV's main Home, and gives everything back. Switching a launcher off needs the shell, so the app asks
 * this TV's own ADB daemon (see {@link Adb}); nothing is deleted, only `pm disable-user` / `pm enable` on the known stock
 * launchers, plus the default-Home choice. Every command here is a fixed string built from the constant package names below.
 * After a switch the result is checked, and a failed "make main" rolls itself back, so the Home button never ends up with
 * nobody to answer it (Android's own fallback Home is never touched).
 */
final class HomeSwitch {
    private HomeSwitch() { }

    /** Google's launchers, as shipped on Google TV and Android TV. Only these are ever switched off. */
    static final String[] STOCK = {"com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher", "com.google.android.leanbacklauncher"};
    /** Google TV's first-run screen: it also answers the Home button on some TVs, so it is switched off only if it still does. */
    static final String SETUP = "com.google.android.tungsten.setupwraith";

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 5555;

    interface Result { void done(boolean ok, String message); }

    // ---- state (readable without any permission) ------------------------------------------------

    static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Throwable t) { return false; }
    }

    static boolean enabled(Context c, String pkg) {
        try {
            int s = c.getPackageManager().getApplicationEnabledSetting(pkg);
            if (s == PackageManager.COMPONENT_ENABLED_STATE_DISABLED || s == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER) return false;
            return c.getPackageManager().getApplicationInfo(pkg, 0).enabled;
        } catch (Throwable t) { return false; }
    }

    /** The package that answers the Home button right now. */
    static String currentHome(Context c) {
        try {
            ResolveInfo ri = c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
            return ri == null || ri.activityInfo == null ? "" : ri.activityInfo.packageName;
        } catch (Throwable t) { return ""; }
    }

    static boolean isMain(Context c) { return c.getPackageName().equals(currentHome(c)); }

    /** Stock launchers that exist on this TV and are switched on: what "make main" will switch off. */
    static List<String> toSwitchOff(Context c) {
        List<String> l = new ArrayList<String>();
        for (String p : STOCK) if (installed(c, p) && enabled(c, p)) l.add(p);
        return l;
    }

    /** Stock launchers that exist but are switched off: what "restore" will switch on. */
    static List<String> toSwitchOn(Context c) {
        List<String> l = new ArrayList<String>();
        for (String p : STOCK) if (installed(c, p) && !enabled(c, p)) l.add(p);
        if (installed(c, SETUP) && !enabled(c, SETUP)) l.add(SETUP);
        return l;
    }

    static boolean adbOn(Context c) {
        try { return Settings.Global.getInt(c.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1; } catch (Throwable t) { return false; }
    }

    // ---- the two actions ------------------------------------------------------------------------

    static void makeMain(Context c, Result r) { run(c, true, r); }

    static void restore(Context c, Result r) { run(c, false, r); }

    private static void run(Context ctx, final boolean main, final Result r) {
        final Context c = ctx.getApplicationContext();
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { public void run() {
            boolean ok;
            String msg;
            try {
                if (!adbOn(c)) throw new Adb.AuthException("off");
                Adb.Key key = Adb.key(new File(c.getFilesDir(), "adb"));
                String me = c.getPackageName();
                if (main) {
                    for (String p : toSwitchOff(c)) sh(key, "pm disable-user --user 0 " + p);
                    sh(key, "cmd package set-home-activity " + me + "/.HomeActivity");
                    sleep(1500);
                    if (!isMain(c) && installed(c, SETUP) && enabled(c, SETUP)) {      // another screen still answers: switch that one off too
                        sh(key, "pm disable-user --user 0 " + SETUP);
                        sh(key, "cmd package set-home-activity " + me + "/.HomeActivity");
                        sleep(1500);
                    }
                    ok = isMain(c);
                    if (!ok) {                                                           // never leave the Home button without an owner: put everything back
                        undo(key, c);
                        msg = "ما قدر التلفزيون يجعلها الرئيسية، ورجّعنا كل شيء كما كان";
                    } else {
                        msg = "Albrhi Home صارت الرئيسية";
                    }
                } else {
                    undo(key, c);
                    sleep(1500);
                    ok = !isMain(c);
                    msg = ok ? "رجعت الواجهة الأصلية (" + currentHome(c) + ")" : "تم تفعيل الواجهة الأصلية، لكن Albrhi Home ما زالت هي المختارة. اختر الرئيسية من إعدادات التلفزيون";
                }
            } catch (Adb.AuthException e) {
                ok = false;
                msg = adbOn(c) ? "لم تُقبل نافذة «السماح بتصحيح USB» على الشاشة. اضغط «السماح دائمًا» ثم أعد المحاولة"
                        : "فعّل «تصحيح USB» من خيارات المطوّر في إعدادات التلفزيون ثم أعد المحاولة";
            } catch (java.net.ConnectException e) {
                ok = false;
                msg = "تصحيح ADB عبر الشبكة غير مفعّل. فعّله من خيارات المطوّر (تصحيح USB / Wireless debugging) ثم أعد المحاولة";
            } catch (Throwable t) {
                ok = false;
                msg = "تعذّر التنفيذ: " + t.getClass().getSimpleName();
            }
            final boolean fOk = ok;
            final String fMsg = msg;
            h.post(new Runnable() { public void run() { r.done(fOk, fMsg); } });
        } }, "home-switch").start();
    }

    /** Everything back: the stock launchers switched on, our default-Home choice cleared, the Home button pressed once. */
    private static void undo(Adb.Key key, Context c) throws Exception {
        for (String p : toSwitchOn(c)) sh(key, "pm enable " + p);
        sh(key, "pm clear-package-preferred-activities " + c.getPackageName());
        sh(key, "input keyevent KEYCODE_HOME");
    }

    private static String sh(Adb.Key key, String cmd) throws Exception { return Adb.shell(key, HOST, PORT, cmd, 45000); }

    private static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) { } }

    static String describe(Context c, String pkg) {
        if (pkg == null || pkg.length() == 0) return "غير معروفة";
        if (pkg.equals(c.getPackageName())) return "Albrhi Home";
        if (Arrays.asList(STOCK).contains(pkg)) return "Google TV";
        return pkg;
    }
}
