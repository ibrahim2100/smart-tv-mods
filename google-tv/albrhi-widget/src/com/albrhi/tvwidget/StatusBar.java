package com.albrhi.tvwidget;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import static com.albrhi.tvwidget.WidgetView.*;

/** Row above the app grid: "My apps" title, HDMI inputs (one press to switch) and the internet status. */
final class StatusBar extends LinearLayout {
    private static final int GOOD = 0xFF34C759, WARN = 0xFFFFB020, BAD = 0xFFFF453A;
    private static final String TV_APP = "com.mediatek.wwtv.tvcenter";
    private static final String TV_ACTIVITY = "com.mediatek.wwtv.tvcenter.nav.TurnkeyUiMainActivity";

    private final float dn;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final TvInputManager tim;
    private final ConnectivityManager cm;
    private final WifiManager wm;
    private LinearLayout hdmiBox;
    private LinearLayout netPill;
    private Bars bars;
    private TextView netTitle, netSub, healthText;
    private View healthFrame;
    private volatile int pingMs = -2;      // -2 unknown yet, -1 failed
    private volatile int measuredMbps;     // a cable shows no link speed, so we time a small download now and then
    private boolean measuring;
    private boolean pinging;

    /** The lights chip follows the switches: re-read every 15 s while the home screen shows (see Lights.refreshSmart). */
    private final Runnable lightsTick = new Runnable() {
        public void run() {
            Lights.refreshSmart(getContext(), new Lights.Done() { public void onDone(String error) { refreshInputs(); } });
            h.postDelayed(this, 15000);
        }
    };
    private final Runnable tick = new Runnable() {
        public void run() {
            if (top) { refreshHealth(); refreshNet(); }
            h.postDelayed(this, 10000);
        }
    };
    private final Runnable pingTick = new Runnable() {
        public void run() { ping(); h.postDelayed(this, 30000); }
    };
    private final Runnable speedTick = new Runnable() {
        public void run() { measureSpeed(); h.postDelayed(this, 15 * 60 * 1000L); }
    };
    private final TvInputManager.TvInputCallback inputCb = new TvInputManager.TvInputCallback() {
        @Override public void onInputStateChanged(String id, int state) { refreshInputs(); }
        @Override public void onInputAdded(String id) { refreshInputs(); }
        @Override public void onInputRemoved(String id) { refreshInputs(); }
        @Override public void onInputUpdated(String id) { refreshInputs(); }
    };

    private final boolean top;      // true: warning + settings button; false: HDMI inputs + network

    StatusBar(Context c, boolean top) {
        super(c);
        this.top = top;
        dn = c.getResources().getDisplayMetrics().density;
        tim = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
        cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        build();
    }

    void start() {
        if (!top) {
            try { if (tim != null) tim.registerCallback(inputCb, h); } catch (Throwable ignored) { }
            refreshInputs();
            h.removeCallbacks(lightsTick);
            h.post(lightsTick);
        }
        h.removeCallbacks(tick);
        h.removeCallbacks(pingTick);
        tick.run();
        if (top) { pingTick.run(); h.removeCallbacks(speedTick); h.postDelayed(speedTick, 4000); }
    }

    void stop() {
        h.removeCallbacks(lightsTick);
        h.removeCallbacks(tick);
        h.removeCallbacks(pingTick);
        h.removeCallbacks(speedTick);
        if (!top) { try { if (tim != null) tim.unregisterCallback(inputCb); } catch (Throwable ignored) { } }
    }

    private int px(float dp) { return Math.round(dp * dn); }

    private TextView tv(float sp, int color, boolean bold) {
        TextView t = new TextView(getContext());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Fonts.bold);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(r));
        return g;
    }

    private void build() {
        setOrientation(HORIZONTAL);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setGravity(Gravity.CENTER_VERTICAL);
        setClipChildren(false);
        setClipToPadding(false);
        if (top) buildTop(); else buildBottom();
    }

    private void buildTop() {
        // low memory / storage warning (only visible when something is wrong)
        LinearLayout hp0 = new LinearLayout(getContext());
        hp0.setGravity(Gravity.CENTER_VERTICAL);
        hp0.setBackground(round(0x33FFB020, 22));
        hp0.setPadding(px(13), px(8), px(15), px(8));
        View hdot = new View(getContext());
        GradientDrawable hd = new GradientDrawable();
        hd.setShape(GradientDrawable.OVAL);
        hd.setColor(WARN);
        hdot.setBackground(hd);
        hp0.addView(hdot, new LinearLayout.LayoutParams(px(8), px(8)));
        healthText = tv(13.5f, WARN, true);
        LinearLayout.LayoutParams htp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        htp.setMarginStart(px(7));
        hp0.addView(healthText, htp);
        healthFrame = focusable(hp0, 22, new Runnable() { public void run() { QuickSettings.cleanMemory(getContext()); } });
        healthFrame.setVisibility(GONE);
        LinearLayout.LayoutParams hfl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        hfl.setMarginStart(px(12));
        addView(healthFrame, hfl);

        // internet status, next to the settings button
        netPill = new LinearLayout(getContext());
        netPill.setGravity(Gravity.CENTER_VERTICAL);
        netPill.setBackground(Theme.calm ? pillBg() : round(Theme.black ? 0x99161616 : 0x990E1530, 20));
        netPill.setPadding(px(12), px(6), px(14), px(6));
        bars = new Bars(getContext());
        netPill.addView(bars, new LinearLayout.LayoutParams(px(20), px(16)));
        LinearLayout txt = new LinearLayout(getContext());
        txt.setOrientation(VERTICAL);
        netTitle = tv(14, WHITE, true);
        netSub = tv(12.5f, MUTED, false);
        txt.addView(netTitle, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        txt.addView(netSub, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        tp.setMarginStart(px(10));
        if (Theme.calm) netSub.setVisibility(GONE);              // the poster's top bar keeps one quiet word
        netPill.addView(txt, tp);
        LinearLayout.LayoutParams npl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        npl.setMarginStart(px(12));
        addView(focusable(netPill, 20, new Runnable() { public void run() { openSettings(Settings.ACTION_WIFI_SETTINGS); } }), npl);

        // quick settings: a round button
        FrameLayout gear = new FrameLayout(getContext());
        GradientDrawable gb = new GradientDrawable();
        gb.setShape(GradientDrawable.OVAL);
        gb.setColor(Theme.calm ? 0xFF0C101B : Theme.black ? 0xB3161616 : 0xB30E1530);
        gb.setStroke(Math.max(1, px(1)), Theme.calm ? 0xFF1A2133 : 0x33FFFFFF);
        gear.setBackground(gb);
        ImageView gi = new ImageView(getContext());
        gi.setImageResource(R.drawable.ic_gear);
        gi.setColorFilter(WHITE, PorterDuff.Mode.SRC_IN);
        gi.setPadding(px(12), px(12), px(12), px(12));
        gear.addView(gi, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(px(48), px(48));
        gl.setMarginStart(px(12));
        gl.setMarginEnd(px(6));            // room for the focus ring and the zoom, so the edge never clips it
        gearView = focusable(gear, 24, new Runnable() { public void run() { quickSettings(); } });
        addView(gearView, gl);
    }

    private void buildBottom() {
        TextView title = tv(15, MUTED, true);
        title.setText("المداخل");
        if (Theme.calm) title.setVisibility(GONE);              // the calm style drops the captions
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        tl.setMarginEnd(px(14));
        addView(title, tl);

        hdmiBox = new LinearLayout(getContext());
        hdmiBox.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        hdmiBox.setClipChildren(false);
        hdmiBox.setGravity(Gravity.CENTER_VERTICAL);
        addView(hdmiBox, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        if (!Theme.calm) addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1f));      // the spring: not in the poster's top bar
    }

    /** Wraps a pill so the remote can focus it (white ring + slight zoom) and press OK. */
    private FrameLayout focusable(View content, final Runnable click) { return focusable(content, 10, click); }

    private FrameLayout focusable(View content, float radius, final Runnable click) {
        final FrameLayout f = new FrameLayout(getContext());
        f.setFocusable(true);
        f.setClickable(true);
        f.addView(content);
        final GradientDrawable ring = new GradientDrawable();
        ring.setColor(0);
        ring.setCornerRadius(px(radius));
        ring.setStroke(px(2), 0xFFFFFFFF);
        ring.setAlpha(0);
        f.setForeground(new android.graphics.drawable.InsetDrawable(ring, Math.round(3 * getResources().getDisplayMetrics().density)));
        f.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                f.animate().scaleX(has ? 1.05f : 1f).scaleY(has ? 1.05f : 1f).setDuration(120).start();
                ring.setAlpha(has ? 255 : 0);
            }
        });
        f.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { click.run(); } });
        return f;
    }

    private void openSettings(String action) {
        try {
            getContext().startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) { }
    }

    private Runnable open(final String action) {
        return new Runnable() { public void run() { openSettings(action); } };
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }

    private void openGoogleTvPage() {
        try {
            getContext().startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:com.google.android.apps.tv.launcherx")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) { openSettings(Settings.ACTION_SETTINGS); }
    }

    private View gearView;
    private void quickSettings() { QuickSettings.show(getContext(), gearView, null); }

    // ---- HDMI -------------------------------------------------------------------------------

    private SharedPreferences names() { return getContext().getSharedPreferences("hdmi", Context.MODE_PRIVATE); }

    private boolean allInputs;          // the poster's lower page lists every input; its top bar only the connected ones

    private boolean lightsOnly;         // the poster's right-hand cluster shows only the lights chip: the inputs live in the top-centre bar

    void setLightsOnly(boolean v) { lightsOnly = v; }

    /** The poster's top-centre bar: every input as one segmented pill ("Home" is the lit segment). */
    void setAllInputs(boolean all) {
        allInputs = all;
        if (all && Theme.calm) {
            setBackground(pillBg());
            setPadding(px(4), px(4), px(4), px(4));
        }
    }

    private GradientDrawable pillBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF0C101B);
        g.setCornerRadius(px(26));
        g.setStroke(Math.max(1, px(1)), 0xFF1A2133);
        return g;
    }

    private void refreshInputs() {
        hdmiBox.removeAllViews();
        if (tim == null) return;
        List<TvInputInfo> ports = new ArrayList<TvInputInfo>();
        java.util.Map<String, String> cecByPort = new java.util.HashMap<String, String>();   // port input id -> device name
        try {
            for (TvInputInfo i : tim.getTvInputList()) {
                if (i.getType() != TvInputInfo.TYPE_HDMI) continue;
                String parent = i.getParentId();
                if (parent == null) ports.add(i);
                else {                                   // a device that answered over HDMI-CEC
                    CharSequence l = i.loadLabel(getContext());
                    if (l != null && l.length() > 0) cecByPort.put(parent, l.toString());
                }
            }
        } catch (Throwable t) { return; }
        Collections.sort(ports, new Comparator<TvInputInfo>() {
            public int compare(TvInputInfo a, TvInputInfo b) { return a.getId().compareTo(b.getId()); }
        });
        int n = 0;
        if (Theme.calm && allInputs) {                           // the lit segment: you are on the home screen; then "Today"
            TextView home = tv(13, 0xFF07090F, true);
            home.setText("الرئيسية");
            home.setPadding(px(11), px(7), px(11), px(7));
            home.setBackground(round(0xFFEEF1F8, 22));
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            hl.rightMargin = px(2);
            hdmiBox.addView(home, hl);
        }
        for (TvInputInfo i : ports) {
            n++;
            if (lightsOnly) continue;
            int state = TvInputManager.INPUT_STATE_DISCONNECTED;
            try { state = tim.getInputState(i.getId()); } catch (Throwable ignored) { }
            String cec = cecByPort.get(i.getId());
            if (cec != null) state = TvInputManager.INPUT_STATE_CONNECTED;
            if (Theme.calm && !allInputs) continue;
            hdmiBox.addView(chip(i, n, state, cec));
        }
        if (Theme.calm && allInputs && airPlayInstalled(getContext())) {          // the Apple AirPlay receiver is an input of its own on this TV
            TextView ap = tv(13, WHITE, true);
            ap.setText("AirPlay");
            ap.setPadding(px(9), px(7), px(9), px(7));
            View af = focusable(ap, 22, new Runnable() { public void run() { openAirPlay(getContext()); } });
            af.setOnLongClickListener(new View.OnLongClickListener() { @Override public boolean onLongClick(View v) { openAirPlaySettings(getContext()); return true; } });
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            al.leftMargin = px(1);
            al.rightMargin = px(1);
            hdmiBox.addView(af, al);
        }
        if (!allInputs && Lights.configured(getContext())) {
            hdmiBox.addView(lightsChip());
        }
    }

    /** Every HDMI input in a list (the poster style shows only the connected ones in its top bar). */
    void showInputs() {
        if (tim == null) return;
        final List<TvInputInfo> ports = new ArrayList<TvInputInfo>();
        final java.util.Map<String, String> cecByPort = new java.util.HashMap<String, String>();
        try {
            for (TvInputInfo i : tim.getTvInputList()) {
                if (i.getType() != TvInputInfo.TYPE_HDMI) continue;
                if (i.getParentId() == null) ports.add(i);
                else { CharSequence l = i.loadLabel(getContext()); if (l != null && l.length() > 0) cecByPort.put(i.getParentId(), l.toString()); }
            }
        } catch (Throwable t) { return; }
        Collections.sort(ports, new Comparator<TvInputInfo>() {
            public int compare(TvInputInfo a, TvInputInfo b) { return a.getId().compareTo(b.getId()); }
        });
        Panel.show(getContext(), "المداخل", "اضغط OK للتحويل", new Panel.Builder() { public java.util.List<Sheet.Item> items() {
            java.util.List<Sheet.Item> items = Sheet.list();
            int n = 0;
            for (final TvInputInfo i : ports) {
                n++;
                int state = TvInputManager.INPUT_STATE_DISCONNECTED;
                try { state = tim.getInputState(i.getId()); } catch (Throwable ignored) { }
                String cec = cecByPort.get(i.getId());
                if (cec != null) state = TvInputManager.INPUT_STATE_CONNECTED;
                final String lab = label(i, n, cec);
                items.add(Sheet.Item.of(lab, R.drawable.ic_tv, new Runnable() { public void run() {
                    Lights.onInputOpened(getContext(), lab);
                    switchTo(getContext(), i.getId());
                } }).value(state == TvInputManager.INPUT_STATE_CONNECTED ? "متصل" : "غير متصل"));
            }
            if (airPlayInstalled(getContext())) {
                items.add(Sheet.Item.of("AirPlay", R.drawable.ic_airplay, new Runnable() { public void run() { openAirPlay(getContext()); } })
                        .value("من آيفون أو ماك"));
                items.add(Sheet.Item.of("إعدادات AirPlay", R.drawable.ic_gear, new Runnable() { public void run() { openAirPlaySettings(getContext()); } })
                        .sub("اسم الجهاز والرمز السري"));
            }
            return items;
        } }, null, null);
    }

    /** A small chip next to the inputs: how many lights are on; OK opens the lights panel. */
    private View lightsChip() {
        int[] k = Lights.counts(getContext());
        final FrameLayout f = new FrameLayout(getContext());
        f.setFocusable(true);
        f.setClickable(true);
        f.setBackground(Theme.calm ? pillBg() : round(Theme.black ? 0xFF1A1A1A : 0xFF0F1730, 10));
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (Theme.calm) row.setPadding(px(14), px(9), px(16), px(9)); else row.setPadding(px(10), px(6), px(12), px(6));
        android.widget.ImageView ic = new android.widget.ImageView(getContext());
        ic.setImageResource(R.drawable.ic_bulb);
        ic.setColorFilter(k[0] > 0 ? GOLD : MUTED);
        row.addView(ic, new LinearLayout.LayoutParams(px(18), px(18)));
        TextView t = tv(14, k[0] > 0 ? WHITE : MUTED, true);
        t.setText(k[1] == 0 ? "الإضاءة" : Theme.calm ? k[0] + "/" + k[1] : "الإضاءة " + k[0] + "/" + k[1]);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.leftMargin = px(7);
        row.addView(t, lp);
        f.addView(row);
        final GradientDrawable ring = new GradientDrawable();
        ring.setColor(0);
        ring.setCornerRadius(px(Theme.calm ? 26 : 10));
        ring.setStroke(px(2), 0xFFFFFFFF);
        ring.setAlpha(0);
        f.setForeground(new android.graphics.drawable.InsetDrawable(ring, Math.round((Theme.calm ? 0 : 3) * getResources().getDisplayMetrics().density)));
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        fl.leftMargin = px(5);
        fl.rightMargin = px(5);
        f.setLayoutParams(fl);
        f.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                f.animate().scaleX(has ? (Theme.calm ? 1.04f : 1.1f) : 1f).scaleY(has ? (Theme.calm ? 1.04f : 1.1f) : 1f).setDuration(120).start();
                ring.setAlpha(has ? 255 : 0);
            }
        });
        f.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { QuickSettings.lights(getContext(), f, null); }
        });
        return f;
    }

    /** Turns what a device reports over CEC ("Playstation 5", "Denon AVR") into a short friendly name. */
    static String friendly(String raw) {
        String s = raw.toLowerCase(java.util.Locale.ROOT);
        if (s.contains("playstation") || s.contains("ps5") || s.contains("ps4") || s.contains("sony interactive")) return s.contains("4") ? "PS4" : "PS5";
        if (s.contains("xbox")) return "Xbox";
        if (s.contains("apple")) return "Apple TV";
        if (s.contains("fire") || s.contains("amazon")) return "Fire TV";
        if (s.contains("chromecast") || s.contains("google tv")) return "Chromecast";
        if (s.contains("nintendo") || s.contains("switch")) return "Switch";
        if (s.contains("denon") || s.contains("yamaha") || s.contains("onkyo") || s.contains("marantz") || s.contains("pioneer")
                || s.contains("avr") || s.contains("receiver") || s.contains("soundbar") || s.contains("sound bar")) return "ريسيفر";
        return raw;
    }

    private String label(TvInputInfo i, int n, String cec) {
        String saved = names().getString(i.getId(), null);
        if (saved != null && saved.length() > 0) return saved;           // you named it
        if (cec != null) return friendly(cec);                           // the device told us what it is
        return "HDMI " + n;
    }

    private View lastHdmiChip;

    private void renameMenu(final TvInputInfo info, final int n) {
        final String[] presets = {"PS5", "PS4", "Xbox", "ريسيفر", "Apple TV", "Fire TV", "Chromecast", "Switch", "لابتوب", "كاميرا"};
        java.util.List<Sheet.Item> items = Sheet.list();
        for (final String name : presets) {
            items.add(Sheet.Item.of(name, R.drawable.ic_tv, new Runnable() { public void run() { saveName(info.getId(), name); } }));
        }
        items.add(Sheet.Item.of("الاسم الافتراضي", R.drawable.ic_refresh, new Runnable() { public void run() { saveName(info.getId(), null); } })
                .sub("HDMI " + n));
        Dropdown.show(getContext(), lastHdmiChip, "سمّ هذا المدخل", "HDMI " + n, items, null, 340, null);
    }

    private void saveName(String id, String name) {
        SharedPreferences.Editor e = names().edit();
        if (name == null) e.remove(id); else e.putString(id, name);
        e.apply();
        LayoutBackup.export(getContext());
        refreshInputs();
    }

    private View chip(final TvInputInfo info, final int n, int state, String cec) {
        final String cecName = cec;
        final FrameLayout f = new FrameLayout(getContext());
        f.setFocusable(true);
        f.setClickable(true);
        f.setBackground(Theme.calm ? null : round(Theme.black ? 0xFF1A1A1A : 0xFF0F1730, 10));
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (Theme.calm) row.setPadding(px(9), px(7), px(9), px(7)); else row.setPadding(px(10), px(6), px(12), px(6));
        View dot = new View(getContext());
        int color = state == TvInputManager.INPUT_STATE_CONNECTED ? GOOD
                : state == TvInputManager.INPUT_STATE_CONNECTED_STANDBY ? WARN : 0x55FFFFFF;
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        dot.setBackground(g);
        if (state == TvInputManager.INPUT_STATE_CONNECTED) row.addView(dot, new LinearLayout.LayoutParams(px(8), px(8)));
        TextView t = tv(Theme.calm ? 13 : 14, state == TvInputManager.INPUT_STATE_DISCONNECTED ? MUTED : WHITE, true);
        t.setText(label(info, n, cec));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.leftMargin = state == TvInputManager.INPUT_STATE_CONNECTED ? px(7) : 0;
        row.addView(t, lp);
        f.addView(row);
        final GradientDrawable ring = new GradientDrawable();   // drawn over the chip, so it never changes its size
        ring.setColor(0);
        ring.setCornerRadius(px(Theme.calm ? 22 : 10));
        ring.setStroke(px(2), 0xFFFFFFFF);
        ring.setAlpha(0);
        f.setForeground(new android.graphics.drawable.InsetDrawable(ring, Math.round((Theme.calm ? 0 : 3) * getResources().getDisplayMetrics().density)));
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        fl.leftMargin = px(Theme.calm ? 1 : 5);
        fl.rightMargin = px(Theme.calm ? 1 : 5);
        f.setLayoutParams(fl);
        f.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                f.animate().scaleX(has ? (Theme.calm ? 1.04f : 1.1f) : 1f).scaleY(has ? (Theme.calm ? 1.04f : 1.1f) : 1f).setDuration(120).start();
                ring.setAlpha(has ? 255 : 0);
            }
        });
        f.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Lights.onInputOpened(getContext(), label(info, n, cecName));     // e.g. the PS5 lights scene
                switchTo(getContext(), info.getId());
            }
        });
        f.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { lastHdmiChip = v; renameMenu(info, n); return true; }
        });
        return f;
    }

    private void refreshHealth() {
        Health.Info i = Health.read(getContext());
        if (i.warning == null) { healthFrame.setVisibility(GONE); return; }
        healthText.setText(i.warning);
        healthFrame.setVisibility(VISIBLE);
    }

    static final String AIRPLAY_PKG = "com.mediatek.AirplayAPK", AIRPLAY_ACTIVITY = "com.mediatek.activity.TVActivity";

    static boolean airPlayInstalled(Context c) {
        try { c.getPackageManager().getPackageInfo(AIRPLAY_PKG, 0); return true; } catch (Throwable t) { return false; }
    }

    /** Opens the TV's Apple AirPlay receiver (the screen an iPhone or Mac sends to). */
    static void openAirPlay(Context c) {
        try {
            c.startActivity(new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(AIRPLAY_PKG, AIRPLAY_ACTIVITY)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            Notice.toast(c, "تعذّر فتح AirPlay على هذا التلفزيون");
        }
    }

    /**
     * The TV's own "AirPlay and HomeKit settings" (name, password / code, and the rest). Settings > Device preferences sends
     * exactly this broadcast to the AirPlay service when you open that entry, so we send the same one.
     */
    static void openAirPlaySettings(Context c) {
        try {
            c.sendBroadcast(new Intent("Show.Settings.AirplayAPK").setPackage("com.tcl.airplay2").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            Notice.toast(c, "تعذّر فتح إعدادات AirPlay");
        }
    }

    static void switchTo(Context c, String inputId) {
        Intent i = new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(inputId))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(new Intent(i).setComponent(new ComponentName(TV_APP, TV_ACTIVITY)));   // this TV's Live TV app
        } catch (Throwable t) {
            try { c.startActivity(i); } catch (Throwable ignored) { }
        }
    }

    // ---- network ----------------------------------------------------------------------------

    private void refreshNet() {
        boolean connected = false, internet = false, wifi = false, eth = false;
        String name = null;
        int level = 0, mbps = 0;
        try {
            Network n = cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            if (nc != null) {
                connected = true;
                internet = nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                wifi = nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                eth = nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
            }
            if (wifi && wm != null) {
                WifiInfo wi = wm.getConnectionInfo();
                String s = wi.getSSID();
                if (s != null && !s.contains("unknown ssid")) name = s.replace("\"", "");
                mbps = wi.getLinkSpeed();                       // read first: nothing below may stop it
                int rssi = wi.getRssi();                        // WifiManager.calculateSignalLevel throws on some TVs, so the bars are worked out here
                level = rssi >= 0 || rssi <= -127 ? 0 : rssi >= -55 ? 4 : rssi >= -65 ? 3 : rssi >= -75 ? 2 : rssi >= -85 ? 1 : 0;
            }
            if (eth && mbps <= 0) mbps = ethernetMbps();
            if (eth && mbps <= 0) mbps = measuredMbps;
        } catch (Throwable ignored) { }

        int color;
        String title, sub;
        if (!connected) {
            color = BAD;
            title = "غير متصل";
            sub = "لا يوجد اتصال بالشبكة";
            level = 0;
        } else {
            title = eth ? "إيثرنت" : (name != null ? "Wi-Fi · " + name : "Wi-Fi");
            StringBuilder sb = new StringBuilder();
            if (internet) color = GOOD; else { sb.append("بدون إنترنت"); color = WARN; }
            if (mbps > 0) sb.append(sb.length() > 0 ? " · " : "").append("\u2066").append(mbps).append(" Mbps\u2069");
            if (internet && pingMs >= 0) sb.append(sb.length() > 0 ? " · " : "").append("\u2066").append(pingMs).append(" ms\u2069");
            if (sb.length() == 0) sb.append("متصل");
            sub = sb.toString();
            if (eth) level = 4;
        }
        netTitle.setText(title);
        netSub.setText(sub);
        netSub.setTextColor(color);
        bars.set(level, color);
    }

    /** The cable's negotiated speed (100 or 1000 Mbps), or 0 if the TV does not say. */
    private static int ethernetMbps() {
        for (String f : new String[]{"/sys/class/net/eth0/speed", "/sys/class/net/eth1/speed"}) {
            try {
                java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f));
                try {
                    int v = Integer.parseInt(r.readLine().trim());
                    if (v > 0) return v;
                } finally { r.close(); }
            } catch (Throwable ignored) { }
        }
        return 0;
    }

    /** Downloads about 3 MB once and works out the speed in Mbps (only used on a cable, where the system gives no link speed). */
    private void measureSpeed() {
        if (measuring) return;
        measuring = true;
        new Thread(new Runnable() {
            public void run() {
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://speed.cloudflare.com/__down?bytes=3000000").openConnection();
                    c.setConnectTimeout(5000);
                    c.setReadTimeout(8000);
                    java.io.InputStream in = c.getInputStream();
                    byte[] b = new byte[32768];
                    int n = in.read(b);
                    long t0 = System.nanoTime(), total = 0;
                    while (n > 0) { total += n; n = in.read(b); }
                    in.close();
                    c.disconnect();
                    double sec = (System.nanoTime() - t0) / 1e9;
                    if (total > 500000 && sec > 0.05) {
                        measuredMbps = (int) Math.round(total * 8 / sec / 1e6);
                        h.post(new Runnable() { public void run() { refreshNet(); } });
                    }
                } catch (Throwable ignored) {
                } finally {
                    measuring = false;
                }
            }
        }, "speed").start();
    }

    private void ping() {
        if (pinging) return;
        pinging = true;
        new Thread(new Runnable() {
            public void run() {
                int ms = -1;
                String[] hosts = {"1.1.1.1", "8.8.8.8"};
                for (int k = 0; k < hosts.length && ms < 0; k++) {
                    Socket s = new Socket();
                    try {
                        long t0 = System.nanoTime();
                        s.connect(new InetSocketAddress(hosts[k], 443), 2500);
                        ms = (int) ((System.nanoTime() - t0) / 1000000L);
                    } catch (Throwable ignored) {
                    } finally {
                        try { s.close(); } catch (Throwable ignored) { }
                    }
                }
                pingMs = ms;
                pinging = false;
                h.post(new Runnable() { public void run() { refreshNet(); } });
            }
        }).start();
    }

    /** Four rising bars, like a phone's signal indicator. */
    private static final class Bars extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int level, color = WHITE;

        Bars(Context c) { super(c); }

        void set(int level, int color) { this.level = level; this.color = color; invalidate(); }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), hh = getHeight(), bw = w / 7f;
            for (int i = 0; i < 4; i++) {
                float bh = hh * (0.35f + 0.65f * i / 3f);
                float x = i * bw * 1.75f;
                p.setColor(i < level ? color : 0x33FFFFFF);
                cv.drawRoundRect(new RectF(x, hh - bh, x + bw, hh), bw / 2, bw / 2, p);
            }
        }
    }
}
