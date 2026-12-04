package com.albrhi.tvwidget;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Prayer times worked out on the TV itself (no internet, no account): the Umm al-Qura method used in Saudi Arabia.
 * Fajr at 18.5 degrees below the horizon, Maghrib at sunset, Isha 90 minutes after Maghrib, Asr with a shadow the length
 * of the object. Plain Java (no Android classes) so it can be checked on a computer.
 */
final class PrayerTimes {
    private PrayerTimes() { }

    static final String[] NAMES = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};

    private static double sin(double d) { return Math.sin(Math.toRadians(d)); }
    private static double cos(double d) { return Math.cos(Math.toRadians(d)); }
    private static double tan(double d) { return Math.tan(Math.toRadians(d)); }
    private static double acos(double x) { return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, x)))); }
    private static double fix(double a, double m) { a = a - m * Math.floor(a / m); return a < 0 ? a + m : a; }

    /** The five times of one calendar day as epoch milliseconds: Fajr, Dhuhr, Asr, Maghrib, Isha. */
    static long[] day(int y, int m, int d, double lat, double lon, TimeZone tz) {
        Calendar mid = Calendar.getInstance(tz);
        mid.clear();
        mid.set(y, m - 1, d, 0, 0, 0);
        long dayStart = mid.getTimeInMillis();
        double zone = tz.getOffset(dayStart + 12L * 3600000) / 3600000.0;

        if (m <= 2) { y -= 1; m += 12; }
        double a = Math.floor(y / 100.0), b = 2 - a + Math.floor(a / 4);
        double jd = Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + b - 1524.5 - lon / (15 * 24);

        double D = jd - 2451545.0;
        double g = fix(357.529 + 0.98560028 * D, 360), q = fix(280.459 + 0.98564736 * D, 360);
        double L = fix(q + 1.915 * sin(g) + 0.020 * sin(2 * g), 360);
        double e = 23.439 - 0.00000036 * D;
        double ra = fix(Math.toDegrees(Math.atan2(cos(e) * sin(L), cos(L))) / 15, 24);
        double eqt = q / 15 - ra;
        double decl = Math.toDegrees(Math.asin(sin(e) * sin(L)));

        double noon = fix(12 + zone - lon / 15 - eqt, 24);
        double rise = angle(0.833, noon, decl, lat), fajr = angle(18.5, noon, decl, lat);
        double asrAngle = -Math.toDegrees(Math.atan(1.0 / (1 + tan(Math.abs(lat - decl)))));
        double sunsetH = 2 * noon - rise;                 // the afternoon side mirrors the morning side
        double asrH = 2 * noon - angle(asrAngle, noon, decl, lat);
        double ishaH = sunsetH + 1.5;
        return new long[]{at(dayStart, fajr), at(dayStart, noon), at(dayStart, asrH), at(dayStart, sunsetH), at(dayStart, ishaH)};
    }

    /** The time (hours) the sun is {@code ang} degrees below the horizon on the morning side of noon. */
    private static double angle(double ang, double noon, double decl, double lat) {
        return noon - acos((-sin(ang) - sin(decl) * sin(lat)) / (cos(decl) * cos(lat))) / 15;
    }

    private static long at(long dayStart, double hours) { return dayStart + Math.round(hours * 60) * 60000L; }

    /** The next prayer after {@code now}: {name index, time}. After Isha it is tomorrow's Fajr. */
    static long[] next(long now, double lat, double lon, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        long[] t = day(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), lat, lon, tz);
        for (int i = 0; i < 5; i++) if (t[i] > now) return new long[]{i, t[i]};
        c.add(Calendar.DAY_OF_MONTH, 1);
        t = day(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), lat, lon, tz);
        return new long[]{0, t[0]};
    }
}
