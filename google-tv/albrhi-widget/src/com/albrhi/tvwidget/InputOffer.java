package com.albrhi.tvwidget;

import android.content.Context;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A device on HDMI just switched on (the PS5, say): a small card offers to switch to it, and for 15 seconds a press of OK
 * does it. Any other key cancels the offer, so OK never does something you did not expect after that. Runs inside the
 * accessibility service, so it also works while another app is open.
 */
final class InputOffer {
    private InputOffer() { }

    private static final Map<String, Integer> last = new HashMap<String, Integer>();
    private static final Map<String, Long> cooldown = new HashMap<String, Long>();
    private static volatile long until;
    private static volatile String offerId, offerLabel;

    static boolean enabled(Context c) { return c.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("inputoffer", true); }

    static void start(final Context ctx) {
        final Context c = ctx.getApplicationContext();
        final TvInputManager tim = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim == null) return;
        try {
            for (TvInputInfo i : tim.getTvInputList()) last.put(i.getId(), tim.getInputState(i.getId()));
            tim.registerCallback(new TvInputManager.TvInputCallback() {
                @Override public void onInputStateChanged(String id, int state) {
                    try { changed(c, tim, id, state); } catch (Throwable ignored) { }
                }
            }, new Handler(Looper.getMainLooper()));
        } catch (Throwable ignored) { }
    }

    private static void changed(Context c, TvInputManager tim, String id, int state) {
        Integer prev = last.put(id, state);
        if (prev == null || state != TvInputManager.INPUT_STATE_CONNECTED || prev == TvInputManager.INPUT_STATE_CONNECTED) return;
        if (!enabled(c) || !Settings.canDrawOverlays(c)) return;
        TvInputInfo info = tim.getTvInputInfo(id);
        if (info == null || info.getType() != TvInputInfo.TYPE_HDMI) return;
        String port = info.getParentId() != null ? info.getParentId() : id;
        long now = System.currentTimeMillis();
        Long cd = cooldown.get(port);
        if (cd != null && now - cd < 60000) return;
        cooldown.put(port, now);
        String label = label(c, tim, port, info.getParentId() != null ? info.loadLabel(c) : null);
        offerId = port;
        offerLabel = label;
        until = now + 15000;
        Notice.showFor(c, Notice.DONE, R.drawable.ic_tv, 0xFF6EA8FF, "المداخل", label + " اشتغل", "اضغط OK للتحويل إليه", null, 15000);
    }

    /** The name shown for an input: the one you gave it, what the device calls itself over CEC, or "HDMI n". */
    private static String label(Context c, TvInputManager tim, String port, CharSequence cecLabel) {
        String saved = c.getSharedPreferences("hdmi", Context.MODE_PRIVATE).getString(port, null);
        if (saved != null && saved.length() > 0) return saved;
        if (cecLabel != null && cecLabel.length() > 0) return StatusBar.friendly(cecLabel.toString());
        List<TvInputInfo> ports = new ArrayList<TvInputInfo>();
        String cec = null;
        for (TvInputInfo i : tim.getTvInputList()) {
            if (i.getType() != TvInputInfo.TYPE_HDMI) continue;
            if (i.getParentId() == null) ports.add(i);
            else if (port.equals(i.getParentId())) { CharSequence l = i.loadLabel(c); if (l != null && l.length() > 0) cec = l.toString(); }
        }
        if (cec != null) return StatusBar.friendly(cec);
        Collections.sort(ports, new Comparator<TvInputInfo>() { public int compare(TvInputInfo a, TvInputInfo b) { return a.getId().compareTo(b.getId()); } });
        for (int n = 0; n < ports.size(); n++) if (ports.get(n).getId().equals(port)) return "HDMI " + (n + 1);
        return "HDMI";
    }

    /** Called for every key while the accessibility service runs; true = the key is ours. */
    static boolean onKey(Context c, KeyEvent e) {
        if (until == 0) return false;
        if (System.currentTimeMillis() > until) { until = 0; return false; }
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            if (e.getAction() == KeyEvent.ACTION_UP) {
                String id = offerId, label = offerLabel;
                until = 0;
                if (id != null) {
                    Lights.onInputOpened(c, label);                    // e.g. the PS5 lights scene
                    StatusBar.switchTo(c, id);
                }
            }
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) until = 0;          // any other key: the offer is off
        return false;
    }
}
