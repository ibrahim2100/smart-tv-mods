package com.albrhi.tvwidget;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.File;

/** Runs fixed shell commands on this TV through its own ADB daemon (see {@link Adb}), off the UI thread, with plain error messages. */
final class Shell {
    private Shell() { }

    static final String HOST = "127.0.0.1";
    static final int PORT = 5555;

    interface Result { void done(boolean ok, String message); }

    static Adb.Key key(Context c) throws Exception { return Adb.key(new File(c.getApplicationContext().getFilesDir(), "adb")); }

    static String run(Context c, String command) throws Exception { return Adb.shell(key(c), HOST, PORT, command, 45000); }

    /** The user-facing reason for a failed attempt. */
    static String explain(Context c, Throwable t) {
        if (t instanceof Adb.AuthException) {
            return HomeSwitch.adbOn(c) ? "لم تُقبل نافذة «السماح بتصحيح USB» على الشاشة. اضغط «السماح دائمًا» ثم أعد المحاولة"
                    : "فعّل «تصحيح USB» من خيارات المطوّر في إعدادات التلفزيون ثم أعد المحاولة";
        }
        if (t instanceof java.net.ConnectException) return "تصحيح ADB عبر الشبكة غير مفعّل. فعّله من خيارات المطوّر (تصحيح USB / Wireless debugging) ثم أعد المحاولة";
        return "تعذّر التنفيذ: " + t.getClass().getSimpleName();
    }

    /** Runs one command line on a background thread and reports on the main thread. {@code okText} is shown on success. */
    static void async(Context ctx, final String command, final String okText, final Result r) {
        final Context c = ctx.getApplicationContext();
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { public void run() {
            boolean ok;
            String msg;
            try {
                if (!HomeSwitch.adbOn(c)) throw new Adb.AuthException("off");
                Shell.run(c, command);
                ok = true;
                msg = okText;
            } catch (Throwable t) {
                ok = false;
                msg = explain(c, t);
            }
            final boolean fOk = ok;
            final String fMsg = msg;
            h.post(new Runnable() { public void run() { r.done(fOk, fMsg); } });
        } }, "shell").start();
    }
}
