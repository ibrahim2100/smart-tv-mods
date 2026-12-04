package com.albrhi.tvwidget;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

import static com.albrhi.tvwidget.WidgetView.*;

/**
 * The poster style's panel: a sheet that rises from the bottom edge and speaks the same language as the home screen
 * (flat near-black, rounded tiles in equal columns, a white ring on the focused tile, white pill buttons).
 * Used instead of the side panel for every page that has tiles (quick settings, lights). Rows that are not tiles
 * become pills under their section title, so nothing needs a long scrolling list.
 */
final class DockPanel {
    private DockPanel() { }

    static final int SHEET = 0xFF0C101B, TILE = 0xFF151B2B, TILE_FOCUS = 0xFF1F263A, TILE_ON = 0xFF2E2713, TILE_ON_FOCUS = 0xFF3B3217;
    static final int AMBER = 0xFFFFC857, ICON = 0xFFC3CCE2, LABEL = 0xFFE8ECF5, MUTE = 0xFF7F8AA3, GREEN = 0xFF34C759;

    /** True when the page has at least one tile (a page of plain rows keeps the side panel). */
    static boolean wants(Panel.Builder b) {
        for (Sheet.Item it : b.items()) if (it.tile) return true;
        return false;
    }

    static void show(final Context c, String title, String subtitle, final Panel.Builder builder, View footer, final Runnable onClose) {
        final float dn = c.getResources().getDisplayMetrics().density;
        final DisplayMetrics dm = c.getResources().getDisplayMetrics();
        final Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final int padH = Safe.h(c);
        final int cw = dm.widthPixels - 2 * padH;
        final int gap = Math.round(14 * dn);
        final int cols = 6;
        final int tw = (cw - (cols - 1) * gap) / cols;
        final int th = Math.round(84 * dn);
        final int maxList = Math.round(dm.heightPixels * 0.64f);

        final LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        panel.setClipToPadding(false);
        panel.setClipChildren(false);
        panel.setPadding(padH, Math.round(26 * dn), padH, Safe.v(c) + Math.round(10 * dn));
        GradientDrawable pb = new GradientDrawable();
        pb.setColor(SHEET);
        float r = 34 * dn;
        pb.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        pb.setStroke(Math.max(1, Math.round(dn)), 0x1AFFFFFF);
        panel.setBackground(pb);

        // header: the title on the left, the back pill on the right
        final LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tcol = new LinearLayout(c);
        tcol.setOrientation(LinearLayout.VERTICAL);
        TextView t = Sheet.text(c, title, 28, 0xFFFFFFFF, true);
        t.setSingleLine(true);
        tcol.addView(t);
        if (subtitle != null && subtitle.length() > 0) {
            TextView st = Sheet.text(c, subtitle, 14, MUTE, false);
            st.setSingleLine(true);
            st.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
            sp.topMargin = Math.round(2 * dn);
            tcol.addView(st, sp);
        }
        head.addView(tcol, new LinearLayout.LayoutParams(0, -2, 1f));
        final FrameLayout backSlot = new FrameLayout(c);
        head.addView(backSlot, new LinearLayout.LayoutParams(-2, -2));
        panel.addView(head, new LinearLayout.LayoutParams(-1, -2));

        final LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setClipChildren(false);
        sv.setPadding(Math.round(14 * dn), Math.round(8 * dn), Math.round(14 * dn), Math.round(10 * dn));       // room for the focus ring and its scale
        sv.addView(list);
        LinearLayout.LayoutParams lp0 = new LinearLayout.LayoutParams(-1, -2);
        lp0.topMargin = Math.round(8 * dn);
        lp0.setMargins(-Math.round(14 * dn), Math.round(6 * dn), -Math.round(14 * dn), 0);
        panel.addView(new Sheet.Capped(c, sv, maxList), lp0);
        if (footer != null) {
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
            fp.topMargin = Math.round(14 * dn);
            panel.addView(footer, fp);
        }

        final Runnable[] render = new Runnable[1];
        final View[] initial = new View[1];
        final int[] focusAt = {-1};
        render[0] = new Runnable() {
            public void run() {
                list.removeAllViews();
                backSlot.removeAllViews();
                final List<Sheet.Item> all = builder.items();
                LinearLayout gridRow = null;
                FlowGrid flow = null;
                int inRow = 0, n = 0;
                View focusView = null, firstTile = null, firstAny = null;
                for (final Sheet.Item it : all) {
                    if (it.tile) {
                        flow = null;
                        if (gridRow == null || inRow == cols) {
                            gridRow = new LinearLayout(c);
                            gridRow.setOrientation(LinearLayout.HORIZONTAL);
                            gridRow.setClipChildren(false);
                            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, -2);
                            gp.topMargin = list.getChildCount() == 0 ? 0 : Math.round(14 * dn);
                            list.addView(gridRow, gp);
                            inRow = 0;
                        }
                        View tv = tile(c, it, dn, d, render[0]);
                        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(tw, th);
                        tp.setMargins(0, 0, inRow == cols - 1 ? 0 : gap, 0);
                        gridRow.addView(tv, tp);
                        inRow++;
                        if (firstTile == null) firstTile = tv;
                        if (firstAny == null) firstAny = tv;
                        if (n == focusAt[0]) focusView = tv;
                        tv.setTag(Integer.valueOf(n++));
                        continue;
                    }
                    gridRow = null;
                    if (it.customView != null) {
                        flow = null;
                        list.addView(it.customView, new LinearLayout.LayoutParams(-1, -2));
                        continue;
                    }
                    if (it.header) {
                        flow = null;
                        TextView h = Sheet.text(c, it.title, 13.5f, MUTE, true);
                        h.setPadding(Math.round(4 * dn), list.getChildCount() == 0 ? 0 : Math.round(14 * dn), 0, Math.round(8 * dn));
                        list.addView(h, new LinearLayout.LayoutParams(-2, -2));
                        continue;
                    }
                    if (it.swatches) continue;                    // the colour picker only lives on the side panel
                    View p = pill(c, it, dn, d, render[0]);
                    boolean back = it.icon == R.drawable.ic_back && it.action != null && it.value == null && it.subtitle == null;
                    if (back) {
                        backSlot.addView(p);
                    } else {
                        if (flow == null) {
                            flow = new FlowGrid(c, cw, false);
                            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-2, -2);
                            fp.topMargin = list.getChildCount() > 0 && list.getChildAt(list.getChildCount() - 1) instanceof LinearLayout
                                    && !(list.getChildAt(list.getChildCount() - 1) instanceof FlowGrid) ? Math.round(16 * dn) : 0;      // a gap under a tile row
                            list.addView(flow, fp);
                        }
                        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, Math.round(42 * dn));
                        pp.setMargins(0, 0, Math.round(10 * dn), Math.round(8 * dn));
                        flow.addView(p, pp);
                    }
                    if (back) { p.setTag(Integer.valueOf(-2)); continue; }            // the back pill never takes the first focus
                    if (firstAny == null) firstAny = p;
                    if (n == focusAt[0]) focusView = p;
                    p.setTag(Integer.valueOf(n++));
                }
                View target = focusView != null ? focusView : firstTile != null ? firstTile : firstAny;
                initial[0] = target;
                if (target != null) target.requestFocus();
            }
        };
        panel.getViewTreeObserver().addOnGlobalFocusChangeListener(new android.view.ViewTreeObserver.OnGlobalFocusChangeListener() {
            @Override public void onGlobalFocusChanged(View oldFocus, View newFocus) {
                View v = newFocus;
                while (v != null && v != panel) {
                    if (v.getTag() instanceof Integer) { if ((Integer) v.getTag() >= 0) focusAt[0] = (Integer) v.getTag(); return; }
                    v = v.getParent() instanceof View ? (View) v.getParent() : null;
                }
            }
        });
        render[0].run();
        Panel.setCurrent(render[0]);

        FrameLayout root = new FrameLayout(c);
        root.addView(panel, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        d.setContentView(root);
        Window win = d.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.setDimAmount(0.72f);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        }
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface x) {
                if (Panel.isCurrent(render[0])) Panel.setCurrent(null);
                if (Sheet.chained) { Sheet.chained = false; return; }
                if (onClose != null) onClose.run();
            }
        });
        d.show();
        final View first = initial[0];
        if (first != null) panel.post(new Runnable() { public void run() { first.requestFocus(); } });      // the first request ran before the window existed
        panel.setAlpha(0f);
        panel.setTranslationY(70 * dn);
        panel.animate().alpha(1f).translationY(0f).setDuration(340).setInterpolator(new PathInterpolator(0.2f, 0.9f, 0.25f, 1f)).start();
    }

    private static GradientDrawable box(float dn, int color, float radiusDp, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * dn);
        if (stroke != 0) g.setStroke(Math.round(strokeDp * dn), stroke);
        return g;
    }

    /** A rounded tile like the home screen's: icon, name, a quiet value; a white ring while focused; warm when it is "on". */
    private static View tile(final Context c, final Sheet.Item it, final float dn, final Dialog d, final Runnable render) {
        final boolean on = it.active != null && it.active;
        final LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setFocusable(true);
        t.setClickable(true);
        t.setPadding(Math.round(6 * dn), Math.round(6 * dn), Math.round(6 * dn), Math.round(6 * dn));
        t.setBackground(box(dn, on ? TILE_ON : TILE, 22, 0, 0));
        final int idleIcon = on ? AMBER : ICON;
        final ImageView ic = new ImageView(c);
        ic.setImageResource(it.icon);
        Sheet.tint(ic, idleIcon);
        t.addView(ic, new LinearLayout.LayoutParams(Math.round(30 * dn), Math.round(30 * dn)));
        TextView name = Sheet.text(c, it.title, 14.5f, LABEL, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = Math.round(6 * dn);
        t.addView(name, np);
        TextView v = Sheet.text(c, it.value != null ? it.value : " ", 11.5f, on ? 0xFFE6C77A : MUTE, false);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setGravity(Gravity.CENTER);
        v.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        if (it.value == null) v.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = Math.round(1 * dn);
        t.addView(v, vp);
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View x, boolean f) {
                t.setBackground(f ? box(dn, on ? TILE_ON_FOCUS : TILE_FOCUS, 22, 0xFFFFFFFF, 3) : box(dn, on ? TILE_ON : TILE, 22, 0, 0));
                t.animate().scaleX(f ? 1.04f : 1f).scaleY(f ? 1.04f : 1f).setDuration(140).start();
                Sheet.tint(ic, f ? (on ? AMBER : 0xFFFFFFFF) : idleIcon);
            }
        });
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                if (it.action != null) it.action.run();
                if (it.stay) render.run(); else d.dismiss();
            }
        });
        return t;
    }

    /** A rounded pill (icon, title, a value or a switch dot); focused = filled white with dark text, like the home screen's Open button. */
    private static View pill(final Context c, final Sheet.Item it, final float dn, final Dialog d, final Runnable render) {
        final LinearLayout p = new LinearLayout(c);
        p.setOrientation(LinearLayout.HORIZONTAL);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setFocusable(true);
        p.setClickable(true);
        p.setPadding(Math.round(18 * dn), 0, Math.round(20 * dn), 0);
        final int idleBg = 0xFF171D2E;
        p.setBackground(box(dn, idleBg, 23, 0, 0));
        final int idleText = it.danger ? 0xFFFF9A92 : LABEL;
        final int idleIcon = it.danger ? 0xFFFF9A92 : ICON;
        final ImageView ic = new ImageView(c);
        final boolean own = it.iconDrawable != null;
        if (own) ic.setImageDrawable(it.iconDrawable); else { ic.setImageResource(it.icon); Sheet.tint(ic, idleIcon); }
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Math.round(22 * dn), Math.round(22 * dn));
        ip.setMarginEnd(Math.round(10 * dn));
        p.addView(ic, ip);
        final TextView title = Sheet.text(c, it.title, 15.5f, idleText, true);
        title.setSingleLine(true);
        p.addView(title);
        final TextView val;
        if (it.value != null && it.toggle == null) {
            val = Sheet.text(c, it.value, 13, MUTE, false);
            val.setSingleLine(true);
            val.setEllipsize(TextUtils.TruncateAt.END);
            val.setMaxWidth(Math.round(150 * dn));
            LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
            vp.setMarginStart(Math.round(10 * dn));
            p.addView(val, vp);
        } else val = null;
        if (it.toggle != null) {
            View dot = new View(c);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(it.toggle ? GREEN : 0xFF59627A);
            dot.setBackground(g);
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Math.round(10 * dn), Math.round(10 * dn));
            dp.setMarginStart(Math.round(12 * dn));
            p.addView(dot, dp);
        }
        p.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View x, boolean f) {
                p.setBackground(box(dn, f ? (it.danger ? 0xFFFF8A80 : 0xFFFFFFFF) : idleBg, 23, 0, 0));
                title.setTextColor(f ? 0xFF0A0D16 : idleText);
                if (val != null) val.setTextColor(f ? 0xFF4A5368 : MUTE);
                if (!own) Sheet.tint(ic, f ? 0xFF0A0D16 : idleIcon);
            }
        });
        p.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                if (it.action != null) it.action.run();
                if (it.stay) render.run(); else d.dismiss();
            }
        });
        return p;
    }
}
