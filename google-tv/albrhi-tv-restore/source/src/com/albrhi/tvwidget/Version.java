package com.albrhi.tvwidget;

/** A semantic version ("1.4.2" or "1.5.0-beta.1"). Pure Java, so it is unit-tested on a computer. */
final class Version implements Comparable<Version> {
    final int major, minor, patch;
    /** Empty for a stable release; "beta.1" for a pre-release. */
    final String pre;

    private Version(int major, int minor, int patch, String pre) { this.major = major; this.minor = minor; this.patch = patch; this.pre = pre; }

    /** Accepts a leading "v"; returns null for anything that is not x.y.z[-pre]. */
    static Version parse(String s) {
        if (s == null) return null;
        s = s.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        String pre = "";
        int dash = s.indexOf('-');
        if (dash >= 0) { pre = s.substring(dash + 1); s = s.substring(0, dash); }
        String[] p = s.split("\\.");
        if (p.length != 3) return null;
        try {
            int a = Integer.parseInt(p[0]), b = Integer.parseInt(p[1]), c = Integer.parseInt(p[2]);
            if (a < 0 || b < 0 || c < 0 || b > 99 || c > 99) return null;
            return new Version(a, b, c, pre);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The Android versionCode: it grows with the version, so Android accepts the update. */
    int code() { return major * 10000 + minor * 100 + patch; }

    boolean prerelease() { return pre.length() > 0; }

    @Override public int compareTo(Version o) {
        if (major != o.major) return major < o.major ? -1 : 1;
        if (minor != o.minor) return minor < o.minor ? -1 : 1;
        if (patch != o.patch) return patch < o.patch ? -1 : 1;
        if (pre.equals(o.pre)) return 0;
        if (pre.length() == 0) return 1;           // 1.0.0 is newer than 1.0.0-beta.1
        if (o.pre.length() == 0) return -1;
        return pre.compareTo(o.pre);
    }

    @Override public String toString() { return major + "." + minor + "." + patch + (pre.length() > 0 ? "-" + pre : ""); }
}
