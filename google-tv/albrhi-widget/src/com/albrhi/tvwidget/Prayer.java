package com.albrhi.tvwidget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.TimeZone;

/** The TV side of the prayer times: where you are, the next prayer for the home screen, and an optional quiet card at each prayer. */
final class Prayer {
    private Prayer() { }

    static final String ACTION = "com.albrhi.tvwidget.PRAYER";

    /** Latitude and longitude found for the weather (by IP); Dammam until the first answer. */
    static double[] where(Context c) {
        SharedPreferences p = c.getApplicationContext().getSharedPreferences("weather", Context.MODE_PRIVATE);
        double lat = Double.longBitsToDouble(p.getLong("lat", 0)), lon = Double.longBitsToDouble(p.getLong("lon", 0));
        if (lat == 0 && lon == 0) return new double[]{26.4207, 50.0888};
        return new double[]{lat, lon};
    }

    /** {index of the next prayer, its time}. */
    static long[] next(Context c, long now) {
        double[] w = where(c);
        return PrayerTimes.next(now, w[0], w[1], TimeZone.getDefault(), Theme.prayerMethod);
    }

    /** The whole day: Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha, Midnight. */
    static long[] today(Context c, long now) {
        double[] w = where(c);
        java.util.Calendar k = java.util.Calendar.getInstance();
        k.setTimeInMillis(now);
        return PrayerTimes.full(k.get(java.util.Calendar.YEAR), k.get(java.util.Calendar.MONTH) + 1, k.get(java.util.Calendar.DAY_OF_MONTH),
                w[0], w[1], TimeZone.getDefault(), Theme.prayerMethod);
    }

    /** "بعد 25 د" or "بعد ساعة و12 د". */
    static String left(long ms) {
        long m = Math.max(1, (ms + 59999) / 60000);
        if (m < 60) return "بعد " + m + " د";
        long h = m / 60, r = m % 60;
        return "بعد " + (h == 1 ? "ساعة" : h == 2 ? "ساعتين" : h + " س") + (r == 0 ? "" : " و" + r + " د");
    }

    /** The same without the word "after", for the home screen's narrow line: "9 س و20 د". */
    static String leftShort(long ms) { return left(ms).substring(5); }

    /** One quiet arm for the next prayer (when the alert is on); the receiver arms the one after it. */
    static void schedule(Context ctx) {
        Context c = ctx.getApplicationContext();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Theme.load(c);
        am.cancel(pending(c, 0, 0));
        if (!Theme.prayerAlert) return;
        long now = System.currentTimeMillis();
        long[] n = next(c, now);
        PendingIntent pi = pending(c, (int) n[0], n[1]);
        try {
            if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n[1], pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n[1], pi);
        } catch (Throwable t) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n[1], pi);
        }
    }

    private static PendingIntent pending(Context c, int idx, long at) {
        Intent i = new Intent(c, TimerReceiver.class).setAction(ACTION).putExtra("idx", idx).putExtra("at", at);
        return PendingIntent.getBroadcast(c, ACTION.hashCode(), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** The alarm went off: a small card, then arm the next prayer. */
    static void fire(Context c, int idx, long at) {
        Theme.load(c);
        if (Theme.prayerAlert && idx >= 0 && idx < 5) {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(Theme.clock24 ? "HH:mm" : "h:mm a", java.util.Locale.forLanguageTag("ar"));
            Notice.show(c, Notice.DONE, R.drawable.ic_bell, 0xFF8DB4FF, "مواقيت الصلاة", "حان وقت صلاة " + PrayerTimes.nameOf(idx, Theme.prayerMethod),
                    f.format(new java.util.Date(at)), null);
        }
        schedule(c);
    }
}
