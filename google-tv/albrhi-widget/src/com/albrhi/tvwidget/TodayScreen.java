package com.albrhi.tvwidget;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import static com.albrhi.tvwidget.WidgetView.*;

/**
 * "Today": one calm page with the day's prayer times, the weather, the next match and the lights.
 * Opened from the "اليوم" segment in the home screen's top bar; Back returns.
 */
final class TodayScreen {
    private TodayScreen() { }

    private static final int CARD = 0xFF0C101B, CARD_FOCUS = 0xFF141A2A, HAIR = 0xFF1A2133, LABEL = 0xFFE8ECF5, MUTE = 0xFF7F8AA3, BLUE = 0xFF8AA4FF, AMBER = 0xFFFFC857;

    static void show(final Context c) {
        final float dn = c.getResources().getDisplayMetrics().density;
        final int screenW = c.getResources().getDisplayMetrics().widthPixels;
        final Dialog d = new Dialog(c, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        final FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(0xFF07090F);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        col.setPadding(Safe.h(c), Safe.v(c) + Math.round(14 * dn), Safe.h(c), Safe.v(c));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        long now = System.currentTimeMillis();

        // header: the title and the two dates on the left, the clock on the right
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(c);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(Sheet.text(c, "اليوم", 34, 0xFFFFFFFF, true));
        TextView dates = Sheet.text(c, fmt("EEEE d MMMM", GREG, now) + "   ·   " + fmt("d MMMM y", HIJRI, now) + " هـ", 17, 0xFFB4BED6, false);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.topMargin = Math.round(2 * dn);
        left.addView(dates, dl);
        head.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView clock = Sheet.text(c, fmt(Theme.timePattern(), GREG, now) + (Theme.clock24 ? "" : " " + fmt("a", GREG, now)), 40, 0xFFEEF1F8, false);
        clock.setTypeface(Fonts.medium);
        head.addView(clock);
        col.addView(head, new LinearLayout.LayoutParams(-1, -2));

        final int gap = Math.round(14 * dn);
        final int cw = screenW - 2 * Safe.h(c);

        // prayer times
        col.addView(prayerHeader(c, dn, d));
        if (Theme.prayer) {
            long[] tm = Prayer.today(c, now);                              // Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha, Midnight
            long[] nx = Prayer.next(c, now);
            final boolean jaf = PrayerTimes.isJafari(Theme.prayerMethod);
            // the cards: five prayers with the sunrise (Umm al-Qura), or the three times of the Jafari prayer
            String[] names = jaf ? new String[]{"الفجر", "الظهر والعصر", "المغرب والعشاء"} : PrayerTimes.DAY_NAMES;
            int[] at = jaf ? new int[]{0, 2, 4} : new int[]{0, 1, 2, 3, 4, 5};
            int[] prayerOf = jaf ? new int[]{0, 1, 3} : new int[]{0, -1, 1, 2, 3, 4};      // which prayer index each card holds
            int lit = -1;
            for (int i = 0; i < names.length; i++) if (prayerOf[i] == (int) nx[0]) lit = i;
            LinearLayout row = new LinearLayout(c);
            row.setClipChildren(false);
            int n = names.length;
            int tw = (cw - (n - 1) * gap) / n;
            for (int i = 0; i < n; i++) {
                boolean next = i == lit;
                long time = next ? nx[1] : tm[at[i]];
                boolean past = !next && time < now;
                LinearLayout card = new LinearLayout(c);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER);
                card.setBackground(box(dn, next ? 0xFFEEF1F8 : CARD, 22, next ? 0 : HAIR, 1));
                card.setAlpha(past ? 0.45f : 1f);
                TextView nm = Sheet.text(c, names[i], 16, next ? 0xFF3A4358 : MUTE, true);
                nm.setGravity(Gravity.CENTER);
                nm.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                card.addView(nm);
                TextView tx = Sheet.text(c, fmt(Theme.clock24 ? "HH:mm" : "h:mm", GREG, time), 28, next ? 0xFF07090F : 0xFFFFFFFF, true);
                tx.setGravity(Gravity.CENTER);
                tx.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
                tl.topMargin = Math.round(3 * dn);
                card.addView(tx, tl);
                String subText = next ? Prayer.left(time - now) : jaf && i == 0 ? "الشروق " + fmt(Theme.clock24 ? "HH:mm" : "h:mm a", GREG, tm[1]) : (Theme.clock24 ? " " : fmt("a", GREG, time));
                TextView sub = Sheet.text(c, subText, 13, next ? 0xFF3A4358 : MUTE, false);
                sub.setGravity(Gravity.CENTER);
                sub.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
                sl.topMargin = Math.round(2 * dn);
                card.addView(sub, sl);
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(tw, Math.round(92 * dn));
                if (i < n - 1) cl.setMarginEnd(gap);
                row.addView(card, cl);
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = Math.round(8 * dn);
            col.addView(row, rl);
            TextView mid = Sheet.text(c, "منتصف الليل الشرعي  " + fmt(Theme.clock24 ? "HH:mm" : "h:mm a", GREG, tm[6]), 14, MUTE, false);
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2);
            ml.topMargin = Math.round(8 * dn);
            col.addView(mid, ml);
        } else {
            TextView off = Sheet.text(c, "مواقيت الصلاة متوقفة. فعّلها من الإعدادات السريعة ← الصلاة.", 16, MUTE, false);
            LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-2, -2);
            ol.topMargin = Math.round(10 * dn);
            col.addView(off, ol);
        }

        // three cards: weather, the next match, the lights
        col.addView(sectionLabel(c, dn, "البيت والمباراة"));
        LinearLayout cards = new LinearLayout(c);
        cards.setClipChildren(false);
        int w3 = (cw - 2 * gap) / 3;
        View first = null;

        // weather
        LinearLayout wc = card(c, dn, false, null);
        String wt = Weather.text;
        if (Theme.weather && wt != null) {
            String[] p = wt.split("\\s+");
            String icon = p.length > 0 ? p[0] : "", temp = p.length > 1 ? p[1] : "";
            StringBuilder desc = new StringBuilder();
            for (int i = 2; i < p.length; i++) desc.append(i > 2 ? " " : "").append(p[i]);
            LinearLayout line = new LinearLayout(c);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(Sheet.text(c, icon, 38, 0xFFFFFFFF, false));
            TextView tt = Sheet.text(c, temp, 44, 0xFFFFFFFF, true);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
            tp.setMarginStart(Math.round(12 * dn));
            line.addView(tt, tp);
            wc.addView(line);
            TextView ds = Sheet.text(c, desc.toString(), 16, 0xFFB4BED6, false);
            LinearLayout.LayoutParams dsl = new LinearLayout.LayoutParams(-2, -2);
            dsl.topMargin = Math.round(4 * dn);
            wc.addView(ds, dsl);
        } else {
            wc.addView(Sheet.text(c, Theme.weather ? "جاري تحميل الطقس…" : "الطقس متوقف", 16, MUTE, false));
        }
        cards.addView(wc, new LinearLayout.LayoutParams(w3, Math.round(132 * dn)));

        // next match
        LinearLayout mc = card(c, dn, true, new Runnable() { public void run() { MatchesPanel.show(c, null); } });
        mc.setGravity(Gravity.CENTER_VERTICAL);
        List<Fixtures.Match> up = Fixtures.upcoming;
        if (Theme.sports && !up.isEmpty()) {
            Fixtures.Match m = up.get(0);
            mc.addView(Sheet.text(c, Fixtures.ar(m.league) + (m.postponed ? "" : "  ·  " + dayLabel(m.start)), 14, MUTE, false));
            TextView tm = Sheet.text(c, Fixtures.ar(m.home) + "  ×  " + Fixtures.ar(m.away), 20, 0xFFFFFFFF, true);
            tm.setMaxLines(2);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.topMargin = Math.round(8 * dn);
            mc.addView(tm, tl);
            long left2 = m.start - now;
            TextView tc = Sheet.text(c, m.postponed ? "مؤجلة" : fmt(Theme.clock24 ? "HH:mm" : "h:mm a", GREG, m.start) + "  ·  " + (left2 <= 0 ? "جارية الآن" : TopPills.countdownText(left2)), 15, AMBER, false);
            LinearLayout.LayoutParams cl2 = new LinearLayout.LayoutParams(-2, -2);
            cl2.topMargin = Math.round(8 * dn);
            mc.addView(tc, cl2);
        } else {
            mc.addView(Sheet.text(c, Theme.sports ? "جاري تحميل المباراة…" : "المباريات متوقفة", 16, MUTE, false));
        }
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(w3, Math.round(132 * dn));
        mp.setMargins(gap, 0, gap, 0);
        cards.addView(mc, mp);
        first = mc;

        // lights
        LinearLayout lc = card(c, dn, Lights.configured(c), new Runnable() { public void run() { QuickSettings.lights(c, null, null); } });
        lc.setGravity(Gravity.CENTER_VERTICAL);
        if (Lights.configured(c)) {
            int[] k = Lights.counts(c);
            LinearLayout line = new LinearLayout(c);
            line.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.ImageView ic = new android.widget.ImageView(c);
            ic.setImageResource(R.drawable.ic_bulb);
            Sheet.tint(ic, k[0] > 0 ? AMBER : MUTE);
            line.addView(ic, new LinearLayout.LayoutParams(Math.round(40 * dn), Math.round(40 * dn)));
            TextView n = Sheet.text(c, k[0] + " / " + k[1], 40, 0xFFFFFFFF, true);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2);
            np.setMarginStart(Math.round(12 * dn));
            line.addView(n, np);
            lc.addView(line);
            TextView ls = Sheet.text(c, k[0] == 0 ? "كل الإضاءة مطفأة" : "إضاءة شغّالة الآن · اضغط OK للتحكم", 15, k[0] > 0 ? 0xFFE6C77A : MUTE, false);
            LinearLayout.LayoutParams lsl = new LinearLayout.LayoutParams(-2, -2);
            lsl.topMargin = Math.round(6 * dn);
            lc.addView(ls, lsl);
        } else {
            lc.addView(Sheet.text(c, "الإضاءة غير مربوطة", 16, MUTE, false));
        }
        cards.addView(lc, new LinearLayout.LayoutParams(w3, Math.round(132 * dn)));
        LinearLayout.LayoutParams cardsLp = new LinearLayout.LayoutParams(-1, -2);
        cardsLp.topMargin = Math.round(8 * dn);
        col.addView(cards, cardsLp);


        d.setContentView(root);
        Window win = d.getWindow();
        if (win != null) win.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        d.show();
        root.setAlpha(0f);
        root.setTranslationY(40 * dn);
        root.animate().alpha(1f).translationY(0f).setDuration(320).setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0.9f, 0.25f, 1f)).start();
        if (first != null) first.requestFocus();
    }

    /** "Prayer times · method" with a button that switches the method right here. */
    private static View prayerHeader(final Context c, final float dn, final Dialog d) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = Sheet.text(c, "مواقيت الصلاة", 14, MUTE, true);
        row.addView(l);
        if (Theme.prayer) {
            final TextView pill = Sheet.text(c, "الطريقة: " + PrayerTimes.METHODS[Theme.prayerMethod] + "  ‹", 13, LABEL, true);
            pill.setPadding(Math.round(14 * dn), Math.round(6 * dn), Math.round(14 * dn), Math.round(6 * dn));
            pill.setBackground(box(dn, 0xFF10141F, 18, HAIR, 1));
            pill.setFocusable(true);
            pill.setClickable(true);
            pill.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean f) {
                    pill.setBackground(f ? box(dn, 0xFFEEF1F8, 18, 0, 0) : box(dn, 0xFF10141F, 18, HAIR, 1));
                    pill.setTextColor(f ? 0xFF07090F : LABEL);
                }
            });
            pill.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Theme.set(c, "prayerMethod", (Theme.prayerMethod + 1) % PrayerTimes.METHODS.length);
                    Prayer.schedule(c);
                    d.dismiss();
                    show(c);
                }
            });
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-2, -2);
            pl.setMarginStart(Math.round(14 * dn));
            row.addView(pill, pl);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Math.round(20 * dn);
        row.setLayoutParams(lp);
        return row;
    }

    private static TextView sectionLabel(Context c, float dn, String s) {
        TextView t = Sheet.text(c, s, 14, MUTE, true);
        t.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).topMargin = Math.round(20 * dn);
        return t;
    }

    private static GradientDrawable box(float dn, int color, float radiusDp, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * dn);
        if (stroke != 0) g.setStroke(Math.max(1, Math.round(strokeDp * dn)), stroke);
        return g;
    }

    /** A deep-glass card; when it takes OK it shows the white ring on focus like every tile on the home screen. */
    private static LinearLayout card(Context c, final float dn, boolean focusable, final Runnable click) {
        final LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(Math.round(22 * dn), Math.round(16 * dn), Math.round(22 * dn), Math.round(16 * dn));
        t.setBackground(box(dn, CARD, 24, HAIR, 1));
        if (focusable) {
            t.setFocusable(true);
            t.setClickable(true);
            t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean f) {
                    t.setBackground(f ? box(dn, CARD_FOCUS, 24, 0xFFFFFFFF, 3) : box(dn, CARD, 24, HAIR, 1));
                    t.animate().scaleX(f ? 1.03f : 1f).scaleY(f ? 1.03f : 1f).setDuration(140).start();
                }
            });
            if (click != null) t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { click.run(); } });
        }
        return t;
    }

    private static String dayLabel(long start) {
        java.util.Calendar a = java.util.Calendar.getInstance(), b = java.util.Calendar.getInstance();
        b.setTimeInMillis(start);
        int diff = b.get(java.util.Calendar.DAY_OF_YEAR) - a.get(java.util.Calendar.DAY_OF_YEAR) + 365 * (b.get(java.util.Calendar.YEAR) - a.get(java.util.Calendar.YEAR));
        return diff == 0 ? "اليوم" : diff == 1 ? "غداً" : fmt("EEEE d MMMM", GREG, start);
    }
}
