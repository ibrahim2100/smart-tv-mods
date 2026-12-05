package com.albrhi.tvwidget;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Brings saved settings forward when the app is updated, so an update never asks you to set things up again.
 * Each step runs once, in order; add a case when a stored setting changes shape.
 */
final class Migrations {
    private Migrations() { }

    static final int CURRENT = 1;

    static void run(Context c) {
        SharedPreferences p = Module.prefs(c);
        int v = p.getInt("schema", 0);
        if (v >= CURRENT) return;
        // 0 -> 1: the module flags are new. Nothing to move: the older flags (prayer, sports, weather, inputoffer) stay in "ui".
        p.edit().putInt("schema", CURRENT).apply();
    }
}
