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
    private static final int CARD = 0xFF0C101B, CARD_FOCUS = 0xFF141A2A, HAIR = 0xFF1A2133, MUTE = 0xFF7F8AA3, LABEL = 0xFFE8ECF5, GREEN = 0xFF34C759;

    interface Host { void openInputs(); }

    private final float dn;
    private final Host host;
    private final FrameLayout stage;
    private final LinearLayout dots;
    private final List<View> pages = new ArrayList<View>();
    private final List<View> targets = new ArrayList<View>();        // the focusable of each page
    private int page;
    private LinearLayout inputsCard, weatherCard;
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

        if (matchView != null) { FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER); stage.addView(matchView, lp); pages.add(matchView); targets.add(matchView); }
        inputsCard = card(c, true);
        stage.addView(inputsCard, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        pages.add(inputsCard);
        targets.add(inputsCard);
        weatherCard = card(c, true);
        stage.addView(weatherCard, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        pages.add(weatherCard);
        targets.add(weatherCard);
        inputsCard.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { openDevice(); } });
        weatherCard.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { Weather.refresh(getContext()); } });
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
            g.setColor(i == n ? 0xFFEEF1F8 : 0xFF39435A);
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
        fillWeather(c);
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
        for (int i = 0; i < list.size() && i < 4; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(c);
                LayoutParams rp = new LayoutParams(-1, -2);
                if (i > 0) rp.topMargin = Math.round(6 * dn);
                grid.addView(row, rp);
            }
            InputList.Entry e = list.get(i);
            boolean first = e.state == 2 && e.device && !offered;
            if (first) offered = true;
            LayoutParams tp = new LayoutParams(0, -2, 1f);
            if (i % 2 == 0) tp.setMarginEnd(Math.round(6 * dn));
            row.addView(device(c, e, first), tp);
        }
        if (list.isEmpty()) inputsCard.addView(Sheet.text(c, "لا توجد مداخل", 15, MUTE, false));
    }

    private View device(Context c, InputList.Entry e, boolean offer) {
        LinearLayout t = new LinearLayout(c);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(Math.round(8 * dn), Math.round(6 * dn), Math.round(8 * dn), Math.round(6 * dn));
        GradientDrawable g = new GradientDrawable();
        g.setColor(offer ? 0xFF1B2540 : 0xFF0F1420);
        g.setCornerRadius(14 * dn);
        t.setBackground(g);
        FrameLayout disc = new FrameLayout(c);
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(e.state == 0 ? 0xFF1A2133 : e.color);
        disc.setBackground(dg);
        ImageView ic = new ImageView(c);
        ic.setImageResource(e.icon);
        Sheet.tint(ic, e.state == 0 ? 0xFF59627A : 0xFFFFFFFF);
        disc.addView(ic, new FrameLayout.LayoutParams(Math.round(17 * dn), Math.round(17 * dn), Gravity.CENTER));
        t.addView(disc, new LayoutParams(Math.round(30 * dn), Math.round(30 * dn)));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(VERTICAL);
        TextView name = Sheet.text(c, e.label, 14, e.state == 0 ? 0xFF8A94AB : LABEL, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);
        TextView st = Sheet.text(c, e.state == 2 ? (offer ? "يعمل · OK للتحويل" : "يعمل") : e.state == 1 ? "جاهز" : "لا إشارة", 11, e.state == 2 ? GREEN : 0xFF59627A, false);
        st.setSingleLine(true);
        col.addView(st);
        LayoutParams cp = new LayoutParams(0, -2, 1f);
        cp.setMarginStart(Math.round(8 * dn));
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

    // ---- weather ------------------------------------------------------------------------------

    private void fillWeather(Context c) {
        weatherCard.removeAllViews();
        String wt = Weather.text;
        if (!Theme.weather || wt == null) {
            weatherCard.addView(Sheet.text(c, Theme.weather ? "جاري تحميل الطقس…" : "الطقس متوقف", 15, MUTE, false));
            return;
        }
        String[] p = wt.split("\\s+");
        String icon = p.length > 0 ? p[0] : "", temp = p.length > 1 ? p[1] : "";
        String city = wt.contains("·") ? wt.substring(wt.lastIndexOf('·') + 1).trim() : "";
        StringBuilder desc = new StringBuilder();
        for (int i = 2; i < p.length && !"·".equals(p[i]); i++) desc.append(i > 2 ? " " : "").append(p[i]);

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Sheet.text(c, icon, 30, 0xFFFFFFFF, false));
        TextView tt = Sheet.text(c, temp, 34, 0xFFFFFFFF, true);
        LayoutParams tp = new LayoutParams(-2, -2);
        tp.setMarginStart(Math.round(10 * dn));
        top.addView(tt, tp);
        TextView cd = Sheet.text(c, desc + (city.length() > 0 ? " · " + city : ""), 14, 0xFFB4BED6, false);
        cd.setSingleLine(true);
        LayoutParams cp = new LayoutParams(-2, -2);
        cp.setMarginStart(Math.round(14 * dn));
        top.addView(cd, cp);
        weatherCard.addView(top);

        LinearLayout hrs = new LinearLayout(c);
        LayoutParams hp = new LayoutParams(-1, -2);
        hp.topMargin = Math.round(10 * dn);
        weatherCard.addView(hrs, hp);
        List<String[]> hs = Weather.hours;
        for (int i = 0; i < hs.size() && i < 5; i++) {
            String[] h = hs.get(i);
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView hl = Sheet.text(c, i == 0 ? "الآن" : fmtHour(h[0]), 12, MUTE, false);
            hl.setGravity(Gravity.CENTER);
            hl.setTextAlignment(TEXT_ALIGNMENT_CENTER);
            cell.addView(hl);
            TextView hi = Sheet.text(c, h[2], 18, 0xFFFFFFFF, false);
            hi.setGravity(Gravity.CENTER);
            hi.setTextAlignment(TEXT_ALIGNMENT_CENTER);
            cell.addView(hi);
            TextView ht = Sheet.text(c, h[1] + "°", 14, LABEL, true);
            ht.setGravity(Gravity.CENTER);
            ht.setTextAlignment(TEXT_ALIGNMENT_CENTER);
            cell.addView(ht);
            hrs.addView(cell, new LayoutParams(0, -2, 1f));
        }
    }

    private static String fmtHour(String hh) {
        try {
            int h = Integer.parseInt(hh);
            if (Theme.clock24) return hh;
            return (h % 12 == 0 ? 12 : h % 12) + (h < 12 ? "ص" : "م");
        } catch (Throwable t) { return hh; }
    }

    private LinearLayout card(Context c, boolean focusable) {
        final LinearLayout t = new LinearLayout(c);
        t.setOrientation(VERTICAL);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(Math.round(16 * dn), Math.round(12 * dn), Math.round(16 * dn), Math.round(12 * dn));
        t.setBackground(box(CARD, HAIR, 1));
        if (focusable) {
            t.setFocusable(true);
            t.setClickable(true);
            t.setOnFocusChangeListener(new OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean f) {
                    t.setBackground(f ? box(CARD_FOCUS, 0xFFFFFFFF, 3) : box(CARD, HAIR, 1));
                    t.animate().scaleX(f ? 1.02f : 1f).scaleY(f ? 1.02f : 1f).setDuration(140).start();
                }
            });
        }
        return t;
    }

    private GradientDrawable box(int color, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(22 * dn);
        g.setStroke(Math.max(1, Math.round(strokeDp * dn)), stroke);
        return g;
    }
}
