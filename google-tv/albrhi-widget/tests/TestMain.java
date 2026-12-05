package com.albrhi.tvwidget;

import java.util.Calendar;
import java.util.TimeZone;

/** Unit tests for the parts that need no Android. Run with ./tests.sh (no libraries: a plain main). */
public final class TestMain {
    private static int ran, failed;

    private static void check(String name, boolean ok) {
        ran++;
        if (!ok) { failed++; System.out.println("FAIL  " + name); }
    }

    public static void main(String[] a) {
        version();
        state();
        update();
        prayer();
        System.out.println(ran + " checks, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    private static void version() {
        check("parse plain", Version.parse("1.2.3").code() == 10203);
        check("parse v prefix", Version.parse("v2.0.0").code() == 20000);
        check("parse pre", Version.parse("1.5.0-beta.1").prerelease());
        check("reject two parts", Version.parse("1.2") == null);
        check("reject text", Version.parse("abc") == null);
        check("reject null", Version.parse(null) == null);
        check("reject minor > 99", Version.parse("1.100.0") == null);
        check("order patch", Version.parse("1.0.1").compareTo(Version.parse("1.0.0")) > 0);
        check("order minor beats patch", Version.parse("1.1.0").compareTo(Version.parse("1.0.99")) > 0);
        check("stable beats its beta", Version.parse("1.0.0").compareTo(Version.parse("1.0.0-beta.1")) > 0);
        check("beta below next stable", Version.parse("1.0.0-beta.9").compareTo(Version.parse("1.0.1")) < 0);
        check("code grows with version", Version.parse("1.9.9").code() < Version.parse("2.0.0").code());
        check("toString", "1.2.3-beta.2".equals(Version.parse("1.2.3-beta.2").toString()));
    }

    private static void state() {
        check("unsupported wins", ServiceState.derive(false, true, true, true) == ServiceState.UNSUPPORTED);
        check("unsupported even when disabled", ServiceState.derive(false, false, false, false) == ServiceState.UNSUPPORTED);
        check("disabled is not unsupported", ServiceState.derive(true, true, false, true) == ServiceState.DISABLED);
        check("disabled and unlinked reads disabled", ServiceState.derive(true, false, false, true) == ServiceState.DISABLED);
        check("unlinked", ServiceState.derive(true, false, true, true) == ServiceState.UNLINKED);
        check("ready", ServiceState.derive(true, true, true, true) == ServiceState.READY);
        check("degraded", ServiceState.derive(true, true, true, false) == ServiceState.DEGRADED);
        check("ready shows", ServiceState.READY.onHome());
        check("degraded shows", ServiceState.DEGRADED.onHome());
        check("unlinked never shows", !ServiceState.UNLINKED.onHome());
        check("disabled never shows", !ServiceState.DISABLED.onHome());
        check("unsupported never shows", !ServiceState.UNSUPPORTED.onHome());
    }

    private static void update() {
        check("newer", UpdateLogic.verdict(10000, 10100, 26, 34) == UpdateLogic.Verdict.NEWER);
        check("same is up to date", UpdateLogic.verdict(10000, 10000, 26, 34) == UpdateLogic.Verdict.UP_TO_DATE);
        check("older is up to date (never downgrade)", UpdateLogic.verdict(10100, 10000, 26, 34) == UpdateLogic.Verdict.UP_TO_DATE);
        check("needs newer android", UpdateLogic.verdict(10000, 10100, 30, 28) == UpdateLogic.Verdict.NEEDS_NEWER_ANDROID);
        check("up to date beats incompatible", UpdateLogic.verdict(10100, 10100, 99, 28) == UpdateLogic.Verdict.UP_TO_DATE);
        check("stable channel refuses beta", !UpdateLogic.channelAccepts("stable", true));
        check("stable channel takes stable", UpdateLogic.channelAccepts("stable", false));
        check("beta channel takes beta", UpdateLogic.channelAccepts("beta", true));
        check("tag parse", UpdateLogic.versionOfTag("tv-v1.2.0").code() == 10200);
        check("other project tag ignored", UpdateLogic.versionOfTag("lg-v1.2.0") == null);
        check("sha256 ok", UpdateLogic.isSha256("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"));
        check("sha256 short rejected", !UpdateLogic.isSha256("abc"));
        check("trusted url", UpdateLogic.trustedUrl("https://github.com/ibrahim2100/smart-tv-mods/releases/download/tv-v1.0.0/a.apk"));
        check("foreign url rejected", !UpdateLogic.trustedUrl("https://evil.example/a.apk"));
        check("other repo rejected", !UpdateLogic.trustedUrl("https://github.com/someone/else/releases/download/x/a.apk"));
        check("http rejected", !UpdateLogic.trustedUrl("http://github.com/ibrahim2100/smart-tv-mods/releases/download/x/a.apk"));
    }

    private static void prayer() {
        TimeZone tz = TimeZone.getTimeZone("Asia/Riyadh");
        for (int method = 0; method <= 2; method++) {
            long[] d = PrayerTimes.day(2026, 12, 5, 24.7136, 46.6753, tz, method);
            boolean ordered = true;
            for (int i = 1; i < 5; i++) ordered &= d[i] > d[i - 1];
            check("day ordered, method " + method, ordered);
            Calendar c = Calendar.getInstance(tz);
            c.setTimeInMillis(d[0]);
            int fajr = c.get(Calendar.HOUR_OF_DAY);
            check("fajr between 4 and 6, method " + method, fajr >= 4 && fajr <= 6);
        }
        long[] u = PrayerTimes.day(2026, 12, 5, 24.7136, 46.6753, tz, 0);
        check("umm al-qura isha is 90 minutes after maghrib", u[4] - u[3] == 90 * 60000L);
        long[] j = PrayerTimes.day(2026, 12, 5, 24.7136, 46.6753, tz, 1);
        check("jafari maghrib is later than sunset-based maghrib", j[3] > u[3]);
        long now = u[1] - 1000;
        check("next prayer after fajr is dhuhr", PrayerTimes.next(now, 24.7136, 46.6753, tz, 0)[0] == 1);
        long late = u[4] + 60000;
        check("after isha comes tomorrow's fajr", PrayerTimes.next(late, 24.7136, 46.6753, tz, 0)[1] > late);
    }
}
