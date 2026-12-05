package com.albrhi.tvwidget;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** First-run setup: when it is due, and how to start it again from Services. */
final class Setup {
    private Setup() { }

    static boolean done(Context c) { return Module.prefs(c).getBoolean("setup.done", false); }

    static void markDone(Context c) { Module.prefs(c).edit().putBoolean("setup.done", true).apply(); }

    /**
     * True only on a fresh install. An app that already has settings (an update from an older version) is marked done
     * silently: it must never ask an existing user to set everything up again.
     */
    static boolean started(Context c) { return Module.prefs(c).getBoolean("setup.started", false); }

    static void markStarted(Context c) { Module.prefs(c).edit().putBoolean("setup.started", true).apply(); }

    static boolean due(Context c) {
        if (done(c)) return false;
        if (started(c)) return true;                       // it began and was not finished: it comes back (its answers so far are kept)
        SharedPreferences ui = Theme.prefs(c), layout = c.getSharedPreferences("layout", Context.MODE_PRIVATE);
        if (!ui.getAll().isEmpty() || layout.getString("order", "").length() > 0) { markDone(c); return false; }
        return true;
    }

    static void start(Context c) {
        c.startActivity(new Intent(c, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
