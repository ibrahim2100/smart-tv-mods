package com.albrhi.tvwidget;

import android.graphics.drawable.GradientDrawable;

/**
 * The launcher's design system, in one place: a warm charcoal ground, two lifted surfaces, warm off-white text, and one
 * restrained accent (a soft champagne) that only marks what is on, next, or chosen. Soft corners, hairlines only where a
 * surface needs one, a small focus lift (no bounce). Every screen draws from these values so they read as one product.
 */
final class Ds {
    private Ds() { }

    // ---- ground and surfaces (each step is only a little lighter than the one below) ------------
    static final int BG = 0xFF131416;          // the ground of every screen
    static final int SURFACE = 0xFF1B1C1F;    // chips, tiles, panels
    static final int SURFACE2 = 0xFF242529;    // a focused or lifted surface
    static final int SURFACE3 = 0xFF2E2F34;    // the strongest fill: dots, disabled discs
    static final int HAIR = 0xFF2C2D31;        // the one hairline colour

    // ---- text ------------------------------------------------------------------------------------
    static final int TEXT = 0xFFEAE8E3;        // warm off-white, easy on the eye (never pure white)
    static final int TEXT2 = 0xFFA2A2A7;       // secondary
    static final int TEXT3 = 0xFF6F7075;       // tertiary, hints
    static final int ICON = 0xFFB5B5BA;        // line icons at rest
    static final int INK = 0xFF17181B;         // text on a light fill
    static final int INK2 = 0xFF5C5D62;        // secondary text on a light fill

    // ---- the single accent and the one warning colour ----------------------------------------
    static final int ACCENT = 0xFFD4B483;
    static final int DANGER = 0xFFD9675D;

    // ---- shape (dp) ------------------------------------------------------------------------------
    static final float R_TILE = 16, R_CARD = 16, R_PANEL = 20;

    // ---- motion ----------------------------------------------------------------------------------
    static final float ZOOM = 1.05f;           // a focused tile grows this much, nothing more
    static final int MS = 180;                 // every small transition

    static GradientDrawable fill(float dn, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * dn);
        return g;
    }

    static GradientDrawable fill(float dn, int color, float radiusDp, int stroke, float strokeDp) {
        GradientDrawable g = fill(dn, color, radiusDp);
        if (stroke != 0) g.setStroke(Math.max(1, Math.round(strokeDp * dn)), stroke);
        return g;
    }
}
