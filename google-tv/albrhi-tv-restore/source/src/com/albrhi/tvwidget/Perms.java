package com.albrhi.tvwidget;

import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Process;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * What the app has been allowed to do on this TV, and how to fix what is missing. Installing from the TV alone (no computer)
 * leaves several of these off: this page shows each one, says what stops working without it, and opens the system screen
 * that grants it (or says plainly when this TV has no such screen, and what the computer-side command is).
 */
final class Perms {
    private Perms() { }

    static final int REQUIRED = 0, RECOMMENDED = 1, OPTIONAL = 2;

    static final class Item {
        final String id, title, why;
        final int level;
        final boolean ok;
        /** The adb command that grants it when the TV has no screen for it; null when there is none. */
        final String adb;

        Item(String id, String title, String why, int level, boolean ok, String adb) {
            this.id = id; this.title = title; this.why = why; this.level = level; this.ok = ok; this.adb = adb;
        }
    }

    static List<Item> list(Context c) {
        String p = c.getPackageName();
        List<Item> l = new ArrayList<Item>();
        l.add(new Item("overlay", "الظهور فوق التطبيقات", "بدونه لا تظهر الإشعارات الصغيرة وتنبيهات المباريات والصلاة ولا بطاقة PS5",
                REQUIRED, Settings.canDrawOverlays(c), "adb shell appops set " + p + " SYSTEM_ALERT_WINDOW allow"));
        l.add(new Item("install", "تثبيت التطبيقات", "بدونه لا يقدر التطبيق أن يثبّت تحديثاته أو تطبيقات من الجوال",
                REQUIRED, c.getPackageManager().canRequestPackageInstalls(), "adb shell appops set " + p + " REQUEST_INSTALL_PACKAGES allow"));
        l.add(new Item("access", "خدمة أزرار الريموت", "بدونها لا تعمل أزرار الريموت المخصصة ولا لوحة الإعدادات بزر الترس",
                RECOMMENDED, accessibilityOn(c), "adb shell pm grant " + p + " android.permission.WRITE_SECURE_SETTINGS"));
        l.add(new Item("alarm", "التنبيهات في وقتها", "بدونه قد تتأخر تنبيهات الصلاة والمباريات ومؤقت النوم",
                RECOMMENDED, exactAlarms(c), "adb shell appops set " + p + " SCHEDULE_EXACT_ALARM allow"));
        l.add(new Item("usage", "آخر التطبيقات المستخدمة", "بدونه لا يعرف التطبيق آخر ما فتحته ولا الدوك الذكي ما تفتحه كثيرًا",
                RECOMMENDED, usageStats(c), "adb shell appops set " + p + " GET_USAGE_STATS allow"));
        l.add(new Item("notify", "إشعار الخدمة", "اختياري: إشعار الخدمة الصامت الذي يُبقي المطابقات والجوال شغالين",
                OPTIONAL, c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED || android.os.Build.VERSION.SDK_INT < 33,
                "adb shell pm grant " + p + " android.permission.POST_NOTIFICATIONS"));
        l.add(new Item("location", "اسم شبكة الواي فاي", "اختياري: لعرض اسم الشبكة في الشريط العلوي",
                OPTIONAL, c.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") == PackageManager.PERMISSION_GRANTED,
                "adb shell pm grant " + p + " android.permission.ACCESS_FINE_LOCATION"));
        return l;
    }

    /** How many required or recommended permissions are still missing. */
    static int missing(Context c) {
        int n = 0;
        for (Item i : list(c)) if (!i.ok && i.level != OPTIONAL) n++;
        return n;
    }

    static boolean accessibilityOn(Context c) {
        try {
            String cur = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return cur != null && cur.contains(c.getPackageName() + "/" + ControlService.class.getName());
        } catch (Throwable t) { return false; }
    }

    private static boolean exactAlarms(Context c) {
        try {
            if (android.os.Build.VERSION.SDK_INT < 31) return true;
            return ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).canScheduleExactAlarms();
        } catch (Throwable t) { return true; }
    }

    private static boolean usageStats(Context c) {
        try {
            AppOpsManager ao = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            return ao.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) { return true; }
    }

    /** Opens the system screen that grants it. Returns false when this TV has none (the caller then shows the adb command). */
    static boolean fix(Context c, Item i) {
        Uri me = Uri.parse("package:" + c.getPackageName());
        Intent in;
        if ("overlay".equals(i.id)) in = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me);
        else if ("install".equals(i.id)) in = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, me);
        else if ("access".equals(i.id)) {
            ControlService.ensureEnabled(c);                              // switches itself on when the one-time adb grant was made
            if (accessibilityOn(c)) return true;
            in = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        }
        else if ("alarm".equals(i.id)) in = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, me);
        else if ("usage".equals(i.id)) in = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
        else if ("notify".equals(i.id)) in = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName());
        else in = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me);
        try {
            c.startActivity(in.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** What to tell the user after pressing a row: nothing when a screen opened, else why and the computer-side command. */
    static void press(Context c, Item i) {
        if (i.ok) { Notice.toast(c, "مفعّل"); return; }
        if (!fix(c, i)) Notice.toast(c, "تلفزيونك ما فيه شاشة لهذا الإذن. من الكمبيوتر: " + i.adb);
    }
}
