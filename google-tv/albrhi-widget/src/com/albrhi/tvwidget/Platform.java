package com.albrhi.tvwidget;

import android.content.ComponentName;
import android.view.KeyEvent;

/**
 * Everything that differs between TV makers lives here, so the rest of the app never asks "which brand is this?".
 * The base class is a plain Android TV / Google TV; a brand overrides only what it does differently. A new platform
 * (another Android TV brand now, Tizen or webOS one day) is a new subclass, with no change to the Core or the screens.
 */
class Platform {
    private static Platform current;

    static synchronized Platform get() {
        if (current == null) {
            String m = android.os.Build.MANUFACTURER == null ? "" : android.os.Build.MANUFACTURER;
            current = "TCL".equalsIgnoreCase(m) ? new Tcl() : new Platform();
        }
        return current;
    }

    String name() { return "Android TV"; }

    /** The maker's own apps get a row of their own: its title and the package prefix, or null when the brand adds none. */
    String vendorTitle() { return null; }
    String vendorPrefix() { return null; }

    /** The TV's Live TV app, which switches to an HDMI input; null falls back to a plain VIEW intent. */
    ComponentName liveTv() { return new ComponentName("com.mediatek.wwtv.tvcenter", "com.mediatek.wwtv.tvcenter.nav.TurnkeyUiMainActivity"); }

    /** The AirPlay receiver (MediaTek reference software, used by several brands): package, screen, and where its settings broadcast goes. */
    String airPlayPackage() { return "com.mediatek.AirplayAPK"; }
    String airPlayActivity() { return "com.mediatek.activity.TVActivity"; }
    String airPlaySettingsPackage() { return "com.tcl.airplay2"; }

    /** Remotes send the gear button as KEYCODE_SETTINGS, or (some Haier remotes) KEYCODE_NOTIFICATION. */
    boolean isSettingsKey(int k) { return k == KeyEvent.KEYCODE_SETTINGS || k == KeyEvent.KEYCODE_NOTIFICATION; }

    static final class Tcl extends Platform {
        @Override String name() { return "TCL Google TV"; }
        @Override String vendorTitle() { return "TCL"; }
        @Override String vendorPrefix() { return "com.tcl."; }
    }
}
