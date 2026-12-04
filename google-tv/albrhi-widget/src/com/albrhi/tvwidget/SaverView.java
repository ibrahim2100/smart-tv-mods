package com.albrhi.tvwidget;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.os.Handler;
import android.os.Looper;

import java.util.Random;

import static com.albrhi.tvwidget.WidgetView.*;

/**
 * The screensaver. The poster style: an almost black screen with a big quiet clock, the date, the next prayer and the
 * weather, all dimmed so nothing burns in, drifting a little every minute. The older styles keep their ambient background
 * and big clock widget.
 */
final class SaverView extends FrameLayout {
    private final WidgetView widget;                 // null in the poster style
    private final LinearLayout calm;                 // null in the older styles
    private TextView time, ampm, date, prayer, extra;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private final float dn;
    private final Runnable drift = new Runnable() {
        public void run() {
            View v = calm != null ? calm : widget;
            v.animate().translationX((rnd.nextFloat() * 2 - 1) * 40 * dn)
                    .translationY((rnd.nextFloat() * 2 - 1) * 24 * dn).setDuration(6000).start();
            h.postDelayed(this, 60000);
        }
    };
    private final Runnable tick = new Runnable() {
        public void run() { refresh(); h.postDelayed(this, 10000); }
    };

    SaverView(Context c) {
        super(c);
        dn = c.getResources().getDisplayMetrics().density;
        if (Theme.calm) {
            setBackgroundColor(0xFF050609);
            widget = null;
            calm = new LinearLayout(c);
            calm.setOrientation(LinearLayout.VERTICAL);
            calm.setGravity(Gravity.CENTER_HORIZONTAL);
            calm.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            time = text(c, 170, 0xFFC9D0E2, false);
            time.setTypeface(Fonts.medium);
            time.setTextDirection(View.TEXT_DIRECTION_LTR);
            ampm = text(c, 54, 0xFF6F88DD, false);
            LinearLayout timeRow = new LinearLayout(c);
            timeRow.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            timeRow.addView(time);
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-2, -2);
            ap.setMarginStart(Math.round(14 * dn));
            ap.bottomMargin = Math.round(26 * dn);
            timeRow.addView(ampm, ap);
            date = text(c, 28, 0xFF8C96AE, false);
            prayer = text(c, 24, 0xFF6F88DD, false);
            extra = text(c, 20, 0xFF59627A, false);
            calm.addView(timeRow, new LinearLayout.LayoutParams(-2, -2));
            calm.addView(date, top(6));
            calm.addView(prayer, top(22));
            calm.addView(extra, top(8));
            refresh();                                   // fill the texts before the first measure, so the clock gets its full width
            addView(calm, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        } else {
            calm = null;
            setBackgroundColor(Theme.base);
            addView(new Ambient(c), new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            widget = new WidgetView(c, true);
            addView(widget, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        }
    }

    private TextView text(Context c, float sp, int color, boolean bold) {
        TextView t = Sheet.text(c, "", sp, color, bold);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);                          // one line each: the big clock must never wrap
        return t;
    }

    private LinearLayout.LayoutParams top(float dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Math.round(dp * dn);
        return lp;
    }

    private void refresh() {
        long now = System.currentTimeMillis();
        time.setText(fmt(Theme.timePattern(), GREG, now));
        ampm.setText(fmt("a", GREG, now));
        ampm.setVisibility(Theme.clock24 ? GONE : VISIBLE);
        date.setText(fmt("EEEE d MMMM", GREG, now) + (Theme.hijri ? "   ·   " + fmt("d MMMM y", HIJRI, now) + " هـ" : ""));
        if (Theme.prayer) {
            long[] n = Prayer.next(getContext(), now);
            prayer.setText(PrayerTimes.nameOf((int) n[0], Theme.prayerMethod) + " " + fmt(Theme.clock24 ? "HH:mm" : "h:mm a", GREG, n[1]) + " · " + Prayer.left(n[1] - now));
            prayer.setVisibility(VISIBLE);
        } else prayer.setVisibility(GONE);
        String w = Theme.weather ? Weather.text : null;
        if (w != null) {
            String[] p = w.split("\\s+");
            w = p.length >= 2 ? p[0] + " " + p[1] : w;
        }
        extra.setText(w == null ? "" : w);
        extra.setVisibility(w == null ? GONE : VISIBLE);
    }

    void start() {
        if (widget != null) widget.start();
        else { h.removeCallbacks(tick); tick.run(); }
        h.removeCallbacks(drift);
        h.postDelayed(drift, 60000);
    }

    void stop() {
        if (widget != null) widget.stop();
        h.removeCallbacks(tick);
        h.removeCallbacks(drift);
    }
}
