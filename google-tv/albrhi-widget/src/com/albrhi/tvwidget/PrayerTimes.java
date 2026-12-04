package com.albrhi.tvwidget;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Prayer times worked out on the TV itself (no internet, no account). Two methods:
 * 0 = Umm al-Qura (Saudi Arabia): Fajr 18.5 degrees, Maghrib at sunset, Isha 90 minutes after Maghrib.
 * 1 = Jafari (Leva Research Institute, Qom): Fajr 16 degrees, Maghrib when the sun is 4 degrees below the horizon
 *     (the redness in the east has passed), Isha 14 degrees. See praytimes.org/docs/calculation.
 * 2 = Jafari with the local Fajr (18 degrees, as the Gulf calendars use), the rest as in 1.
 * {@link #offsets} then moves Fajr, Dhuhr+Asr and Maghrib+Isha by whole minutes.
 * Asr uses a shadow the length of the object. Midnight is the middle of sunset to Fajr. Plain Java (no Android classes)
 * so it can be checked on a computer.
 */
final class PrayerTimes {
    private PrayerTimes() { }

    static final String[] NAMES = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};
    /** The six times of the day card: the five prayers with the sunrise between Fajr and Dhuhr. */
    static final String[] DAY_NAMES = {"الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء"};
    static final String[] METHODS = {"أم القرى", "الجعفري · ليفا (الفجر 16°)", "الجعفري · محلي (الفجر 18°)"};
    /** Minutes added by hand to Fajr, Dhuhr+Asr and Maghrib+Isha, to match your own city's calendar. */
    static volatile int[] offsets = {0, 0, 0};

    static boolean isJafari(int method) { return method >= 1; }

    private static double sin(double d) { return Math.sin(Math.toRadians(d)); }
    private static double cos(double d) { return Math.cos(Math.toRadians(d)); }
    private static double tan(double d) { return Math.tan(Math.toRadians(d)); }
    private static double acos(double x) { return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, x)))); }
    private static double fix(double a, double m) { a = a - m * Math.floor(a / m); return a < 0 ? a + m : a; }

    /**
     * One calendar day as epoch milliseconds: Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha, Midnight.
     * @param method 0 = Umm al-Qura, 1 = Jafari
     */
    static long[] full(int y, int m, int d, double lat, double lon, TimeZone tz, int method) {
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
        boolean jafari = isJafari(method);
        double fajr = before(method == 1 ? 16 : method == 2 ? 18 : 18.5, noon, decl, lat);
        double rise = before(0.833, noon, decl, lat);
        double sunset = 2 * noon - rise;                       // the afternoon side mirrors the morning side
        double asrAngle = -Math.toDegrees(Math.atan(1.0 / (1 + tan(Math.abs(lat - decl)))));
        double asr = 2 * noon - before(asrAngle, noon, decl, lat);
        double maghrib = jafari ? 2 * noon - before(4, noon, decl, lat) : sunset;
        double isha = jafari ? 2 * noon - before(14, noon, decl, lat) : maghrib + 1.5;
        double midnight = sunset + ((fajr + 24) - sunset) / 2;  // the legal midnight: halfway from sunset to the next Fajr
        int[] o = offsets;
        return new long[]{at(dayStart, fajr) + o[0] * 60000L, at(dayStart, rise), at(dayStart, noon) + o[1] * 60000L, at(dayStart, asr) + o[1] * 60000L,
                at(dayStart, maghrib) + o[2] * 60000L, at(dayStart, isha) + o[2] * 60000L, at(dayStart, midnight)};
    }

    /** The five prayers only: Fajr, Dhuhr, Asr, Maghrib, Isha. */
    static long[] day(int y, int m, int d, double lat, double lon, TimeZone tz, int method) {
        long[] f = full(y, m, d, lat, lon, tz, method);
        return new long[]{f[0], f[2], f[3], f[4], f[5]};
    }

    /** The time (hours) the sun is {@code ang} degrees below the horizon on the morning side of noon. */
    private static double before(double ang, double noon, double decl, double lat) {
        return noon - acos((-sin(ang) - sin(decl) * sin(lat)) / (cos(decl) * cos(lat))) / 15;
    }

    private static long at(long dayStart, double hours) { return dayStart + Math.round(hours * 60) * 60000L; }

    /** The name shown for prayer {@code idx} (0..4): Jafari prays in three times, so Dhuhr+Asr and Maghrib+Isha share a name. */
    static String nameOf(int idx, int method) {
        if (isJafari(method)) return idx == 0 ? "الفجر" : idx == 1 ? "الظهر والعصر" : "المغرب والعشاء";
        return NAMES[idx];
    }

    /** The prayers that start a time of prayer: all five for Umm al-Qura, Fajr / Dhuhr / Maghrib for Jafari. */
    static boolean starts(int idx, int method) { return !isJafari(method) || idx == 0 || idx == 1 || idx == 3; }

    /** The next time of prayer after {@code now}: {name index 0..4, time}. After the last one it is tomorrow's Fajr. */
    static long[] next(long now, double lat, double lon, TimeZone tz, int method) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        long[] t = day(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), lat, lon, tz, method);
        for (int i = 0; i < 5; i++) if (starts(i, method) && t[i] > now) return new long[]{i, t[i]};
        c.add(Calendar.DAY_OF_MONTH, 1);
        t = day(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), lat, lon, tz, method);
        return new long[]{0, t[0]};
    }
}
