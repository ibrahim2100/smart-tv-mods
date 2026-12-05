package com.albrhi.tvwidget;

/** The only shell commands the app ever sends to grant itself a permission: fixed text plus its own package name. Plain Java, so it is tested. */
final class GrantCommands {
    private GrantCommands() { }

    /** A package name that cannot smuggle anything into a shell line. */
    static boolean safePackage(String pkg) { return pkg != null && pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+"); }

    /** The command that grants one permission to this app, or null for an unknown id or an unsafe package. */
    static String command(String id, String pkg) {
        if (!safePackage(pkg) || id == null) return null;
        if (id.equals("overlay")) return "appops set " + pkg + " SYSTEM_ALERT_WINDOW allow";
        if (id.equals("install")) return "appops set " + pkg + " REQUEST_INSTALL_PACKAGES allow";
        if (id.equals("access")) return "pm grant " + pkg + " android.permission.WRITE_SECURE_SETTINGS";
        if (id.equals("alarm")) return "appops set " + pkg + " SCHEDULE_EXACT_ALARM allow";
        if (id.equals("usage")) return "appops set " + pkg + " GET_USAGE_STATS allow";
        if (id.equals("notify")) return "pm grant " + pkg + " android.permission.POST_NOTIFICATIONS";
        if (id.equals("location")) return "pm grant " + pkg + " android.permission.ACCESS_FINE_LOCATION";
        return null;
    }
}
