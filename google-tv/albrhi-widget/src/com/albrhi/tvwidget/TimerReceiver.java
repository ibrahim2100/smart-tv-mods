package com.albrhi.tvwidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Wakes the app for the sleep timer and for the prayer cards. */
public class TimerReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (a == null) return;
        try {
            if (SleepTimer.WARN.equals(a)) SleepTimer.warn(c);
            else if (SleepTimer.OFF.equals(a)) SleepTimer.off(c);
            else if (Prayer.ACTION.equals(a)) Prayer.fire(c, i.getIntExtra("idx", 0), i.getLongExtra("at", 0));
        } catch (Throwable ignored) { }
    }
}
