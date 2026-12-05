package com.albrhi.tvwidget;

/**
 * Where a service (lights, AC, prayer…) stands. The four facts are kept apart, so "this TV cannot do it" is never
 * confused with "you turned it off" or "it is not linked yet".
 */
enum ServiceState {
    /** The device cannot do it (missing hardware or app). Never shown. */
    UNSUPPORTED,
    /** The device can, but it needs linking or setup. Offered in Services, never on the home screen. */
    UNLINKED,
    /** Linked and working. */
    READY,
    /** The user turned it off. Kept (its link stays), hidden everywhere. */
    DISABLED,
    /** Linked, but it cannot be reached right now: shown with a calm status, never an empty section. */
    DEGRADED;

    static ServiceState derive(boolean supported, boolean linked, boolean enabled, boolean healthy) {
        if (!supported) return UNSUPPORTED;
        if (!enabled) return DISABLED;
        if (!linked) return UNLINKED;
        return healthy ? READY : DEGRADED;
    }

    /** Should its section appear on the home screen and in the menus? Only a working (or briefly unreachable) enabled service. */
    boolean onHome() { return this == READY || this == DEGRADED; }
}
