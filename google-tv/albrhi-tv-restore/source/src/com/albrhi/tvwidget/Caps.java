package com.albrhi.tvwidget;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.util.DisplayMetrics;

/**
 * What this TV can do, found once and kept. The screens never probe the device themselves: they ask {@link Registry},
 * which asks this. {@link #lowEnd} is the performance profile: a small-memory TV gets lighter motion.
 */
final class Caps {
    final String maker, model, osVersion, platform;
    final int sdk, ramMb, widthPx, heightPx;
    final boolean cec, liveTv, leanback, airPlay, shortOfMemory, lowEnd, thirtyTwoBit;

    private static Caps cached;

    static synchronized Caps get(Context c) {
        if (cached == null) cached = new Caps(c.getApplicationContext());
        return cached;
    }

    private Caps(Context c) {
        PackageManager pm = c.getPackageManager();
        maker = android.os.Build.MANUFACTURER;
        model = android.os.Build.MODEL;
        osVersion = android.os.Build.VERSION.RELEASE;
        sdk = android.os.Build.VERSION.SDK_INT;
        platform = Platform.get().name();
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        ramMb = (int) (mi.totalMem / (1024 * 1024));
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        widthPx = dm.widthPixels;
        heightPx = dm.heightPixels;
        cec = pm.hasSystemFeature("android.hardware.hdmi.cec");
        liveTv = pm.hasSystemFeature(PackageManager.FEATURE_LIVE_TV);
        leanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK);
        boolean ap;
        try { pm.getPackageInfo(Platform.get().airPlayPackage(), 0); ap = true; } catch (Throwable t) { ap = false; }
        airPlay = ap;
        shortOfMemory = am.isLowRamDevice() || ramMb < 2048;
        thirtyTwoBit = android.os.Build.SUPPORTED_64_BIT_ABIS == null || android.os.Build.SUPPORTED_64_BIT_ABIS.length == 0;
        lowEnd = shortOfMemory || ramMb < 3072 && thirtyTwoBit;
    }

    /** A line for the setup screen: "TCL Smart TV Pro · Android 14 · 1920×1080 · 2.4 GB". */
    String summary() {
        return maker + " " + model + "  ·  Android " + osVersion + "  ·  " + widthPx + "×" + heightPx + "  ·  "
                + String.format(java.util.Locale.US, "%.1f", ramMb / 1024.0) + " GB";
    }

    /** Animation speed: a low-end TV gets shorter motion (less work per frame). */
    long ms(long normal) { return lowEnd ? Math.max(100, normal * 2 / 3) : normal; }
}
