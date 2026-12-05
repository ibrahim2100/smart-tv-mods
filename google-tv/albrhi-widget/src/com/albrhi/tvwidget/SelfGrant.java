package com.albrhi.tvwidget;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/**
 * The app giving itself the permissions it is missing, through this TV's own ADB daemon, so a TV-only install
 * (no computer) ends up complete. One approval of the TV's "Allow USB debugging?" box, then every missing permission
 * is granted by fixed `appops set` / `pm grant` commands for this app's own package only. USB debugging itself must
 * be switched on by the user in Developer options: no app can do that.
 */
final class SelfGrant {
    private SelfGrant() { }

    static String command(String id, String pkg) { return GrantCommands.command(id, pkg); }

    static List<String> missingIds(Context c) {
        List<String> l = new ArrayList<String>();
        for (Perms.Item i : Perms.list(c)) if (!i.ok && command(i.id, c.getPackageName()) != null) l.add(i.id);
        return l;
    }

    /**
     * Grants everything that is missing in one shell line. Android may restart this app when a permission changes, so the
     * whole list goes out as a single command (it finishes even if the app is restarted); the result is read afterwards.
     */
    static void grantAll(final Context ctx, final Shell.Result r) {
        final Context c = ctx.getApplicationContext();
        List<String> ids = missingIds(c);
        if (ids.isEmpty()) { r.done(true, "كل الصلاحيات مفعّلة"); return; }
        StringBuilder cmd = new StringBuilder();
        for (String id : ids) cmd.append(cmd.length() > 0 ? "; " : "").append(command(id, c.getPackageName()));
        final int before = ids.size();
        final Handler h = new Handler(Looper.getMainLooper());
        Shell.async(c, cmd.toString(), "", new Shell.Result() { public void done(boolean ok, final String message) {
            if (!ok) { r.done(false, message); return; }
            new Thread(new Runnable() { public void run() {
                try { Thread.sleep(1500); } catch (InterruptedException ignored) { }
                ControlService.ensureEnabled(c);                 // the remote-button service switches itself on once WRITE_SECURE_SETTINGS is held
                final int left = missingIds(c).size();
                h.post(new Runnable() { public void run() {
                    r.done(left == 0, left == 0 ? "فُعّلت " + before + " صلاحية" : "بقي " + left + " صلاحية. افتح الصفحة مرة ثانية وأعد المحاولة");
                } });
            } }).start();
        } });
    }
}
