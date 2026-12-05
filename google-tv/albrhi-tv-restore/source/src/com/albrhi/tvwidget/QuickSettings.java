package com.albrhi.tvwidget;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.List;

import static com.albrhi.tvwidget.WidgetView.*;

/**
 * The short settings sheet: picture, sound, network, phone pairing, all settings, and "more".
 * Opened from the on-screen Settings button and from the remote's gear button.
 */
final class QuickSettings {
    private QuickSettings() { }

    static void show(Context c) { show(c, null, null); }

    /** Runs when the whole panel closes (not between pages): the home screen picks up any change of look once. */
    private static Runnable closer(final Context c, final Runnable onClose) {
        return new Runnable() { public void run() {
            if (c instanceof HomeActivity) ((HomeActivity) c).applyLookIfChanged();
            if (onClose != null) onClose.run();
        } };
    }

    /** @param onClose runs when the whole panel is closed (not when it just moves to a sub-page). */
    static void show(final Context c, final View anchor, final Runnable onClose) {
        final float dn = c.getResources().getDisplayMetrics().density;
        final Runnable done = closer(c, onClose);
        Health.Info hi = Health.read(c);
        final int paired = RemoteServer.get(c).pairedCount();
        final String ram = hi.ramFreeMb + " MB";
        final int keyCount = KeyMap.list(c).size();

        LinearLayout meters = new LinearLayout(c);
        meters.setOrientation(LinearLayout.HORIZONTAL);
        meters.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        View ramBar = Sheet.meter(c, "الرام", hi.ramFreePct + "% متاحة", 100 - hi.ramFreePct, dn);
        View st = Sheet.meter(c, "التخزين", "\u2066" + String.format(java.util.Locale.US, "%.0f", hi.storageFreeMb / 1024.0) + " GB\u2069 حرة",
                100 - hi.storageFreePct, dn);
        meters.addView(ramBar, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, -2, 1f);
        sp.setMarginStart(Math.round(18 * dn));
        meters.addView(st, sp);

        Panel.show(c, "الإعدادات السريعة", null, new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            // the things you reach for most: a grid of tiles
            items.add(Sheet.Item.of("الصورة", R.drawable.ic_picture, open(c, Settings.ACTION_DISPLAY_SETTINGS)).tile());
            items.add(Sheet.Item.of("الصوت", R.drawable.ic_sound, open(c, Settings.ACTION_SOUND_SETTINGS)).tile());
            items.add(Sheet.Item.of("الشبكة", R.drawable.ic_wifi, open(c, Settings.ACTION_WIFI_SETTINGS)).value(networkName(c)).tile());
            if (StatusBar.airPlayInstalled(c)) {
                items.add(Sheet.Item.of("AirPlay", R.drawable.ic_airplay, new Runnable() { public void run() { StatusBar.openAirPlaySettings(c); } })
                        .value("الاسم والرمز").tile());
            }
            items.add(Sheet.Item.of("الجوال", R.drawable.ic_phone, new Runnable() { public void run() { RemoteDialog.show(c); } })
                    .value(paired == 0 ? "غير مربوط" : paired + (paired == 1 ? " جهاز" : " أجهزة")).tile());
            items.add(Sheet.Item.of("المظهر", R.drawable.ic_eye, new Runnable() { public void run() { Sheet.chained = true; appearance(c, anchor, onClose); } })
                    .value(Theme.NAMES[Theme.index]).tile());
            items.add(Sheet.Item.of("الذاكرة", R.drawable.ic_refresh, new Runnable() { public void run() { cleanMemory(c); } }).value(ram).tile());
            // the rest, as quiet rows
            items.add(Sheet.Item.of("المفتوحة", R.drawable.ic_apps, new Runnable() { public void run() { Sheet.chained = true; recents(c, anchor, onClose); } })
                    .value("التطبيقات").tile());
            items.add(Sheet.Item.of("الصلاة", R.drawable.ic_pin, new Runnable() { public void run() { Sheet.chained = true; prayer(c, anchor, onClose); } })
                    .value(!Theme.prayer ? "متوقفة" : Theme.prayerMethod == 0 ? "أم القرى" : "الجعفري").tile());
            items.add(Sheet.Item.of("النوم", R.drawable.ic_power, new Runnable() { public void run() { Sheet.chained = true; sleep(c, anchor, onClose); } })
                    .value(SleepTimer.remaining(c) == null ? "مؤقت" : SleepTimer.remaining(c)).tile());
            if (Registry.show(c, "ac")) {                   // a service that is not linked, or that you turned off, has no row here: Services manages it
                items.add(Sheet.Item.of("المكيف", R.drawable.ic_snow, new Runnable() { public void run() { Sheet.chained = true; ac(c, anchor, onClose); } })
                        .value(Ac.list(c).size() + " أوامر").tile());
            }
            if (Registry.show(c, "lights")) {
                items.add(Sheet.Item.of("الإضاءة", R.drawable.ic_bulb, new Runnable() { public void run() { Sheet.chained = true; lights(c, anchor, onClose); } })
                        .value(Lights.targets(c).size() + " عناصر").tile());
            }
            items.add(Sheet.Item.of("الخدمات", R.drawable.ic_apps, new Runnable() { public void run() { Sheet.chained = true; services(c, anchor, onClose); } })
                    .value(servicesSummary(c)));
            items.add(Sheet.Item.of("الشاشة الرئيسية", R.drawable.ic_home, new Runnable() { public void run() { Sheet.chained = true; mainHome(c, anchor, onClose); } })
                    .value(HomeSwitch.describe(c, HomeSwitch.currentHome(c))));
            items.add(Sheet.Item.of("الصلاحيات", R.drawable.ic_access, new Runnable() { public void run() { Sheet.chained = true; permissions(c, anchor, onClose); } })
                    .value(Perms.missing(c) == 0 ? "كلها تمام" : Perms.missing(c) + " ناقصة"));
            items.add(Sheet.Item.of("التحديثات", R.drawable.ic_refresh, new Runnable() { public void run() { Sheet.chained = true; updates(c, anchor, onClose); } })
                    .value(Updater.offer(c) != null ? "متاح " + Updater.offer(c).version : Updater.currentName(c)));
            items.add(Sheet.Item.of("أزرار الريموت", R.drawable.ic_keyboard, new Runnable() { public void run() { Sheet.chained = true; remoteKeys(c, anchor, onClose); } })
                    .value(keyCount == 0 ? "غير مخصصة" : keyCount + " مخصّصة"));
            items.add(Sheet.Item.of("كل إعدادات التلفزيون", R.drawable.ic_gear, open(c, Settings.ACTION_SETTINGS)));
            items.add(Sheet.Item.of("أدوات وصيانة", R.drawable.ic_more, new Runnable() { public void run() { Sheet.chained = true; more(c, anchor, onClose); } }));
            return items;
        } }, Theme.calm ? summary(c, hi) : meters, done);
    }

    /**
     * Which launcher answers the Home button, and the two switches: make Albrhi Home the main one (Google's launcher is
     * switched off), or give everything back. Each asks for a confirmation first and says what it will do.
     */
    static void mainHome(final Context c, final View anchor, final Runnable onClose) {
        Panel.show(c, "الشاشة الرئيسية", "من يرد على زر Home في الريموت", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            boolean main = HomeSwitch.isMain(c);
            items.add(Sheet.Item.header("الحالة"));
            items.add(Sheet.Item.of(HomeSwitch.describe(c, HomeSwitch.currentHome(c)), R.drawable.ic_home, new Runnable() { public void run() { } })
                    .sub(main ? "Albrhi Home هي الرئيسية" : "واجهة Google هي الرئيسية").stay());
            List<String> on = HomeSwitch.toSwitchOff(c), off = HomeSwitch.toSwitchOn(c);
            if (!main) {
                items.add(Sheet.Item.of("اجعل Albrhi Home الرئيسية", R.drawable.ic_home, new Runnable() { public void run() {
                    Sheet.chained = true;
                    confirmHome(c, anchor, onClose, true);
                } }).sub(on.isEmpty() ? "ستختارها الرئيسية" : "يُعطَّل لانشر Google (يمكن إرجاعه دائمًا)"));
            }
            if (!off.isEmpty() || main) {
                items.add(Sheet.Item.of("استرجاع كل شيء للأصل", R.drawable.ic_refresh, new Runnable() { public void run() {
                    Sheet.chained = true;
                    confirmHome(c, anchor, onClose, false);
                } }).sub("يُفعَّل لانشر Google ويرجع هو الرئيسية"));
            }
            items.add(Sheet.Item.header("كيف يعمل"));
            items.add(Sheet.Item.header("يطلب التطبيق من تلفزيونك نفسه (تصحيح USB) تعطيل لانشر Google أو تفعيله، ولا يحذف شيئًا."));
            items.add(Sheet.Item.header("أول مرة يظهر مربع «السماح بتصحيح USB»: اختر «السماح دائمًا»."));
            if (!HomeSwitch.adbOn(c)) items.add(Sheet.Item.header("تصحيح USB مطفأ الآن: فعّله من خيارات المطوّر."));
            return items;
        } }, null, closer(c, onClose));
    }

    private static void confirmHome(final Context c, final View anchor, final Runnable onClose, final boolean makeMain) {
        Panel.show(c, makeMain ? "تأكيد: اجعلها الرئيسية" : "تأكيد: استرجاع الأصل", makeMain ? "سيُعطَّل لانشر Google ويُصبح Albrhi Home الرئيسية" : "سيُفعَّل لانشر Google ويرجع هو الرئيسية", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(Sheet.Item.of("إلغاء", R.drawable.ic_back, new Runnable() { public void run() { Sheet.chained = true; mainHome(c, anchor, onClose); } }));
            items.add(Sheet.Item.of(makeMain ? "نعم، اجعلها الرئيسية" : "نعم، استرجع الأصل", R.drawable.ic_power, new Runnable() { public void run() {
                Notice.show(c, Notice.WORKING, R.drawable.ic_home, Ds.ACCENT, "الشاشة الرئيسية", "جاري التنفيذ…", "قد يظهر مربع السماح على الشاشة", null);
                HomeSwitch.Result r = new HomeSwitch.Result() { public void done(boolean ok, String message) {
                    Notice.show(c, ok ? Notice.DONE : Notice.FAIL, R.drawable.ic_home, ok ? Ds.ACCENT : Ds.DANGER, "الشاشة الرئيسية", message, null, null);
                    Panel.refresh();
                } };
                if (makeMain) HomeSwitch.makeMain(c, r); else HomeSwitch.restore(c, r);
                Sheet.chained = true;
                mainHome(c, anchor, onClose);
            } }).sub(makeMain ? "لا يُحذف شيء، ويمكنك الاسترجاع من نفس الصفحة" : "ترجع الواجهة كما كانت قبل التعديل"));
            return items;
        } }, null, closer(c, onClose));
    }

    /** What the app is allowed to do: each permission, its state, and a press opens the screen that grants it. */
    static void permissions(final Context c, final View anchor, final Runnable onClose) {
        Panel.show(c, "الصلاحيات", "ما يحتاجه التطبيق ليعمل كاملًا", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            if (!SelfGrant.missingIds(c).isEmpty()) {
                items.add(Sheet.Item.of("فعّل كل الناقص تلقائيًا", R.drawable.ic_access, new Runnable() { public void run() {
                    Notice.show(c, Notice.WORKING, R.drawable.ic_access, Ds.ACCENT, "الصلاحيات", "جاري التفعيل…", "قد يظهر مربع السماح على الشاشة، وقد يعيد التطبيق تشغيل نفسه", null);
                    SelfGrant.grantAll(c, new Shell.Result() { public void done(boolean ok, String message) {
                        Notice.show(c, ok ? Notice.DONE : Notice.FAIL, R.drawable.ic_access, ok ? Ds.ACCENT : Ds.DANGER, "الصلاحيات", message, null, null);
                        Panel.refresh();
                    } });
                } }).sub("يطلب موافقتك مرة واحدة (تصحيح USB) ثم يمنح التطبيق نفسه كل شيء").stay());
            }
            int lastLevel = -1;
            for (final Perms.Item p : Perms.list(c)) {
                if (p.level != lastLevel) {
                    items.add(Sheet.Item.header(p.level == Perms.REQUIRED ? "لازمة" : p.level == Perms.RECOMMENDED ? "موصى بها" : "اختيارية"));
                    lastLevel = p.level;
                }
                items.add(Sheet.Item.of(p.title, R.drawable.ic_access, new Runnable() { public void run() { Perms.press(c, p); Panel.refresh(); } })
                        .value(p.ok ? "تمام" : "اضغط للتفعيل").sub(p.ok ? null : p.why).stay());
            }
            return items;
        } }, null, closer(c, onClose));
    }

    /** The Updates page: what is installed, what is offered, and the controls. It redraws itself while a check or download runs. */
    static void updates(final Context c, final View anchor, final Runnable onClose) {
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final Runnable[] tick = new Runnable[1];
        tick[0] = new Runnable() { public void run() {
            if (Updater.busy != Updater.IDLE) { Panel.refresh(); h.postDelayed(tick[0], 700); }
        } };
        Panel.show(c, "التحديثات", "الإصدار الحالي " + Updater.currentName(c), new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            final Updater.Offer o = Updater.offer(c);
            String status;
            if (Updater.busy == Updater.CHECKING) status = "جاري التحقق…";
            else if (Updater.busy == Updater.DOWNLOADING) status = "جاري التنزيل " + Updater.percent + "%";
            else if (Updater.lastError != null) status = Updater.lastError;
            else if (o != null) status = Updater.downloaded(c) != null ? "الإصدار " + o.version + " جاهز للتثبيت" : "الإصدار " + o.version + " متاح";
            else if (Updater.blockedByAndroid(c)) status = "يوجد إصدار أحدث يحتاج نظام Android أحدث من جهازك";
            else status = "أنت على آخر إصدار";
            items.add(Sheet.Item.header("الحالة"));
            items.add(Sheet.Item.of(status, R.drawable.ic_info, new Runnable() { public void run() { } }).sub("آخر تحقق: " + Updater.lastCheckText(c)).stay());
            if (o != null && o.mandatory) items.add(Sheet.Item.header("هذا التحديث مطلوب (إصلاح مهم)"));
            if (o != null && Updater.busy == Updater.IDLE) {
                if (Updater.downloaded(c) != null) {
                    items.add(Sheet.Item.of("تثبيت " + o.version, R.drawable.ic_refresh, new Runnable() { public void run() {
                        String err = Updater.install(c);
                        if (err != null) { Updater.lastError = err; Panel.refresh(); }
                        else Notice.toast(c, Updater.silentPossible(c) ? "جاري التحديث…" : "أكّد التثبيت على الشاشة");
                    } }).sub(Updater.silentPossible(c) ? "يُثبَّت مباشرة" : "سيطلب Android تأكيدك مرة واحدة").stay());
                } else {
                    items.add(Sheet.Item.of("تنزيل " + o.version, R.drawable.ic_refresh, new Runnable() { public void run() {
                        new Thread(new Runnable() { public void run() {
                            Updater.downloadNow(c);
                            new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() { public void run() { Panel.refresh(); } });
                        } }).start();
                        Panel.refresh();
                        h.postDelayed(tick[0], 700);
                    } }).sub(Updater.sizeText(o.size)).stay());
                }
            }
            if (Updater.busy == Updater.IDLE) {
                items.add(Sheet.Item.of("التحقق من التحديثات", R.drawable.ic_refresh, new Runnable() { public void run() {
                    Updater.check(c, true, new Updater.Done() { public void onDone() { Panel.refresh(); } });
                    Panel.refresh();
                    h.postDelayed(tick[0], 700);
                } }).stay());
            }
            if (o != null && o.notes.length() > 0) {
                items.add(Sheet.Item.header("ما الجديد في " + o.version));
                for (String line : o.notes.split("\n")) if (line.trim().length() > 0) items.add(Sheet.Item.header(line.trim()));
            }
            items.add(Sheet.Item.header("الإعدادات"));
            items.add(Sheet.Item.of("تنزيل التحديثات تلقائيًا", R.drawable.ic_eye, new Runnable() { public void run() {
                Updater.setAuto(c, !Updater.auto(c));
                Panel.refresh();
            } }).toggle(Updater.auto(c)).sub("يُنزَّل ويُفحص في الخلفية، والتثبيت بتأكيدك"));
            items.add(Sheet.Item.of("القناة التجريبية (Beta)", R.drawable.ic_eye, new Runnable() { public void run() {
                Updater.setChannel(c, "beta".equals(Updater.channel(c)) ? "stable" : "beta");
                Panel.refresh();
            } }).toggle("beta".equals(Updater.channel(c))).sub("إصدارات أبكر وقد لا تكون مستقرة"));
            String[] hist = Updater.history(c);
            if (hist.length > 0) {
                items.add(Sheet.Item.header("الإصدارات المنشورة"));
                for (String hl : hist) items.add(Sheet.Item.header(hl));
            }
            return items;
        } }, null, closer(c, onClose));
    }

    /** Opens a service's own page by name (used by the registry, so it does not need to know these screens). */
    static Runnable opener(final String page, final Context c, final View anchor, final Runnable onClose) {
        return new Runnable() { public void run() {
            Sheet.chained = true;
            if ("lights".equals(page)) lights(c, anchor, onClose);
            else if ("ac".equals(page)) ac(c, anchor, onClose);
            else if ("prayer".equals(page)) prayer(c, anchor, onClose);
        } };
    }

    private static String servicesSummary(Context c) {
        int ready = 0, todo = 0;
        for (Module m : Registry.offered(c)) {
            ServiceState s = Registry.state(c, m);
            if (s == ServiceState.READY) ready++; else if (s == ServiceState.UNLINKED) todo++;
        }
        return ready + " جاهزة" + (todo > 0 ? " · " + todo + " للربط" : "");
    }

    /**
     * Every service this TV can run, with its state. A switch turns it on or off (off = gone from the screen, but its link stays);
     * a service that needs linking opens its setup. Services this TV cannot run are not listed.
     */
    static void services(final Context c, final View anchor, final Runnable onClose) {
        Panel.show(c, "الخدمات", "فعّل ما تحتاجه فقط", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            for (final Module m : Registry.offered(c)) {
                ServiceState s = Registry.state(c, m);
                Runnable setup = m.setup(c, anchor, onClose);
                if (s == ServiceState.UNLINKED && setup != null) {
                    items.add(Sheet.Item.of(m.title, m.icon, setup).value("اربطها الآن").sub(m.about));
                } else {
                    items.add(Sheet.Item.of(m.title, m.icon, new Runnable() { public void run() {
                        m.setEnabled(c, !m.enabled(c));
                        Panel.refresh();
                    } }).toggle(m.enabled(c)).sub(Registry.label(s) + "  ·  " + m.about).stay());
                }
            }
            items.add(Sheet.Item.header("الإعداد"));
            items.add(Sheet.Item.of("إعادة الإعداد الأولي", R.drawable.ic_refresh, new Runnable() { public void run() { Setup.start(c); } })
                    .sub("اختر الخدمات والمظهر من البداية"));
            return items;
        } }, null, closer(c, onClose));
    }

    /** The poster style's footer: one quiet line instead of two bars. */
    private static View summary(Context c, Health.Info hi) {
        android.widget.TextView t = Sheet.text(c, "الرام " + hi.ramFreePct + "% متاحة  ·  التخزين \u2066"
                + String.format(java.util.Locale.US, "%.0f", hi.storageFreeMb / 1024.0) + " GB\u2069 حرة", 12.5f, Ds.TEXT2, false);
        t.setSingleLine(true);
        return t;
    }

    private static Sheet.Item back(final Context c, final View anchor, final Runnable onClose) {
        return Sheet.Item.of("رجوع", R.drawable.ic_back, new Runnable() { public void run() { Sheet.chained = true; show(c, anchor, onClose); } });
    }

    /**
     * Look and details. Every change is saved at once and the panel redraws itself (it stays open);
     * the home screen is rebuilt once, when the panel closes.
     */
    private static void appearance(final Context c, final View anchor, final Runnable onClose) {
        Panel.show(c, "المظهر", "الألوان والتفاصيل", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            if (!Theme.calm) {                              // the poster style has one fixed palette: no colour themes to pick
                items.add(Sheet.Item.header("السمة · " + Theme.NAMES[Theme.index]));
                items.add(Sheet.Item.swatches(Theme.NAMES[Theme.index], Theme.index, new Sheet.IntPick() { public void pick(int i) {
                    Theme.set(c, "theme", i);
                } }));
                if (!Theme.black) items.add(flag(c, "لون الخلفية يتبع التطبيق", "follow", Theme.follow, "الخلفية تتلوّن بلون التطبيق المحدد"));
            }
            items.add(Sheet.Item.header("الشاشة"));
            items.add(Sheet.Item.of("حواف الشاشة", R.drawable.ic_tv, new Runnable() { public void run() {
                Safe.setLevel(c, (Safe.level(c) + 1) % 3);
            } }).value(Safe.NAMES[Safe.level(c)]).sub("لو التلفزيون يقص أطراف الصورة").stay());
            items.add(Sheet.Item.of("صفوف التطبيقات", R.drawable.ic_apps, new Runnable() { public void run() {
                Theme.set(c, "rows", Theme.rows == 2 ? 1 : 2);
            } }).value(Theme.rows == 2 ? "صفّان" : "صف واحد").sub("رتّب التطبيقات على صف أو على صفين").stay());
            items.add(flag(c, "تخطيط مبسّط", "clean", Theme.clean, "بدون اسم التطبيق وأزرار فتح وخيارات وصورة الخلفية، وبلاطات أكبر بإطار أنيق"));
            items.add(flag(c, "التصميم الجديد «لوحة»", "calm", Theme.calm, "بطل كبير يتبع التطبيق، ورصيف من خمسة تطبيقات وزر «كل التطبيقات»، وبدون صفوف وعناوين"));
            items.add(Sheet.Item.header("الشريط العلوي"));
            items.add(flag(c, "بطاقة عند تشغيل جهاز", "inputoffer", InputOffer.enabled(c), "مثل PS5: بطاقة تعرض التحويل إليه بزر OK"));
            items.add(flag(c, "الدوك الذكي", "smartdock", Theme.smartDock, "أكثر خمسة تطبيقات تفتحها تصعد للدوك تلقائيًا"));
            items.add(flag(c, "الوقت بنظام 24 ساعة", "clock24", Theme.clock24, null));
            items.add(flag(c, "التاريخ الهجري", "hijri", Theme.hijri, null));
            items.add(flag(c, "الطقس", "weather", Theme.weather, "حسب موقعك من الـIP"));
            items.add(Sheet.Item.of("الاسم في التحية", R.drawable.ic_edit, new Runnable() { public void run() {
                RenameDialog.show(c, "الاسم في التحية", Theme.name, "بدون اسم", false, new RenameDialog.Callback() {
                    @Override public void onName(String n) {
                        Theme.set(c, "name", n == null ? "" : n.trim());
                        Panel.refresh();
                    }
                });
            } }).value(Theme.name.length() == 0 ? "بدون" : Theme.name).sub("فارغ = بدون تحية").stay());
            items.add(Sheet.Item.header("الرياضة"));
            items.add(Sheet.Item.of("المباريات والتنبيهات", R.drawable.ic_ball, new Runnable() { public void run() {
                Theme.set(c, "sports", !Theme.sports);
                Alerts.schedule(c);                    // arms or cancels the match alarms
            } }).toggle(Theme.sports).sub("بطاقة المباراة وتنبيهاتها"));
            return items;
        } }, null, closer(c, onClose));
    }

    /** A row with a real switch; OK flips it, saves it, and the panel redraws. */
    private static Sheet.Item flag(final Context c, String title, final String key, final boolean on, String sub) {
        Sheet.Item it = Sheet.Item.of(title, R.drawable.ic_eye, new Runnable() { public void run() { Theme.set(c, key, !on); if ("prayerAlert".equals(key)) Prayer.schedule(c); } }).toggle(on);
        return sub == null ? it : it.sub(sub);
    }

    private static void more(final Context c, final View anchor, final Runnable onClose) {
        Panel.show(c, "أدوات وصيانة", null, new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            if (Theme.sports) {
                items.add(Sheet.Item.header("المباريات"));
                items.add(Sheet.Item.of("تحديث المباريات الآن", R.drawable.ic_refresh, new Runnable() { public void run() {
                    Notice.toast(c, "جاري تحديث المباريات…");
                    Fixtures.refresh(c, true);
                } }).sub("إعادة تحميل المواعيد والنتائج"));
                items.add(Sheet.Item.of("تجربة تنبيه المباراة", R.drawable.ic_bell, new Runnable() { public void run() { AppService.testAlert(c); } })
                        .sub("يعرض الإشعار كما سيظهر قبل المباراة"));
            }
            items.add(Sheet.Item.header("الذاكرة"));
            items.add(flag(c, "تنظيف تلقائي قبل فتح التطبيق", "autoclean", Theme.autoClean, "ينهي تطبيقات الخلفية لو الرام قليلة. أوقفه كي لا يُغلق تطبيق خرجت منه بالغلط"));
            items.add(Sheet.Item.header("النظام"));
            items.add(Sheet.Item.of("التطبيقات", R.drawable.ic_apps, open(c, Settings.ACTION_APPLICATION_SETTINGS)).sub("إدارة التطبيقات المثبتة"));
            items.add(Sheet.Item.of("الموقع", R.drawable.ic_pin, open(c, Settings.ACTION_LOCATION_SOURCE_SETTINGS)).sub("لازم يكون شغّال لإظهار اسم الواي فاي"));
            items.add(Sheet.Item.of("الكيبورد", R.drawable.ic_keyboard, open(c, Settings.ACTION_INPUT_METHOD_SETTINGS)).sub("لوحة المفاتيح واللغات"));
            items.add(Sheet.Item.of("إمكانية الوصول", R.drawable.ic_access, open(c, Settings.ACTION_ACCESSIBILITY_SETTINGS)).sub("خدمة الريموت من الجوال"));
            items.add(Sheet.Item.header("الإنقاذ"));
            items.add(Sheet.Item.of("رجوع لواجهة Google TV", R.drawable.ic_home, new Runnable() { public void run() { googleTvPage(c); } })
                    .sub("يفتح صفحة التفعيل (زر Enable)"));
            items.add(Sheet.Item.of("تجربة شاشة الطوارئ", R.drawable.ic_warn, new Runnable() { public void run() {
                CrashGuard.simulate(c);
                c.startActivity(new Intent(c, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            } }).sub("للتأكد من خطة الإنقاذ فقط").danger());
            return items;
        } }, null, closer(c, onClose));
    }


    // ---- open apps (like a phone's app switcher) --------------------------------------------

    /** Apps you used recently: OK goes back to one, "close" ends its background process, and one row closes them all. */
    static void recents(final Context c, final View anchor, final Runnable onClose) {
        final Recents.Result[] res = new Recents.Result[1];
        Panel.show(c, "التطبيقات المفتوحة", "ارجع لتطبيق تركته، أو أغلقه", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            if (anchor != null || c instanceof HomeActivity) items.add(back(c, anchor, onClose));
            final Recents.Result r = res[0];
            if (r == null) { items.add(Sheet.Item.header("جاري القراءة…")); return items; }
            if (!r.allowed) {
                items.add(Sheet.Item.header("ما قدرت أقرأ التطبيقات المفتوحة: يحتاج إذناً يُمنح مرة وحدة بـadb (pm grant … android.permission.DUMP)"));
                return items;
            }
            if (r.apps.isEmpty()) { items.add(Sheet.Item.header("ما في تطبيقات مفتوحة")); return items; }
            items.add(Sheet.Item.header("ارجع إلى"));
            for (final Recents.Entry e : r.apps) {
                items.add(Sheet.Item.of(e.label, R.drawable.ic_apps, new Runnable() { public void run() {
                    Recents.open(c, e);
                    if (c instanceof android.app.Activity && !(c instanceof HomeActivity)) ((android.app.Activity) c).finish();
                } }).sub(e.running ? "مفتوح في الخلفية" : "سيفتح من جديد").icon(e.icon));
            }
            boolean any = false;
            for (Recents.Entry e : r.apps) if (e.running && !Cleaner.keepAlways(e.pkg)) any = true;
            if (any) {
                items.add(Sheet.Item.header("إغلاق"));
                items.add(Sheet.Item.of("إغلاق الكل", R.drawable.ic_trash, new Runnable() { public void run() {
                    List<String> all = new java.util.ArrayList<String>();
                    for (Recents.Entry e : r.apps) if (e.running && !Cleaner.keepAlways(e.pkg)) all.add(e.pkg);
                    closeThese(c, all);
                } }).sub("ينهي كل التطبيقات المفتوحة في الخلفية").danger());
                for (final Recents.Entry e : r.apps) {
                    if (!e.running || Cleaner.keepAlways(e.pkg)) continue;
                    items.add(Sheet.Item.of(e.label, R.drawable.ic_trash, new Runnable() { public void run() {
                        closeThese(c, java.util.Arrays.asList(e.pkg));
                    } }).sub("إغلاق").icon(e.icon));
                }
            }
            return items;
        } }, null, closer(c, onClose));
        Recents.load(c, new Recents.Done() { public void onDone(Recents.Result r) { res[0] = r; Panel.refresh(); } });
    }

    /** Ends the apps and shows a status card; the screen may flash Settings for a moment per app that needed a force stop. */
    private static void closeThese(final Context c, final List<String> pkgs) {
        if (pkgs.isEmpty()) return;
        Notice.show(c, Notice.WORKING, R.drawable.ic_trash, Ds.ACCENT, "التطبيقات المفتوحة", "جاري الإغلاق…", pkgs.size() + (pkgs.size() == 1 ? " تطبيق" : " تطبيقات"), null);
        final int n = pkgs.size();
        Recents.closeApps(c, pkgs, new Runnable() { public void run() {
            Notice.show(c, Notice.DONE, R.drawable.ic_trash, Ds.ACCENT, "التطبيقات المفتوحة", "تم الإغلاق", n + (n == 1 ? " تطبيق" : " تطبيقات"), null);
        } });
    }

    // ---- light switches (Smart Life / Tuya) -------------------------------------------------

    /** Each button of your switches as a tile (OK flips it, the panel stays open), then the routines. */
    static void lights(final Context c, final View anchor, final Runnable onClose) {
        if (Lights.configured(c)) Lights.refresh(c, new Lights.Done() { public void onDone(String error) { Panel.refresh(); } });
        Panel.show(c, "الإضاءة", "محلي أولًا، وبالسحابة عند الحاجة", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            if (!Lights.configured(c)) {
                items.add(Sheet.Item.header("ما في أجهزة بعد: على الماك شغّل tools/tuya-keys.py ثم أرسل الملف للتلفزيون (انظر README)"));
                return items;
            }
            items.add(Sheet.Item.header("الأزرار"));
            for (final Lights.Dev d : Lights.devices(c)) {
                for (final Lights.Gang g : d.gangs) {
                    Boolean st = Lights.stateOf(d.id, g.dp);
                    items.add(Sheet.Item.of(g.name, R.drawable.ic_bulb, new Runnable() { public void run() {
                        Lights.set(c, d.id, g.dp, null, new Lights.Done() { public void onDone(String error) { Panel.refresh(); } });
                    } }).value(st == null ? "…" : st ? "شغّالة" : "مطفأة").active(st != null && st).tile().stay());
                }
            }
            items.add(Sheet.Item.header("الروتين"));
            for (final Lights.Routine r : Lights.routines(c)) {
                items.add(Sheet.Item.of(r.name, R.drawable.ic_power, new Runnable() { public void run() {
                    Lights.run(c, r, new Lights.Done() { public void onDone(String error) { Panel.refresh(); } });
                } }).sub("ينفّذ كل أزراره معًا").stay());
            }
            items.add(Sheet.Item.header("إدارة"));
            items.add(Sheet.Item.of("مع إطفاء التلفزيون", R.drawable.ic_power, new Runnable() { public void run() {
                Lights.setOffWithTv(c, !Lights.offWithTv(c));
                Panel.refresh();
            } }).value(Lights.offWithTv(c) ? "تنطفئ الإضاءة" : "متوقف").sub("يطفئ كل اللمبات لما يدخل التلفزيون في السكون").stay());
            items.add(Sheet.Item.of("تحديث الحالة", R.drawable.ic_refresh, new Runnable() { public void run() {
                Lights.refresh(c, new Lights.Done() { public void onDone(String error) {
                    if (error.length() > 0) Notice.toast(c, "الإضاءة: " + error);
                    Panel.refresh();
                } });
            } }).sub("يقرأ حالة كل زر من السويتشات").stay());
            items.add(Sheet.Item.of("فصل الإضاءة", R.drawable.ic_trash, new Runnable() { public void run() {
                Lights.disconnect(c);
                Panel.refresh();
            } }).sub("يمسح الأجهزة والمفاتيح من التلفزيون").danger().stay());
            return items;
        } }, null, closer(c, onClose));
    }

    // ---- prayer times -----------------------------------------------------------------------

    /** Switch the prayer times on or off, pick the method (Umm al-Qura or Jafari), and the optional card at each prayer. */
    static void prayer(final Context c, final View anchor, final Runnable onClose) {
        Panel.show(c, "مواقيت الصلاة", "تُحسب على التلفزيون حسب موقعك، بدون إنترنت", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            items.add(flag(c, "إظهار مواقيت الصلاة", "prayer", Theme.prayer, "الصلاة القادمة تحت التاريخ، وصفحة «اليوم»، وشاشة التوقف"));
            if (Theme.prayer) {
                items.add(Sheet.Item.header("طريقة الحساب"));
                items.add(method(c, 0, PrayerTimes.METHODS[0], "خمس صلوات: الفجر، الظهر، العصر، المغرب، العشاء"));
                items.add(method(c, 1, PrayerTimes.METHODS[1], "ثلاثة أوقات: الفجر، الظهر والعصر، المغرب والعشاء (معهد ليفا، قم)"));
                items.add(method(c, 2, PrayerTimes.METHODS[2], "نفس الجعفري لكن بفجر محلي كما في تقاويم الخليج"));
                items.add(Sheet.Item.header("ضبط بالدقائق لمطابقة تقويم بلدك"));
                final long[] tt = Prayer.today(c, System.currentTimeMillis());
                String[] names = {"الفجر", "الظهر والعصر", "المغرب والعشاء"};
                int[] at = {0, 2, 4};
                for (int i = 0; i < 3; i++) {
                    final int k = i;
                    int off = PrayerTimes.offsets[i];
                    items.add(Sheet.Item.of(names[i], R.drawable.ic_pin, new Runnable() { public void run() {
                        int v = PrayerTimes.offsets[k];
                        v = v >= 5 ? -5 : v + 1;                              // 0, +1 … +5, then −5 … −1, then 0 again
                        Theme.set(c, "prayerOff" + k, v);
                        Prayer.schedule(c);
                    } }).value(off == 0 ? "بدون" : (off > 0 ? "+" : "−") + Math.abs(off) + " د")
                            .sub("الآن " + WidgetView.fmt(Theme.clock24 ? "HH:mm" : "h:mm a", WidgetView.GREG, tt[at[i]]) + " · اضغط OK للتغيير").stay());
                }
                items.add(Sheet.Item.header("التنبيه"));
                items.add(flag(c, "بطاقة عند كل وقت صلاة", "prayerAlert", Theme.prayerAlert, "بطاقة صغيرة دون أي صوت"));
            }
            return items;
        } }, null, closer(c, onClose));
    }

    /** One choice of method: a tick shows the one in use. */
    private static Sheet.Item method(final Context c, final int m, String title, String sub) {
        return Sheet.Item.of(title, R.drawable.ic_pin, new Runnable() { public void run() {
            Theme.set(c, "prayerMethod", m);
            Prayer.schedule(c);
        } }).value(Theme.prayerMethod == m ? "✓ مختارة" : null).sub(sub).stay();
    }

    // ---- sleep timer ------------------------------------------------------------------------

    /** Pick a time: the TV goes to standby after it (a card warns a minute before) and the lights follow. */
    private static void sleep(final Context c, final View anchor, final Runnable onClose) {
        Panel.show(c, "مؤقت النوم", "يُطفأ التلفزيون بعد المدة، وتنطفئ الإضاءة معه", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            String left = SleepTimer.remaining(c);
            if (left != null) {
                items.add(Sheet.Item.header("يعمل الآن · " + left));
                items.add(Sheet.Item.of("إيقاف المؤقت", R.drawable.ic_trash, new Runnable() { public void run() { SleepTimer.cancel(c); } }).danger());
            }
            items.add(Sheet.Item.header("اختر المدة"));
            final int[] mins = {15, 30, 45, 60, 90, 120};
            for (final int m : mins) {
                items.add(Sheet.Item.of(m == 60 ? "ساعة" : m == 120 ? "ساعتان" : m == 90 ? "ساعة ونصف" : m + " دقيقة", R.drawable.ic_power,
                        new Runnable() { public void run() { SleepTimer.start(c, m); } }));
            }
            items.add(Sheet.Item.header("الآن"));
            items.add(Sheet.Item.of("إطفاء التلفزيون الآن", R.drawable.ic_power, new Runnable() { public void run() { SleepTimer.off(c); } })
                    .sub("نفس زر الإطفاء في الجوال").danger());
            return items;
        } }, null, closer(c, onClose));
    }

    // ---- air conditioner (through Alexa) ----------------------------------------------------

    /** The commands you made in Voice Monkey: OK sends one, the panel stays open so you can send another. */
    private static void ac(final Context c, final View anchor, final Runnable onClose) {
        Panel.show(c, "المكيف", "أوامر عبر Alexa", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            if (!Ac.hasToken(c)) {
                items.add(Sheet.Item.header("ما في رمز بعد: افتح صفحة الجوال (الجوال ← الرابط) والصق رمز Voice Monkey في قسم «المكيف»"));
                return items;
            }
            List<Ac.Cmd> cmds = Ac.list(c);
            items.add(Sheet.Item.header(cmds.isEmpty() ? "ما في أوامر: أنشئ Trigger في Voice Monkey ثم حدّث" : "الأوامر"));
            for (final Ac.Cmd m : cmds) {
                items.add(Sheet.Item.of(m.name, R.drawable.ic_snow, new Runnable() { public void run() { Ac.send(c, m.id); } })
                        .sub("اضغط للإرسال").stay());
            }
            items.add(Sheet.Item.header("إدارة"));
            items.add(Sheet.Item.of("تحديث الأوامر", R.drawable.ic_refresh, new Runnable() { public void run() {
                Notice.toast(c, "جاري التحديث…");
                Ac.refresh(c, new Ac.Done() { public void onDone(String error) {
                    if (error.length() > 0) Notice.toast(c, "المكيف: " + error);
                    Panel.refresh();
                } });
            } }).sub("يجلب الأوامر الجديدة من Voice Monkey").stay());
            items.add(Sheet.Item.of("فصل المكيف", R.drawable.ic_trash, new Runnable() { public void run() {
                Ac.disconnect(c);
                Panel.refresh();
            } }).sub("يمسح الرمز والأوامر من التلفزيون").danger().stay());
            return items;
        } }, null, closer(c, onClose));
    }

    // ---- your own remote buttons ------------------------------------------------------------

    /** The list of remote buttons you linked to apps, plus "add a button". */
    private static void remoteKeys(final Context c, final View anchor, final Runnable onClose) {
        Panel.show(c, "أزرار الريموت", "اربط أي زر في الريموت بالتطبيق اللي تختاره", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(back(c, anchor, onClose));
            if (!ControlService.ready()) items.add(Sheet.Item.header("⚠ خدمة الإتاحة (Albrhi Remote Control) غير شغّالة: الأزرار المخصصة لن تعمل. فعّلها من الإعدادات ← إمكانية الوصول"));
            List<KeyMap.Entry> es = KeyMap.list(c);
            if (!es.isEmpty()) items.add(Sheet.Item.header("الأزرار المربوطة"));
            for (final KeyMap.Entry e : es) {
                items.add(Sheet.Item.of(KeyMap.titleOf(e), R.drawable.ic_apps, new Runnable() { public void run() {
                    Sheet.chained = true;
                    keyDetail(c, anchor, onClose, e.code);
                } }).sub(KeyMap.actionText(c, e.pkg)).icon(KeyMap.iconOf(c, e.pkg)));
            }
            items.add(Sheet.Item.header("جديد"));
            items.add(Sheet.Item.of("إضافة زر", R.drawable.ic_edit, new Runnable() { public void run() {
                Sheet.chained = true;
                addKey(c, anchor, onClose);
            } }).sub("اضغط زرًا في الريموت ثم اختر تطبيقه"));
            return items;
        } }, null, closer(c, onClose));
    }

    /** Waits for you to press a button on the remote, then asks which app it should open. */
    private static void addKey(final Context c, final View anchor, final Runnable onClose) {
        LearnDialog.show(c, new KeyMap.Learn() { @Override public void onKey(final int code) {
            pickApp(c, anchor, onClose, "اختر التطبيق لـ" + KeyMap.titleOf(code0(c, code)), new Runnable() { public void run() { remoteKeys(c, anchor, onClose); } },
                    new PickApp() { public void pick(String pkg) {
                        KeyMap.put(c, code, pkg, null);
                        Notice.toast(c, "تم: " + KeyMap.titleOf(code0(c, code)) + " ← " + KeyMap.labelOf(c, pkg));                        remoteKeys(c, anchor, onClose);
                    } });
        } }, new Runnable() { public void run() { remoteKeys(c, anchor, onClose); } });
    }

    private interface PickApp { void pick(String pkg); }

    /** An entry for this code (a throw-away one before it is saved), so its automatic name can be shown. */
    private static KeyMap.Entry code0(Context c, int code) {
        KeyMap.Entry e = KeyMap.get(c, code);
        if (e != null) return e;
        e = new KeyMap.Entry();
        e.code = code;
        e.name = "";
        return e;
    }

    /** Every installed app with its icon; OK picks one. */
    private static void pickApp(final Context c, final View anchor, final Runnable onClose, String title, final Runnable onBack, final PickApp cb) {
        final List<KeyMap.AppRef> apps = KeyMap.apps(c);
        Panel.show(c, title, "التطبيقات المثبتة", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            items.add(Sheet.Item.of("رجوع", R.drawable.ic_back, new Runnable() { public void run() { Sheet.chained = true; onBack.run(); } }));
            items.add(Sheet.Item.header("أدوات"));
            items.add(Sheet.Item.of("التطبيقات المفتوحة", R.drawable.ic_refresh, new Runnable() { public void run() { Sheet.chained = true; cb.pick(KeyMap.ACT_RECENTS); } })
                    .sub("يفتح لوحة الرجوع للتطبيقات وإغلاقها"));
            items.add(Sheet.Item.of("شاشة الانتظار", R.drawable.ic_eye, new Runnable() { public void run() { Sheet.chained = true; cb.pick(KeyMap.ACT_SAVER); } })
                    .sub("تشغّل شاشة الانتظار فوراً (اضغط أي زر لتخرج)"));
            List<Ac.Cmd> acs = Registry.show(c, "ac") ? Ac.list(c) : new java.util.ArrayList<Ac.Cmd>();
            List<Lights.Target> lts = Registry.show(c, "lights") ? Lights.targets(c) : new java.util.ArrayList<Lights.Target>();
            if (!lts.isEmpty()) {
                items.add(Sheet.Item.header("الإضاءة"));
                for (final Lights.Target t : lts) {
                    items.add(Sheet.Item.of(t.title, R.drawable.ic_bulb, new Runnable() { public void run() { Sheet.chained = true; cb.pick("lt:" + t.token); } })
                            .sub(t.sub));
                }
                if (acs.isEmpty()) items.add(Sheet.Item.header("التطبيقات"));
            }
            if (!acs.isEmpty()) {
                items.add(Sheet.Item.header("المكيف"));
                for (final Ac.Cmd m : acs) {
                    items.add(Sheet.Item.of(m.name, R.drawable.ic_snow, new Runnable() { public void run() { Sheet.chained = true; cb.pick("ac:" + m.id); } })
                            .sub("يرسل الأمر للمكيف"));
                }
                items.add(Sheet.Item.header("التطبيقات"));
            }
            for (final KeyMap.AppRef a : apps) {
                items.add(Sheet.Item.of(a.label, R.drawable.ic_apps, new Runnable() { public void run() { Sheet.chained = true; cb.pick(a.pkg); } }).icon(a.icon));
            }
            return items;
        } }, null, closer(c, onClose));
    }

    /** One linked button: change its app, rename it, or remove it. */
    private static void keyDetail(final Context c, final View anchor, final Runnable onClose, final int code) {
        final KeyMap.Entry e0 = KeyMap.get(c, code);
        if (e0 == null) { remoteKeys(c, anchor, onClose); return; }
        Panel.show(c, KeyMap.titleOf(e0), KeyMap.actionText(c, e0.pkg), new Panel.Builder() { public List<Sheet.Item> items() {
            final KeyMap.Entry e = KeyMap.get(c, code);
            List<Sheet.Item> items = Sheet.list();
            items.add(Sheet.Item.of("رجوع", R.drawable.ic_back, new Runnable() { public void run() { Sheet.chained = true; remoteKeys(c, anchor, onClose); } }));
            if (e == null) return items;
            items.add(Sheet.Item.of("تغيير التطبيق", R.drawable.ic_apps, new Runnable() { public void run() {
                Sheet.chained = true;
                pickApp(c, anchor, onClose, "اختر التطبيق لزر \u2068" + KeyMap.titleOf(e) + "\u2069", new Runnable() { public void run() { keyDetail(c, anchor, onClose, code); } },
                        new PickApp() { public void pick(String pkg) { KeyMap.put(c, code, pkg, null); keyDetail(c, anchor, onClose, code); } });
            } }).value(KeyMap.labelOf(c, e.pkg)).icon(KeyMap.iconOf(c, e.pkg)));
            items.add(Sheet.Item.of("ضغطتان سريعتان", R.drawable.ic_apps, new Runnable() { public void run() {
                Sheet.chained = true;
                pickApp(c, anchor, onClose, "ماذا تفعل الضغطتان؟", new Runnable() { public void run() { keyDetail(c, anchor, onClose, code); } },
                        new PickApp() { public void pick(String pkg) { KeyMap.setDouble(c, code, pkg); keyDetail(c, anchor, onClose, code); } });
            } }).value(e.pkg2 == null || e.pkg2.length() == 0 ? "غير محدد" : KeyMap.labelOf(c, e.pkg2)));
            if (e.pkg2 != null && e.pkg2.length() > 0) {
                items.add(Sheet.Item.of("إلغاء الضغطتين", R.drawable.ic_trash, new Runnable() { public void run() {
                    KeyMap.setDouble(c, code, null);
                    Panel.refresh();
                } }).stay());
            }
            items.add(Sheet.Item.of("إعادة تسمية الزر", R.drawable.ic_edit, new Runnable() { public void run() {
                RenameDialog.show(c, "اسم الزر", e.name == null ? "" : e.name, KeyMap.defaultName(code), false, new RenameDialog.Callback() {
                    @Override public void onName(String n) { KeyMap.rename(c, code, n); Panel.refresh(); }
                });
            } }).value(KeyMap.titleOf(e)).stay());
            items.add(Sheet.Item.of("حذف الزر", R.drawable.ic_trash, new Runnable() { public void run() {
                KeyMap.remove(c, code);
                Sheet.chained = true;
                remoteKeys(c, anchor, onClose);
            } }).sub("يرجع الزر لعمله الأصلي في التلفزيون").danger());
            return items;
        } }, null, closer(c, onClose));
    }

    /** Just the network's name, short enough for a tile. */
    private static String networkName(Context c) {
        String s = networkSummary(c);
        int i = s.indexOf("  ·  ");
        return i > 0 ? s.substring(0, i) : s;
    }

    /** Ends background apps (never the one on screen) and tells you how much memory came back. */
    static void cleanMemory(final Context c) {
        Notice.toast(c, "جاري تنظيف الذاكرة…");
        Cleaner.clean(c, new Cleaner.Done() {
            public void onDone(int freedMb, int apps) {
                Banner.show(c, "تنظيف الذاكرة", freedMb > 0 ? "تحرّر " + freedMb + " MB" : "الذاكرة نظيفة أصلًا",
                        apps + " تطبيق راجعته · ما لمست التطبيق المفتوح", null, null, 6);
            }
        });
    }

    private static String networkSummary(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            if (nc == null) return "غير متصل";
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "إيثرنت";
            WifiInfo wi = ((WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).getConnectionInfo();
            String s = wi.getSSID();
            String name = s == null || s.contains("unknown ssid") ? "Wi-Fi" : s.replace("\"", "");
            return name + "  ·  \u2066" + wi.getLinkSpeed() + " Mbps\u2069";
        } catch (Throwable t) {
            return "حالة الاتصال والشبكات";
        }
    }

    private static Runnable open(final Context c, final String action) {
        return new Runnable() { public void run() {
            try { c.startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) { }
        } };
    }

    /** Google TV launcher's page in Settings: it has the Enable button while it is disabled. */
    private static void googleTvPage(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:com.google.android.apps.tv.launcherx")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            try { c.startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) { }
        }
    }
}
