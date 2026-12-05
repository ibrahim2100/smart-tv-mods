package com.albrhi.tvwidget;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The first-run setup, four short steps: what this TV is, which services you want, how it should look, done.
 * Nothing is forced: every step can be skipped and the whole thing can be run again from Quick settings > Services.
 * Built for the remote: arrows move, OK toggles or presses, Back goes one step back.
 */
public class SetupActivity extends Activity {
    private static final int STEPS = 5;
    private float dn;
    private int step;
    private LinearLayout column;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dn = getResources().getDisplayMetrics().density;
        Theme.load(this);
        render();
    }

    private int px(float v) { return Math.round(v * dn); }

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
        outer.addView(column, new LinearLayout.LayoutParams(px(620), -2));
        sv.addView(outer, new ScrollView.LayoutParams(-1, -1));
        setContentView(sv);

        column.addView(label((step + 1) + " / " + STEPS, 13, Ds.TEXT3, false));
        View first;
        if (step == 0) first = stepDevice();
        else if (step == 1) first = stepPerms();
        else if (step == 2) first = stepServices();
        else if (step == 3) first = stepLook();
        else first = stepDone();
        if (first != null) first.requestFocus();
    }

    // ---- 1: the device --------------------------------------------------------------------------

    private View stepDevice() {
        Caps k = Caps.get(this);
        title("أهلاً بك في Albrhi Home");
        body("تعرّفنا على تلفزيونك، وسنعرض لك فقط ما يناسبه.");
        line("الجهاز", k.maker + " " + k.model);
        line("النظام", "Android " + k.osVersion + "  ·  " + k.platform);
        line("الشاشة", "\u2066" + k.widthPx + " × " + k.heightPx + "\u2069");
        line("الذاكرة", String.format(java.util.Locale.US, "%.1f", k.ramMb / 1024.0) + " GB" + (k.lowEnd ? "  ·  وضع أداء خفيف" : ""));
        line("الإمكانيات", (k.cec ? "HDMI-CEC  ·  " : "") + (k.liveTv ? "مدخلات HDMI  ·  " : "") + (k.airPlay ? "AirPlay  ·  " : "") + "ريموت وأسهم");
        return buttons("ابدأ", null, true);
    }

    // ---- 2: the permissions ---------------------------------------------------------------------

    private View stepPerms() {
        title("الصلاحيات");
        body("هذه ما يحتاجه التطبيق ليعمل كاملًا. اضغط على أي سطر ناقص لتفعيله، وتقدر تتخطى وترجع لها من الإعدادات السريعة ← الصلاحيات.");
        View first = null;
        for (final Perms.Item p : Perms.list(this)) {
            View r = permRow(p);
            column.addView(r, rowParams());
            if (first == null || (!p.ok && first.getTag() == null)) { first = r; }
            if (!p.ok) r.setTag("missing");
        }
        buttons("التالي", "رجوع", false);
        return first;
    }

    private View permRow(final Perms.Item p) {
        final LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setClickable(true);
        r.setPadding(px(16), px(10), px(16), px(10));
        final android.graphics.drawable.GradientDrawable idle = Ds.fill(dn, Ds.SURFACE, 14);
        final android.graphics.drawable.GradientDrawable focus = Ds.fill(dn, Ds.SURFACE2, 14, Ds.TEXT, 2);
        r.setBackground(idle);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(label(p.title, 17, Ds.TEXT, true));
        if (!p.ok) col.addView(label(p.why, 12.5f, Ds.TEXT2, false));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView pill = label(p.ok ? "تمام" : p.level == Perms.OPTIONAL ? "اختياري" : "فعّل", 13, p.ok ? Ds.INK : Ds.TEXT2, true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(px(14), px(5), px(14), px(5));
        pill.setBackground(Ds.fill(dn, p.ok ? Ds.ACCENT : Ds.SURFACE3, 14));
        r.addView(pill, new LinearLayout.LayoutParams(-2, -2));
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Perms.press(SetupActivity.this, p); } });
        r.setOnFocusChangeListener(new View.OnFocusChangeListener() { public void onFocusChange(View v, boolean f) { r.setBackground(f ? focus : idle); } });
        return r;
    }

    @Override protected void onResume() {
        super.onResume();
        if (column != null && step == 1) render();           // back from a system screen: show what changed
    }

    // ---- 3: the services ------------------------------------------------------------------------

    private View stepServices() {
        title("الخدمات");
        body("فعّل ما تحتاجه فقط. ما يحتاج ربطًا (مثل الإضاءة والمكيف) تربطه لاحقًا من الإعدادات السريعة ← الخدمات، ولن يظهر شيء فارغ في الصفحة الرئيسية.");
        View first = null;
        for (final Module m : Registry.offered(this)) {
            View r = toggleRow(m.title, m.about + (Registry.state(this, m) == ServiceState.UNLINKED ? "  ·  تحتاج ربطًا لاحقًا" : ""), m.enabled(this), new Toggle() { public void set(boolean on) { m.setEnabled(SetupActivity.this, on); } });
            column.addView(r, rowParams());
            if (first == null) first = r;
        }
        buttons("التالي", "رجوع", false);
        return first;
    }

    // ---- 3: the look ----------------------------------------------------------------------------

    private View stepLook() {
        title("المظهر");
        body("يمكنك تغيير هذا لاحقًا من الإعدادات السريعة ← المظهر.");
        View a = toggleRow("التصميم الجديد (Poster)", "داكن هادئ بتمييز واحد", Theme.calm, new Toggle() { public void set(boolean on) { Theme.set(SetupActivity.this, "calm", on); } });
        column.addView(a, rowParams());
        column.addView(toggleRow("الدوك الذكي", "أكثر خمسة تطبيقات تفتحها تصعد للرصيف", Theme.smartDock, new Toggle() { public void set(boolean on) { Theme.set(SetupActivity.this, "smartdock", on); } }), rowParams());
        column.addView(toggleRow("الوقت بنظام 24 ساعة", null, Theme.clock24, new Toggle() { public void set(boolean on) { Theme.set(SetupActivity.this, "clock24", on); } }), rowParams());
        column.addView(toggleRow("التاريخ الهجري", null, Theme.hijri, new Toggle() { public void set(boolean on) { Theme.set(SetupActivity.this, "hijri", on); } }), rowParams());
        buttons("التالي", "رجوع", false);
        return a;
    }

    // ---- 4: done --------------------------------------------------------------------------------

    private View stepDone() {
        title("جاهز");
        int on = 0;
        for (Module m : Registry.offered(this)) if (Registry.state(this, m) == ServiceState.READY) on++;
        body(on == 0 ? "الواجهة الأساسية جاهزة. تقدر تضيف خدمات أي وقت من الإعدادات السريعة ← الخدمات."
                : on + " خدمة جاهزة. وتقدر تضيف أو تعطّل أي خدمة من الإعدادات السريعة ← الخدمات.");
        return buttons("افتح الرئيسية", "رجوع", true);
    }

    // ---- pieces ---------------------------------------------------------------------------------

    private interface Toggle { void set(boolean on); }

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

    private View toggleRow(String title, String sub, boolean on, final Toggle cb) {
        final LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setClickable(true);
        r.setPadding(px(16), px(10), px(16), px(10));
        final android.graphics.drawable.GradientDrawable idle = Ds.fill(dn, Ds.SURFACE, 14);
        final android.graphics.drawable.GradientDrawable focus = Ds.fill(dn, Ds.SURFACE2, 14, Ds.TEXT, 2);
        r.setBackground(idle);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(label(title, 17, Ds.TEXT, true));
        if (sub != null) col.addView(label(sub, 12.5f, Ds.TEXT2, false));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView pill = label("", 13, Ds.INK, true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(px(14), px(5), px(14), px(5));
        r.addView(pill, new LinearLayout.LayoutParams(-2, -2));
        final boolean[] state = {on};
        final Runnable paint = new Runnable() { public void run() {
            pill.setText(state[0] ? "مفعّل" : "معطّل");
            pill.setTextColor(state[0] ? Ds.INK : Ds.TEXT2);
            pill.setBackground(Ds.fill(dn, state[0] ? Ds.ACCENT : Ds.SURFACE3, 14));
        } };
        paint.run();
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { state[0] = !state[0]; cb.set(state[0]); paint.run(); } });
        r.setOnFocusChangeListener(new View.OnFocusChangeListener() { public void onFocusChange(View v, boolean f) { r.setBackground(f ? focus : idle); } });
        return r;
    }

    /** The row of buttons at the bottom; returns the primary one. */
    private View buttons(String primary, String secondary, boolean last) {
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
        if (step == 0) {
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
        if (step >= STEPS - 1) { finishSetup(); return; }
        step++;
        render();
    }

    private void back() {
        if (step > 0) { step--; render(); }
    }

    private void finishSetup() {
        Setup.markDone(this);
        startActivity(new android.content.Intent(this, HomeActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK) {
            if (step > 0) back(); else finishSetup();
            return true;
        }
        return super.onKeyDown(code, e);
    }
}
