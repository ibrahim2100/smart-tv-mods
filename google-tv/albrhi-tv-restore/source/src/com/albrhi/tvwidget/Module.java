package com.albrhi.tvwidget;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;

/**
 * One service of the platform (lights, AC, prayer times…). A module says what it needs from the device, whether it is
 * linked, and how to set it up; {@link Registry} turns that into a {@link ServiceState} and the screens only read that.
 * Adding a service later (cameras, curtains, sensors) is one more subclass registered there: the Core does not change.
 */
abstract class Module {
    final String id, title;
    final int icon;
    /** One line shown in Services: what it does. */
    final String about;

    Module(String id, String title, int icon, String about) { this.id = id; this.title = title; this.icon = icon; this.about = about; }

    /** Can this device do it at all (hardware or app present)? */
    abstract boolean supported(Context c);

    /** Is it set up (devices or a token linked)? Services that need no linking are always linked. */
    boolean linked(Context c) { return true; }

    /** Is it reachable right now? Modules that cannot tell say true. */
    boolean healthy(Context c) { return true; }

    boolean defaultEnabled() { return true; }

    /** The key in the "ui" preferences when the setting already lives there (older flags keep their place), else null. */
    String uiKey() { return null; }

    /** Opens the page that links or manages it (null: nothing to set up). */
    Runnable setup(Context c, View anchor, Runnable onClose) { return null; }

    final boolean enabled(Context c) {
        String k = uiKey();
        return k != null ? Theme.prefs(c).getBoolean(k, defaultEnabled()) : prefs(c).getBoolean(id + ".on", defaultEnabled());
    }

    final void setEnabled(Context c, boolean on) {
        String k = uiKey();
        if (k != null) Theme.set(c, k, on);
        else { prefs(c).edit().putBoolean(id + ".on", on).apply(); Theme.notifyChanged(); }
        onToggled(c, on);
    }

    /** Hook for a module that has background work to start or stop. */
    void onToggled(Context c, boolean on) { }

    static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("modules", Context.MODE_PRIVATE); }
}
