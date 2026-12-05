package com.albrhi.tvwidget;

import android.content.Context;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The HDMI ports with what is plugged in, for the home screen's inputs widget: a name, a colour, a glyph and a state. */
final class InputList {
    private InputList() { }

    static final class Entry {
        String id, label;
        int state;            // 0 = nothing, 1 = ready (standby), 2 = on
        boolean device;       // the device told the TV what it is (over HDMI-CEC)
        boolean airplay;      // not an HDMI port: the TV's Apple AirPlay receiver
        int color, icon;
    }

    static List<Entry> read(Context c) {
        List<Entry> out = new ArrayList<Entry>();
        TvInputManager tim = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim == null) return out;
        List<TvInputInfo> ports = new ArrayList<TvInputInfo>();
        Map<String, String> cec = new HashMap<String, String>();
        try {
            for (TvInputInfo i : tim.getTvInputList()) {
                if (i.getType() != TvInputInfo.TYPE_HDMI) continue;
                if (i.getParentId() == null) ports.add(i);
                else { CharSequence l = i.loadLabel(c); if (l != null && l.length() > 0) cec.put(i.getParentId(), l.toString()); }
            }
        } catch (Throwable t) { return out; }
        Collections.sort(ports, new Comparator<TvInputInfo>() { public int compare(TvInputInfo a, TvInputInfo b) { return a.getId().compareTo(b.getId()); } });
        android.content.SharedPreferences names = c.getSharedPreferences("hdmi", Context.MODE_PRIVATE);
        int n = 0;
        for (TvInputInfo i : ports) {
            n++;
            Entry e = new Entry();
            e.id = i.getId();
            String saved = names.getString(e.id, null);
            String dev = cec.get(e.id);
            e.device = dev != null;
            e.label = saved != null && saved.length() > 0 ? saved : dev != null ? StatusBar.friendly(dev) : "HDMI " + n;
            int st = TvInputManager.INPUT_STATE_DISCONNECTED;
            try { st = tim.getInputState(e.id); } catch (Throwable ignored) { }
            if (dev != null) st = TvInputManager.INPUT_STATE_CONNECTED;
            e.state = st == TvInputManager.INPUT_STATE_CONNECTED ? 2 : st == TvInputManager.INPUT_STATE_CONNECTED_STANDBY ? 1 : 0;
            style(e);
            out.add(e);
        }
        if (StatusBar.airPlayInstalled(c)) {
            Entry e = new Entry();
            e.id = "airplay";
            e.label = "AirPlay";
            e.state = 1;
            e.airplay = true;
            e.icon = R.drawable.ic_airplay;
            e.color = Ds.SURFACE3;
            out.add(e);
        }
        return out;
    }

    /** A colour and glyph from the name, so a console looks like itself. */
    private static void style(Entry e) {
        String s = e.label.toLowerCase(java.util.Locale.ROOT);
        e.icon = R.drawable.ic_plug;
        e.color = Ds.SURFACE3;
        if (s.contains("ps5") || s.contains("ps4") || s.contains("playstation")) { e.icon = R.drawable.ic_gamepad; e.color = Ds.SURFACE3; }
        else if (s.contains("xbox")) { e.icon = R.drawable.ic_gamepad; e.color = Ds.SURFACE3; }
        else if (s.contains("switch") || s.contains("nintendo")) { e.icon = R.drawable.ic_gamepad; e.color = Ds.SURFACE3; }
        else if (s.contains("apple")) { e.icon = R.drawable.ic_tv; e.color = Ds.SURFACE3; }
        else if (s.contains("fire")) { e.icon = R.drawable.ic_tv; e.color = Ds.SURFACE3; }
        else if (s.contains("chromecast")) { e.icon = R.drawable.ic_tv; e.color = Ds.SURFACE3; }
        else if (s.contains("ريسيفر") || s.contains("receiver")) { e.icon = R.drawable.ic_sound; e.color = Ds.SURFACE3; }
        else if (e.device) { e.icon = R.drawable.ic_tv; e.color = Ds.SURFACE3; }
    }
}
