package com.albrhi.tvwidget;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The first-run setup: a real walk through the settings, one short page at a time. What this TV is, what the app may do,
 * the look, the details of the home screen, which services to use (and how each should behave), updates, and a summary.
 * Every choice is applied at once and can be changed later from Quick settings; every page can be skipped. Built for the
 * remote: arrows move, OK toggles or cycles a choice, Back goes one step back.
 */
public class SetupActivity extends Activity {
    private static final int DEVICE = 0, PERMS = 1, LOOK = 2, DETAILS = 3, SERVICES = 4, SVC_DETAIL = 5, UPDATES = 6, DONE = 7;

    private float dn;
    private int at;                       // index into the list of pages
    private LinearLayout column;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dn = getResources().getDisplayMetrics().density;
        if (!Setup.started(this)) {                         // the first time: the recommended design is the starting point
            Setup.markStarted(this);
            Theme.set(this, "calm", true);
        }
        Theme.load(this);
        render();
    }

    private int px(float v) { return Math.round(v * dn); }

    /** The pages in order; the service-details page appears only when an enabled service has something to set. */
    private List<Integer> pages() {
        List<Integer> l = new ArrayList<Integer>();
        l.add(DEVICE);
        l.add(PERMS);
        l.add(LOOK);
        l.add(DETAILS);
        l.add(SERVICES);
        if (hasServiceDetails()) l.add(SVC_DETAIL);
        l.add(UPDATES);
        l.add(DONE);
        return l;
    }

    private boolean on(String id) {
        Module m = Registry.get(id);
        return m != null && Registry.state(this, m) != ServiceState.UNSUPPORTED && m.enabled(this);
    }

    private boolean hasServiceDetails() { return on("prayer") || on("lights") || on("ac") || on("sports") || on("airplay") || on("inputoffer"); }

    private void render() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ds.BG);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout outer = new LinearLayout(this);
        outer.setGravity(Gravity.CENTER);
        outer.setPadding(px(40), px(30), px(40), px(30));
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        outer.addView(column, new LinearLayout.LayoutParams(px(640), -2));
        sv.addView(outer, new ScrollView.LayoutParams(-1, -1));
        setContentView(sv);

        List<Integer> pages = pages();
        if (at >= pages.size()) at = pages.size() - 1;
        column.addView(label((at + 1) + " / " + pages.size(), 13, Ds.TEXT3, false));
        int page = pages.get(at);
        View first;
        switch (page) {
            case DEVICE: first = pageDevice(); break;
            case PERMS: first = pagePerms(); break;
            case LOOK: first = pageLook(); break;
            case DETAILS: first = pageDetails(); break;
            case SERVICES: first = pageServices(); break;
            case SVC_DETAIL: first = pageServiceDetails(); break;
            case UPDATES: first = pageUpdates(); break;
            default: first = pageDone();
        }
        if (first != null) first.requestFocus();
    }

    // ---- 1: the device --------------------------------------------------------------------------

    private View pageDevice() {
        Caps k = Caps.get(this);
        title("أهلاً بك في Albrhi Home");
        body("سنمرّ معك على إعدادات الواجهة خطوة خطوة، وتختار ما يناسبك. كل شيء قابل للتغيير لاحقًا، وتقدر تتخطى أي صفحة.");
        line("الجهاز", k.maker + " " + k.model);
        line("النظام", "Android " + k.osVersion + "  ·  " + k.platform);
        line("الشاشة", "⁦" + k.widthPx + " × " + k.heightPx + "⁩");
        line("الذاكرة", String.format(java.util.Locale.US, "%.1f", k.ramMb / 1024.0) + " GB" + (k.lowEnd ? "  ·  وضع أداء خفيف" : ""));
        line("الإمكانيات", (k.cec ? "HDMI-CEC  ·  " : "") + (k.liveTv ? "مدخلات HDMI  ·  " : "") + (k.airPlay ? "AirPlay  ·  " : "") + "ريموت وأسهم");
        return buttons("ابدأ", null);
    }

    // ---- 2: the permissions ---------------------------------------------------------------------

    private View pagePerms() {
        title("الصلاحيات");
        body("هذه ما يحتاجه التطبيق ليعمل كاملًا. اضغط على أي سطر ناقص لتفعيله، وتقدر تتخطى وترجع لها من الإعدادات السريعة ← الصلاحيات.");
        View first = null;
        boolean missingFirst = false;
        if (!SelfGrant.missingIds(this).isEmpty()) {
            final LinearLayout all = row();
            all.addView(column("فعّل كل الناقص تلقائيًا", "فعّل «تصحيح USB» من خيارات المطوّر، ثم اضغط هنا ووافق على المربع مرة واحدة"), new LinearLayout.LayoutParams(0, -2, 1f));
            all.addView(pill("تلقائي", true), new LinearLayout.LayoutParams(-2, -2));
            all.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                Notice.show(SetupActivity.this, Notice.WORKING, R.drawable.ic_access, Ds.ACCENT, "الصلاحيات", "جاري التفعيل…", "قد يظهر مربع السماح على الشاشة", null);
                SelfGrant.grantAll(SetupActivity.this, new Shell.Result() { public void done(boolean ok, String message) {
                    Notice.show(SetupActivity.this, ok ? Notice.DONE : Notice.FAIL, R.drawable.ic_access, ok ? Ds.ACCENT : Ds.DANGER, "الصلاحيات", message, null, null);
                    render();
                } });
            } });
            column.addView(all, rowParams());
            first = all;
            missingFirst = true;
        }
        for (final Perms.Item p : Perms.list(this)) {
            View r = permRow(p);
            column.addView(r, rowParams());
            if (first == null || (!p.ok && !missingFirst)) first = r;
            if (!p.ok) missingFirst = true;
        }
        buttons("التالي", "رجوع");
        return first;
    }

    // ---- 3: the look ----------------------------------------------------------------------------

    private View pageLook() {
        title("المظهر");
        body("اختر شكل الواجهة. كل تغيير يُحفظ فورًا.");
        View first = choiceRow("التصميم", new String[]{"Poster (الجديد)", "الكلاسيكي"}, Theme.calm ? 0 : 1,
                Theme.calm ? "داكن هادئ بتمييز واحد، وصفحة ثانية لكل التطبيقات" : "الشكل القديم: بطل كبير بلون التطبيق وصفوف مرتبة",
                true, new Pick() { public void pick(int i) { Theme.set(SetupActivity.this, "calm", i == 0); } });
        column.addView(first, rowParams());
        if (!Theme.calm) {
            column.addView(choiceRow("السمة", Theme.NAMES, Theme.index, "ألوان الواجهة الكلاسيكية", false,
                    new Pick() { public void pick(int i) { Theme.set(SetupActivity.this, "theme", i); } }), rowParams());
            if (!Theme.black) column.addView(toggleRow("لون الخلفية يتبع التطبيق", "الخلفية تتلوّن بلون التطبيق المحدد", Theme.follow,
                    new Toggle() { public void set(boolean on) { Theme.set(SetupActivity.this, "follow", on); } }), rowParams());
            column.addView(toggleRow("تخطيط مبسّط", "بدون اسم التطبيق وأزرار فتح وخيارات وصورة الخلفية", Theme.clean,
                    new Toggle() { public void set(boolean on) { Theme.set(SetupActivity.this, "clean", on); } }), rowParams());
        }
        column.addView(choiceRow("صفوف التطبيقات", new String[]{"صف واحد", "صفّان"}, Theme.rows == 2 ? 1 : 0, "رتّب التطبيقات على صف أو على صفين", false,
                new Pick() { public void pick(int i) { Theme.set(SetupActivity.this, "rows", i + 1); } }), rowParams());
        column.addView(choiceRow("حواف الشاشة", Safe.NAMES, Safe.level(this), "لو تلفزيونك يقص أطراف الصورة زِدها حتى يظهر كل شيء", false,
                new Pick() { public void pick(int i) { Safe.setLevel(SetupActivity.this, i); } }), rowParams());
        buttons("التالي", "رجوع");
        return first;
    }

    // ---- 4: the details -------------------------------------------------------------------------

    private View pageDetails() {
        title("تفاصيل الشاشة الرئيسية");
        body("الاسم والوقت والتاريخ ورصيف التطبيقات.");
        View first = textRow("الاسم في التحية", "يظهر فوق الشاشة الرئيسية (مثل: مساء الخير يا أحمد). اتركه فارغًا لإخفائه", Theme.name, new TextPick() {
            public void pick(String s) { Theme.set(SetupActivity.this, "name", s); }
        });
        column.addView(first, rowParams());
        column.addView(toggleRow("الوقت بنظام 24 ساعة", null, Theme.clock24, new Toggle() { public void set(boolean on) { Theme.set(SetupActivity.this, "clock24", on); } }), rowParams());
        column.addView(toggleRow("التاريخ الهجري", "بجانب التاريخ الميلادي", Theme.hijri, new Toggle() { public void set(boolean on) { Theme.set(SetupActivity.this, "hijri", on); } }), rowParams());
        column.addView(toggleRow("الدوك الذكي", "أكثر خمسة تطبيقات تفتحها تصعد للرصيف تلقائيًا", Theme.smartDock, new Toggle() { public void set(boolean on) { Theme.set(SetupActivity.this, "smartdock", on); } }), rowParams());
        buttons("التالي", "رجوع");
        return first;
    }

    // ---- 5: the services ------------------------------------------------------------------------

    private View pageServices() {
        title("الخدمات");
        body("هذه الخدمات التي يدعمها تلفزيونك. فعّل ما تحتاجه فقط، وما لا تريده لن يظهر في أي مكان. ما يحتاج ربطًا (مثل الإضاءة والمكيف) تربطه لاحقًا من الإعدادات السريعة ← الخدمات.");
        View first = null;
        for (final Module m : Registry.offered(this)) {
            String sub = m.about + (Registry.state(this, m) == ServiceState.UNLINKED ? "  ·  تحتاج ربطًا لاحقًا" : "");
            View r = toggleRow(m.title, sub, m.enabled(this), new Toggle() { public void set(boolean on) { m.setEnabled(SetupActivity.this, on); } });
            column.addView(r, rowParams());
            if (first == null) first = r;
        }
        buttons("التالي", "رجوع");
        return first;
    }

    // ---- 6: how each chosen service behaves -----------------------------------------------------

    private View pageServiceDetails() {
        title("إعداد الخدمات التي اخترتها");
        body("اضبط سلوك كل خدمة. تقدر تغيّر هذا لاحقًا.");
        View first = null;
        if (on("prayer")) {
            first = choiceRow("طريقة حساب الصلاة", PrayerTimes.METHODS, Theme.prayerMethod, "تُحسب على التلفزيون بدون إنترنت. تعديل الدقائق لاحقًا من الإعدادات ← الصلاة", false,
                    new Pick() { public void pick(int i) { Theme.set(SetupActivity.this, "prayerMethod", i); Prayer.schedule(SetupActivity.this); } });
            column.addView(first, rowParams());
            column.addView(toggleRow("تنبيه عند دخول الوقت", "بطاقة صغيرة عند كل صلاة", Theme.prayerAlert, new Toggle() {
                public void set(boolean on) { Theme.set(SetupActivity.this, "prayerAlert", on); Prayer.schedule(SetupActivity.this); }
            }), rowParams());
        }
        if (on("sports")) info("المباريات: بطاقة المباراة القادمة وتنبيهات قبلها بـ15 دقيقة وعند البداية والنهاية.");
        if (on("lights")) info(Registry.state(this, "lights") == ServiceState.UNLINKED ? "الإضاءة: اربط لمبات Smart Life / Tuya من الإعدادات السريعة ← الخدمات، وتظهر بعدها المشاهد (مضيء، هادئ، نوم، إطفاء الكل)." : "الإضاءة: مربوطة وجاهزة.");
        if (on("ac")) info(Registry.state(this, "ac") == ServiceState.UNLINKED ? "المكيف: يحتاج رمز Voice Monkey. الصقه من صفحة الجوال (الإعدادات السريعة ← الجوال) ثم تظهر أوامره." : "المكيف: مربوط وجاهز.");
        if (on("airplay")) info("AirPlay: مدخل في الشريط العلوي للبث من آيفون أو ماك.");
        if (on("inputoffer")) info("عند تشغيل جهاز على HDMI (مثل PS5) تظهر بطاقة تعرض التحويل له بزر OK خلال 15 ثانية.");
        buttons("التالي", "رجوع");
        return first;
    }

    // ---- 7: updates -----------------------------------------------------------------------------

    private View pageUpdates() {
        title("التحديثات");
        body("يتحقق التطبيق من إصدارات GitHub في الخلفية ويتأكد من سلامة الملف وتوقيعه، والتثبيت دائمًا بتأكيدك.");
        View first = toggleRow("تنزيل التحديثات تلقائيًا", "يُنزَّل ويُفحص في الخلفية", Updater.auto(this), new Toggle() { public void set(boolean on) { Updater.setAuto(SetupActivity.this, on); } });
        column.addView(first, rowParams());
        column.addView(toggleRow("القناة التجريبية (Beta)", "إصدارات أبكر وقد لا تكون مستقرة", "beta".equals(Updater.channel(this)), new Toggle() {
            public void set(boolean on) { Updater.setChannel(SetupActivity.this, on ? "beta" : "stable"); }
        }), rowParams());
        buttons("التالي", "رجوع");
        return first;
    }

    // ---- 8: the summary -------------------------------------------------------------------------

    private View pageDone() {
        title("جاهز");
        body("هذا ملخص ما اخترته. تقدر تغيّر أي شيء من الإعدادات السريعة، وتجعل Albrhi Home الشاشة الرئيسية من ← الشاشة الرئيسية.");
        line("التصميم", Theme.calm ? "Poster" : "كلاسيكي · " + Theme.NAMES[Theme.index]);
        line("التحية", Theme.name.length() > 0 ? Theme.name : "بدون");
        StringBuilder sv = new StringBuilder();
        for (Module m : Registry.offered(this)) if (m.enabled(this)) sv.append(sv.length() > 0 ? "، " : "").append(m.title);
        line("الخدمات", sv.length() > 0 ? sv.toString() : "بدون");
        if (on("prayer")) line("الصلاة", PrayerTimes.METHODS[Theme.prayerMethod]);
        line("التحديثات", (Updater.auto(this) ? "تلقائي" : "يدوي") + "  ·  " + ("beta".equals(Updater.channel(this)) ? "تجريبي" : "مستقر"));
        return buttons("افتح الرئيسية", "رجوع");
    }

    // ---- pieces ---------------------------------------------------------------------------------

    private interface Toggle { void set(boolean on); }
    private interface Pick { void pick(int i); }
    private interface TextPick { void pick(String s); }

    private TextView label(String s, float sp, int color, boolean medium) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(medium ? Fonts.medium : Fonts.regular);
        t.setGravity(Gravity.START);
        return t;
    }

    private void title(String s) {
        TextView t = label(s, 30, Ds.TEXT, true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = px(10);
        column.addView(t, p);
    }

    private void body(String s) {
        TextView t = label(s, 15, Ds.TEXT2, false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = px(8);
        p.bottomMargin = px(14);
        column.addView(t, p);
    }

    private void info(String s) {
        TextView t = label(s, 14, Ds.TEXT2, false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = px(10);
        column.addView(t, p);
    }

    private void line(String k, String v) {
        LinearLayout r = new LinearLayout(this);
        r.setPadding(0, px(9), 0, px(9));
        TextView a = label(k, 15, Ds.TEXT3, false);
        TextView b = label(v, 16, Ds.TEXT, false);
        b.setGravity(Gravity.END);
        r.addView(a, new LinearLayout.LayoutParams(px(110), -2));
        r.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
        column.addView(r, new LinearLayout.LayoutParams(-1, -2));
        View hair = new View(this);
        hair.setBackgroundColor(Ds.HAIR);
        column.addView(hair, new LinearLayout.LayoutParams(-1, 1));
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = px(6);
        return p;
    }

    /** The common look of a focusable row: a lifted surface, a ring when focused. Returns the row; fill it with children. */
    private LinearLayout row() {
        final LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setClickable(true);
        r.setPadding(px(16), px(10), px(16), px(10));
        final android.graphics.drawable.GradientDrawable idle = Ds.fill(dn, Ds.SURFACE, 14);
        final android.graphics.drawable.GradientDrawable focus = Ds.fill(dn, Ds.SURFACE2, 14, Ds.TEXT, 2);
        r.setBackground(idle);
        r.setOnFocusChangeListener(new View.OnFocusChangeListener() { public void onFocusChange(View v, boolean f) { r.setBackground(f ? focus : idle); } });
        return r;
    }

    private LinearLayout column(String title, String sub) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(label(title, 17, Ds.TEXT, true));
        if (sub != null) col.addView(label(sub, 12.5f, Ds.TEXT2, false));
        return col;
    }

    private TextView pill(String text, boolean strong) {
        TextView p = label(text, 13, strong ? Ds.INK : Ds.TEXT, true);
        p.setGravity(Gravity.CENTER);
        p.setPadding(px(14), px(5), px(14), px(5));
        p.setBackground(Ds.fill(dn, strong ? Ds.ACCENT : Ds.SURFACE3, 14));
        return p;
    }

    private View toggleRow(String title, String sub, boolean on, final Toggle cb) {
        LinearLayout r = row();
        r.addView(column(title, sub), new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView pill = pill("", true);
        r.addView(pill, new LinearLayout.LayoutParams(-2, -2));
        final boolean[] state = {on};
        final Runnable paint = new Runnable() { public void run() {
            pill.setText(state[0] ? "مفعّل" : "معطّل");
            pill.setTextColor(state[0] ? Ds.INK : Ds.TEXT2);
            pill.setBackground(Ds.fill(dn, state[0] ? Ds.ACCENT : Ds.SURFACE3, 14));
        } };
        paint.run();
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { state[0] = !state[0]; cb.set(state[0]); paint.run(); } });
        return r;
    }

    /** A choice among a few options: OK moves to the next one (and around). {@code redraw} rebuilds the page (for choices that show or hide others). */
    private View choiceRow(String title, final String[] options, int current, String sub, final boolean redraw, final Pick cb) {
        LinearLayout r = row();
        r.addView(column(title, sub), new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView pill = pill(options[Math.max(0, Math.min(options.length - 1, current))], false);
        r.addView(pill, new LinearLayout.LayoutParams(-2, -2));
        final int[] idx = {Math.max(0, Math.min(options.length - 1, current))};
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            idx[0] = (idx[0] + 1) % options.length;
            cb.pick(idx[0]);
            if (redraw) render(); else pill.setText(options[idx[0]]);
        } });
        return r;
    }

    private View textRow(final String title, String sub, final String current, final TextPick cb) {
        final LinearLayout r = row();
        r.addView(column(title, sub), new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView pill = pill(current.length() > 0 ? current : "بدون", false);
        r.addView(pill, new LinearLayout.LayoutParams(-2, -2));
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            RenameDialog.show(SetupActivity.this, title, pill.getText().toString().equals("بدون") ? "" : pill.getText().toString(), "بدون", false, new RenameDialog.Callback() {
                @Override public void onName(String n) {
                    String s = n == null ? "" : n.trim();
                    cb.pick(s);
                    pill.setText(s.length() > 0 ? s : "بدون");
                }
            });
        } });
        return r;
    }

    private View permRow(final Perms.Item p) {
        LinearLayout r = row();
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(label(p.title, 17, Ds.TEXT, true));
        if (!p.ok) col.addView(label(p.why, 12.5f, Ds.TEXT2, false));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(pill(p.ok ? "تمام" : p.level == Perms.OPTIONAL ? "اختياري" : "فعّل", p.ok), new LinearLayout.LayoutParams(-2, -2));
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Perms.press(SetupActivity.this, p); } });
        return r;
    }

    @Override protected void onResume() {
        super.onResume();
        if (column != null && pages().get(at) == PERMS) render();           // back from a system screen: show what changed
    }

    /** The row of buttons at the bottom; returns the primary one. */
    private View buttons(String primary, String secondary) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.START);
        TextView p = Ds.button(this, primary, true, false);
        p.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { next(); } });
        row.addView(p, new LinearLayout.LayoutParams(px(190), -2));
        if (secondary != null) {
            TextView s = Ds.button(this, secondary, false, false);
            s.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { back(); } });
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(px(130), -2);
            sp.setMarginStart(px(10));
            row.addView(s, sp);
        }
        if (at == 0) {
            TextView skip = Ds.button(this, "تخطي الإعداد", false, false);
            skip.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finishSetup(); } });
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(px(160), -2);
            sp.setMarginStart(px(10));
            row.addView(skip, sp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = px(22);
        column.addView(row, lp);
        return p;
    }

    private void next() {
        if (at >= pages().size() - 1) { finishSetup(); return; }
        at++;
        render();
    }

    private void back() {
        if (at > 0) { at--; render(); }
    }

    private void finishSetup() {
        Setup.markDone(this);
        startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK) {
            if (at > 0) back(); else finishSetup();
            return true;
        }
        return super.onKeyDown(code, e);
    }
}
