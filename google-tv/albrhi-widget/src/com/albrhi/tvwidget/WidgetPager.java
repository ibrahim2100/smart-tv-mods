package com.albrhi.tvwidget;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import static com.albrhi.tvwidget.WidgetView.*;

/**
 * The home screen's widget band: pages you turn with Left and Right while it has focus (the next match, the HDMI devices,
 * the weather by the hour), with dots under it. Up and Down leave it for the top bar or the dock.
 */
final class WidgetPager extends LinearLayout {
    private static final int CARD = Ds.SURFACE, CARD_FOCUS = Ds.SURFACE2, HAIR = Ds.HAIR, MUTE = Ds.TEXT2, LABEL = Ds.TEXT, GREEN = Ds.ACCENT;

    interface Host { void openInputs(); }

    private final float dn;
    private final Host host;
    private final FrameLayout stage;
    private final LinearLayout dots;
    private final List<View> pages = new ArrayList<View>();
    private final List<View> targets = new ArrayList<View>();        // the focusable of each page
    private int page;
    private LinearLayout inputsCard, prayerCard;
    private final View matchPage;

    WidgetPager(Context c, View matchView, Host host) {
        super(c);
        this.host = host;
        this.matchPage = matchView;
        dn = c.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setClipChildren(false);
        stage = new FrameLayout(c);
        stage.setClipChildren(false);
        addView(stage, new LayoutParams(-1, Math.round(168 * dn)));
        dots = new LinearLayout(c);
        dots.setGravity(Gravity.CENTER);
        LayoutParams dl = new LayoutParams(-1, Math.round(14 * dn));
        dl.topMargin = Math.round(6 * dn);
        addView(dots, dl);

        if (matchView != null) {
            // the match card is wrapped, so only the pager decides whether this page is shown: the card keeps toggling its own
            // visibility (TopPills does it on every refresh) and that used to bring it back behind the other pages
            FrameLayout wrap = new FrameLayout(c);
            wrap.setClipChildren(false);
            wrap.addView(matchView, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
            stage.addView(wrap, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
            pages.add(wrap);
            targets.add(matchView);
        }
        inputsCard = card(c, true);
        stage.addView(inputsCard, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        pages.add(inputsCard);
        targets.add(inputsCard);
        if (Theme.prayer) {
            prayerCard = card(c, true);
            stage.addView(prayerCard, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
            pages.add(prayerCard);
            targets.add(prayerCard);
            prayerCard.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { QuickSettings.prayer(getContext(), null, null); } });
        }
        inputsCard.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { openDevice(); } });
        show(0, false);
        refresh();
    }

    boolean contains(View v) {
        while (v != null) { if (v == this) return true; v = v.getParent() instanceof View ? (View) v.getParent() : null; }
        return false;
    }

    /** Left / Right while a page has focus: turn the page. */
    boolean flip(int dir) {
        int n = page + dir;
        if (n < 0 || n >= pages.size()) return true;               // at an end: stay (the key is still ours)
        show(n, true);
        targets.get(n).requestFocus();
        return true;
    }

    private void show(int n, boolean animate) {
        page = n;
        for (int i = 0; i < pages.size(); i++) {
            View p = pages.get(i);
            if (i == n) {
                p.setVisibility(VISIBLE);
                if (animate) { p.setAlpha(0f); p.setTranslationX(24 * dn); p.animate().alpha(1f).translationX(0f).setDuration(220).start(); }
                else { p.setAlpha(1f); p.setTranslationX(0f); }
            } else p.setVisibility(GONE);
        }
        dots.removeAllViews();
        for (int i = 0; i < pages.size(); i++) {
            View d = new View(getContext());
            GradientDrawable g = new GradientDrawable();
            g.setColor(i == n ? Ds.TEXT : Ds.SURFACE3);
            g.setCornerRadius(4 * dn);
            d.setBackground(g);
            LayoutParams lp = new LayoutParams(Math.round((i == n ? 16 : 6) * dn), Math.round(6 * dn));
            lp.setMargins(Math.round(3 * dn), 0, Math.round(3 * dn), 0);
            dots.addView(d, lp);
        }
    }

    /** Redraws the devices and the weather (the match card keeps itself up to date). */
    void refresh() {
        Context c = getContext();
        fillInputs(c);
        if (prayerCard != null) fillPrayer(c);
    }

    // ---- inputs ------------------------------------------------------------------------------

    private void fillInputs(Context c) {
        inputsCard.removeAllViews();
        inputsCard.addView(Sheet.text(c, "المداخل", 13, MUTE, true));
        List<InputList.Entry> list = InputList.read(c);
        LinearLayout grid = new LinearLayout(c);
        grid.setOrientation(VERTICAL);
        LayoutParams gp = new LayoutParams(-1, -2);
        gp.topMargin = Math.round(8 * dn);
        inputsCard.addView(grid, gp);
        LinearLayout row = null;
        boolean offered = false;
        for (int i = 0; i < list.size() && i < 6; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(c);
                LayoutParams rp = new LayoutParams(-1, -2);
                if (i > 0) rp.topMargin = Math.round(6 * dn);
                grid.addView(row, rp);
            }
            InputList.Entry e = list.get(i);
            boolean first = e.state == 2 && e.device && !offered;
            if (first) offered = true;
            LayoutParams tp = new LayoutParams(0, -2, 1f);
            if (i % 3 != 2) tp.setMarginEnd(Math.round(6 * dn));
            row.addView(device(c, e, first), tp);
        }
        int shown = Math.min(list.size(), 6);
        if (row != null) for (int k = shown % 3 == 0 ? 3 : shown % 3; k < 3; k++) row.addView(new View(c), new LayoutParams(0, 1, 1f));      // keep the last row's tiles the same width
        if (list.isEmpty()) inputsCard.addView(Sheet.text(c, "لا توجد مداخل", 15, MUTE, false));
    }

    private View device(Context c, InputList.Entry e, boolean offer) {
        LinearLayout t = new LinearLayout(c);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(Math.round(6 * dn), Math.round(6 * dn), Math.round(6 * dn), Math.round(6 * dn));
        GradientDrawable g = new GradientDrawable();
        g.setColor(offer ? Ds.SURFACE2 : Ds.SURFACE);
        g.setCornerRadius(14 * dn);
        t.setBackground(g);
        FrameLayout disc = new FrameLayout(c);
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(e.state == 0 ? Ds.HAIR : e.color);
        disc.setBackground(dg);
        ImageView ic = new ImageView(c);
        ic.setImageResource(e.icon);
        Sheet.tint(ic, e.state == 2 ? Ds.ACCENT : e.state == 1 ? Ds.TEXT2 : Ds.TEXT3);
        disc.addView(ic, new FrameLayout.LayoutParams(Math.round(15 * dn), Math.round(15 * dn), Gravity.CENTER));
        t.addView(disc, new LayoutParams(Math.round(26 * dn), Math.round(26 * dn)));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(VERTICAL);
        TextView name = Sheet.text(c, e.label, 13, e.state == 0 ? Ds.TEXT2 : LABEL, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);
        TextView st = Sheet.text(c, e.airplay ? "من آيفون أو ماك" : e.state == 2 ? (offer ? "يعمل · OK" : "يعمل") : e.state == 1 ? "جاهز" : "لا إشارة", 10.5f, e.state == 2 ? GREEN : Ds.TEXT3, false);
        st.setSingleLine(true);
        col.addView(st);
        LayoutParams cp = new LayoutParams(0, -2, 1f);
        cp.setMarginStart(Math.round(6 * dn));
        t.addView(col, cp);
        return t;
    }

    /** OK on the devices page: switch to the device that is on; with none, show the list of inputs. */
    private void openDevice() {
        Context c = getContext();
        for (InputList.Entry e : InputList.read(c)) {
            if (e.state == 2 && e.device) {
                Lights.onInputOpened(c, e.label);
                StatusBar.switchTo(c, e.id);
                return;
            }
        }
        if (host != null) host.openInputs();
    }

    // ---- prayer times -------------------------------------------------------------------------

    /** The day's times in a row (five for Umm al-Qura, three for Jafari); the next one is lit, with how long is left. */
    private void fillPrayer(Context c) {
        prayerCard.removeAllViews();
        long now = System.currentTimeMillis();
        long[] t = Prayer.today(c, now);                       // Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha, Midnight
        long[] nx = Prayer.next(c, now);
        boolean jaf = PrayerTimes.isJafari(Theme.prayerMethod);
        String[] names = jaf ? new String[]{"الفجر", "الظهر والعصر", "المغرب والعشاء"} : PrayerTimes.NAMES;
        int[] at = jaf ? new int[]{0, 2, 4} : new int[]{0, 2, 3, 4, 5};
        int[] prayerOf = jaf ? new int[]{0, 1, 3} : new int[]{0, 1, 2, 3, 4};
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Sheet.text(c, "مواقيت الصلاة", 13, MUTE, true));
        TextView meth = Sheet.text(c, PrayerTimes.METHODS[Theme.prayerMethod], 12, Ds.TEXT3, false);
        LayoutParams mp = new LayoutParams(-2, -2);
        mp.setMarginStart(Math.round(10 * dn));
        head.addView(meth, mp);
        prayerCard.addView(head);

        LinearLayout row = new LinearLayout(c);
        LayoutParams rp = new LayoutParams(-1, -2);
        rp.topMargin = Math.round(8 * dn);
        prayerCard.addView(row, rp);
        for (int i = 0; i < names.length; i++) {
            boolean lit = prayerOf[i] == (int) nx[0];
            long time = lit ? nx[1] : t[at[i]];
            boolean past = !lit && time < now;
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(VERTICAL);
            cell.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable();
            g.setColor(lit ? Ds.SURFACE2 : Ds.SURFACE);
            g.setCornerRadius(14 * dn);
            cell.setBackground(g);
            cell.setAlpha(past ? 0.5f : 1f);
            cell.setPadding(Math.round(4 * dn), Math.round(8 * dn), Math.round(4 * dn), Math.round(8 * dn));
            TextView nm = Sheet.text(c, names[i], 12, lit ? Ds.ACCENT : MUTE, true);
            nm.setGravity(Gravity.CENTER);
            nm.setTextAlignment(TEXT_ALIGNMENT_CENTER);
            nm.setSingleLine(true);
            cell.addView(nm);
            TextView tm = Sheet.text(c, fmt(Theme.clock24 ? "HH:mm" : "h:mm", GREG, time), 19, Ds.TEXT, true);
            tm.setGravity(Gravity.CENTER);
            tm.setTextAlignment(TEXT_ALIGNMENT_CENTER);
            LayoutParams tp = new LayoutParams(-2, -2);
            tp.topMargin = Math.round(2 * dn);
            cell.addView(tm, tp);
            TextView sub = Sheet.text(c, lit ? Prayer.left(time - now) : Theme.clock24 ? " " : fmt("a", GREG, time), 11, lit ? Ds.ACCENT : Ds.TEXT3, false);
            sub.setGravity(Gravity.CENTER);
            sub.setTextAlignment(TEXT_ALIGNMENT_CENTER);
            sub.setSingleLine(true);
            cell.addView(sub);
            LayoutParams cp = new LayoutParams(0, -2, 1f);
            if (i < names.length - 1) cp.setMarginEnd(Math.round(5 * dn));
            row.addView(cell, cp);
        }
    }

    private LinearLayout card(Context c, boolean focusable) {
        final LinearLayout t = new LinearLayout(c);
        t.setOrientation(VERTICAL);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(Math.round(16 * dn), Math.round(12 * dn), Math.round(16 * dn), Math.round(12 * dn));
        t.setBackground(null);
        if (focusable) {
            t.setFocusable(true);
            t.setClickable(true);
            t.setOnFocusChangeListener(new OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean f) {
                    t.setBackground(f ? box(Ds.SURFACE, Ds.TEXT, 2) : null);
                    t.animate().scaleX(f ? 1.02f : 1f).scaleY(f ? 1.02f : 1f).setDuration(Ds.MS).start();
                }
            });
        }
        return t;
    }

    private GradientDrawable box(int color, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(18 * dn);
        g.setStroke(Math.max(1, Math.round(strokeDp * dn)), stroke);
        return g;
    }
}
