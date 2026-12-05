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

    /** The surface of every small dialog: one lifted fill, soft corners, no outline. */
    static GradientDrawable dialogBg(float dn) { return fill(dn, SURFACE, R_PANEL); }

    /** A dialog button: a lifted fill (the accent for the main action), and a soft ring with a small lift while focused. */
    static android.widget.TextView button(android.content.Context c, String s, final boolean primary, final boolean danger) {
        final float dn = c.getResources().getDisplayMetrics().density;
        final android.widget.TextView b = new android.widget.TextView(c);
        b.setText(s);
        b.setTextColor(primary ? INK : danger ? DANGER : TEXT);
        b.setTypeface(Fonts.medium);
        b.setTextSize(15);
        b.setGravity(android.view.Gravity.CENTER);
        b.setFocusable(true);
        b.setClickable(true);
        b.setPadding(Math.round(18 * dn), Math.round(12 * dn), Math.round(18 * dn), Math.round(12 * dn));
        final GradientDrawable idle = fill(dn, primary ? ACCENT : SURFACE2, 12);
        final GradientDrawable on = fill(dn, primary ? ACCENT : SURFACE2, 12, TEXT, 2);
        b.setBackground(idle);
        b.setOnFocusChangeListener(new android.view.View.OnFocusChangeListener() {
            public void onFocusChange(android.view.View v, boolean f) {
                // the lift must not be cut by the row or the box that holds the button
                for (android.view.ViewParent p = b.getParent(); p instanceof android.view.ViewGroup; p = p.getParent()) {
                    ((android.view.ViewGroup) p).setClipChildren(false);
                    ((android.view.ViewGroup) p).setClipToPadding(false);
                    if (p instanceof android.widget.LinearLayout && ((android.view.View) p).getBackground() != null) break;
                }
                b.setBackground(f ? on : idle);
                b.animate().scaleX(f ? 1.03f : 1f).scaleY(f ? 1.03f : 1f).setDuration(MS).start();
            }
        });
        return b;
    }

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
