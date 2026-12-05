package com.albrhi.tvwidget;

/** The decisions of the updater that need no Android: they are unit-tested on a computer. */
final class UpdateLogic {
    private UpdateLogic() { }

    enum Verdict { NEWER, UP_TO_DATE, NEEDS_NEWER_ANDROID }

    /**
     * @param installedCode the versionCode now installed
     * @param offeredCode   the versionCode of the release
     * @param minSdk        the lowest Android API the release runs on
     * @param deviceSdk     this device's API level
     */
    static Verdict verdict(int installedCode, int offeredCode, int minSdk, int deviceSdk) {
        if (offeredCode <= installedCode) return Verdict.UP_TO_DATE;
        if (minSdk > deviceSdk) return Verdict.NEEDS_NEWER_ANDROID;
        return Verdict.NEWER;
    }

    /** Stable channel takes only stable releases; beta takes both (a newer stable beats an older beta by version order). */
    static boolean channelAccepts(String channel, boolean prerelease) { return !prerelease || "beta".equals(channel); }

    /** Release tags of this app look like "tv-v1.2.3" (the repository also holds other projects). */
    static final String TAG_PREFIX = "tv-v";

    static Version versionOfTag(String tag) { return tag != null && tag.startsWith(TAG_PREFIX) ? Version.parse(tag.substring(TAG_PREFIX.length())) : null; }

    static boolean isSha256(String s) { return s != null && s.matches("[0-9a-fA-F]{64}"); }

    /** Only the project's own GitHub release downloads are accepted as an update source. */
    static boolean trustedUrl(String url) {
        return url != null && url.startsWith("https://github.com/ibrahim2100/smart-tv-mods/releases/download/");
    }
}
