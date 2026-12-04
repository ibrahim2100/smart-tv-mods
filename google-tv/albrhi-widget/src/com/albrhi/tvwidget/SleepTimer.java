package com.albrhi.tvwidget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/**
 * Sleep timer: the TV goes to standby after the time you pick (a card warns one minute before). Standby is the same
 * lock-screen action the phone remote's power button uses; the lights then follow the TV off as usual.
 */
final class SleepTimer {
    private SleepTimer() { }

    static final String WARN = "com.albrhi.tvwidget.SLEEP_WARN", OFF = "com.albrhi.tvwidget.SLEEP_OFF";
    private static final long WARN_MS = 60000;

    private static android.content.SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("sleep", Context.MODE_PRIVATE); }

    static long endAt(Context c) {
        long e = prefs(c).getLong("end", 0);
        return e > System.currentTimeMillis() ? e : 0;
    }

    /** "بعد 32 د", or null when no timer is running. */
    static String remaining(Context c) {
        long e = endAt(c);
        return e == 0 ? null : Prayer.left(e - System.currentTimeMillis());
    }

    static void start(Context ctx, int minutes) {
        Context c = ctx.getApplicationContext();
        cancelAlarms(c);
        long end = System.currentTimeMillis() + minutes * 60000L;
        prefs(c).edit().putLong("end", end).apply();
        if (minutes * 60000L > WARN_MS * 2) arm(c, WARN, end - WARN_MS);
        arm(c, OFF, end);
        Notice.show(c, Notice.DONE, R.drawable.ic_power, 0xFF8DB4FF, "مؤقت النوم", "سيُطفأ التلفزيون " + Prayer.left(minutes * 60000L), null, null);
    }

    static void cancel(Context ctx) {
        Context c = ctx.getApplicationContext();
        cancelAlarms(c);
        prefs(c).edit().putLong("end", 0).apply();
        Notice.show(c, Notice.DONE, R.drawable.ic_power, 0xFF8DB4FF, "مؤقت النوم", "تم إيقاف المؤقت", null, null);
    }

    static void warn(Context c) {
        if (endAt(c) == 0) return;
        Notice.show(c, Notice.WORKING, R.drawable.ic_power, 0xFFFFB020, "مؤقت النوم", "سيُطفأ التلفزيون بعد دقيقة", "أوقف المؤقت من الإعدادات السريعة", null);
    }

    /** Standby now. */
    static void off(Context c) {
        prefs(c).edit().putLong("end", 0).apply();
        ControlService cs = ControlService.get();
        if (cs != null) cs.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
        else Notice.show(c, Notice.FAIL, R.drawable.ic_power, 0xFFFF8A8A, "مؤقت النوم", "تعذّر إطفاء التلفزيون", "فعّل خدمة إمكانية الوصول", null);
    }

    private static void cancelAlarms(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.cancel(pending(c, WARN));
        am.cancel(pending(c, OFF));
    }

    private static void arm(Context c, String action, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = pending(c, action);
        try {
            if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Throwable t) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static PendingIntent pending(Context c, String action) {
        Intent i = new Intent(c, TimerReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, action.hashCode(), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
