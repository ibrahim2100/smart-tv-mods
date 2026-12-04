package com.albrhi.tvwidget;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

import static com.albrhi.tvwidget.WidgetView.*;

/**
 * The quick-settings panel: a calm, dark side panel on the right edge.
 * A grid of square tiles for the things you reach for most, quiet list rows under it, real on/off switches,
 * and a colour picker. The focused item gets a soft light fill and a thin line in the theme's accent colour
 * (no bright blocks, no jumping sizes).
 */
final class Panel {
    private Panel() { }

    private static final int COLS = 3;
    private static Runnable current;          // redraws the panel that is on screen (used when a dialog opened from it finishes)

    /** Redraws the open panel from its builder (e.g. after a name was typed in a dialog). */
    static void refresh() { if (current != null) current.run(); }

    /** The dock panel registers its redraw here, so refresh() reaches it too. */
    static void setCurrent(Runnable r) { current = r; }
    static boolean isCurrent(Runnable r) { return current == r; }

    /** Produces the rows each time the panel draws itself (so switches and values always show the current state). */
    interface Builder { List<Sheet.Item> items(); }

    static void show(final Context c, String title, String subtitle, final Builder builder, View footer, final Runnable onClose) {
        final float dn = c.getResources().getDisplayMetrics().density;
        final DisplayMetrics dm = c.getResources().getDisplayMetrics();
        final Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        final LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        final boolean calm = Theme.calm;                 // the poster style: a full-height panel on the left edge, one clean list
        panel.setLayoutDirection(calm ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        panel.setElevation(28 * dn);
        final int sideH = Math.max(0, Safe.h(c) - Math.round(60 * dn));
        if (calm) panel.setPadding(Math.round(30 * dn) + sideH, Safe.v(c) + Math.round(14 * dn), Math.round(26 * dn), Safe.v(c) + Math.round(8 * dn));
        else panel.setPadding(Math.round(22 * dn), Math.round(20 * dn), Math.round(22 * dn), Math.round(16 * dn));

        TextView t = Sheet.text(c, title, calm ? 28 : 22, calm ? 0xFFFFFFFF : WHITE, calm);
        t.setTypeface(Fonts.medium);
        t.setSingleLine(true);
        panel.addView(t, new LinearLayout.LayoutParams(-2, -2));
        if (subtitle != null && subtitle.length() > 0) {
            TextView st = Sheet.text(c, subtitle, 13, MUTED, false);
            st.setSingleLine(true);
            st.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
            sp.topMargin = Math.round(4 * dn);
            panel.addView(st, sp);
        }

        final LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        int w = Math.round((calm ? 400 : 430) * dn);
        int topMargin = Safe.v(c) + Math.round(6 * dn);
        int reserve = Math.round((36 + 34 + (subtitle != null ? 22 : 0) + (footer != null ? 58 : 0) + 10) * dn);
        final int maxList = calm ? dm.heightPixels - Safe.v(c) * 2 - Math.round((14 + 8 + 36 + (subtitle != null ? 22 : 0) + (footer != null ? 38 : 0) + 20) * dn)
                : dm.heightPixels - topMargin * 2 - reserve;
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setPadding(0, calm ? Math.round(10 * dn) : 0, 0, Math.round(2 * dn));
        sv.addView(list);
        LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(-1, -2);
        if (calm) {                                                  // a hairline above and below: the list scrolls inside a clean window
            View top = new View(c);
            top.setBackgroundColor(0x1AFFFFFF);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, Math.max(1, Math.round(dn * 0.7f)));
            tl.topMargin = Math.round(10 * dn);
            panel.addView(top, tl);
        }
        panel.addView(new Sheet.Capped(c, sv, maxList), capLp);
        if (calm) {
            View bot = new View(c);
            bot.setBackgroundColor(0x1AFFFFFF);
            panel.addView(bot, new LinearLayout.LayoutParams(-1, Math.max(1, Math.round(dn * 0.7f))));
        }
        if (footer != null) {
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
            fp.topMargin = Math.round(14 * dn);
            panel.addView(footer, fp);
        }

        // (re)draws every row from the builder and puts the focus back on the same row
        final Runnable[] render = new Runnable[1];
        final int[] focusAt = {0};
        final boolean[] firstDraw = {true};
        render[0] = new Runnable() {
            public void run() {
                GradientDrawable pb = new GradientDrawable();
                pb.setColor(Theme.calm ? 0xFF0E121E : blend(Theme.base, 0xFFFFFFFF, 0.06f) & 0x00FFFFFF | 0xF5000000);
                if (calm) pb.setCornerRadii(new float[]{0, 0, 22 * dn, 22 * dn, 22 * dn, 22 * dn, 0, 0});
                else pb.setCornerRadius(26 * dn);
                pb.setStroke(Math.max(1, Math.round(dn)), calm ? 0x1AFFFFFF : 0x14FFFFFF);
                panel.setBackground(pb);
                list.removeAllViews();
                LinearLayout gridRow = null, group = null;
                int inRow = 0, n = 0;
                View focusView = null, firstView = null;
                final List<Sheet.Item> all = builder.items();
                if (calm && firstDraw[0]) {                    // start on the first real row, not on "Back"
                    firstDraw[0] = false;
                    if (all.size() > 1 && all.get(0).icon == R.drawable.ic_back && all.get(0).action != null) focusAt[0] = 1;
                }
                final int cols = tileCols(all);
                final int tileH = tileHeight(all, maxList / dn);
                for (final Sheet.Item it : all) {
                    if (it.tile && !calm) {
                        group = null;
                        if (gridRow == null || inRow == cols) {
                            gridRow = new LinearLayout(c);
                            gridRow.setOrientation(LinearLayout.HORIZONTAL);
                            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, -2);
                            gp.topMargin = Math.round(8 * dn);
                            list.addView(gridRow, gp);
                            inRow = 0;
                        }
                        View tv = tile(c, it, dn, d, render[0], tileH < 90);
                        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, Math.round(tileH * dn), 1f);
                        tp.setMargins(inRow == 0 ? 0 : Math.round(4 * dn), 0, inRow == cols - 1 ? 0 : Math.round(4 * dn), 0);
                        gridRow.addView(tv, tp);
                        inRow++;
                        if (firstView == null) firstView = tv;
                        if (n == focusAt[0]) focusView = tv;
                        tv.setTag(Integer.valueOf(n++));
                        continue;
                    }
                    boolean afterGrid = gridRow != null;
                    gridRow = null;
                    if (it.customView != null) {
                        group = null;
                        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
                        cp.topMargin = Math.round(8 * dn);
                        list.addView(it.customView, cp);
                        continue;
                    }
                    if (it.header) {
                        group = null;
                        TextView h = Sheet.text(c, it.title, 12.5f, 0xFF7F8AA3, true);
                        h.setPadding(Math.round(4 * dn), Math.round(18 * dn), 0, Math.round(4 * dn));
                        list.addView(h, new LinearLayout.LayoutParams(-2, -2));
                        continue;
                    }
                    View v = it.swatches ? swatches(c, it, dn, d, render[0]) : row(c, it, dn, d, render[0]);
                    if (it.swatches) {
                        group = null;
                        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                        rp.topMargin = Math.round(5 * dn);
                        list.addView(v, rp);
                    } else if (calm) {                         // the poster style: plain rows on the panel itself, no card and no hairlines
                        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                        rp.setMargins(0, Math.round(2 * dn), 0, Math.round(2 * dn));
                        list.addView(v, rp);
                    } else {                                   // plain rows share one rounded card, split by hairlines
                        if (group == null) {
                            group = new LinearLayout(c);
                            group.setOrientation(LinearLayout.VERTICAL);
                            GradientDrawable gb = new GradientDrawable();
                            gb.setColor(Theme.calm ? 0xFF131929 : 0x0FFFFFFF);
                            gb.setCornerRadius(20 * dn);
                            group.setBackground(gb);
                            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, -2);
                            gp.topMargin = Math.round((afterGrid ? 16 : 6) * dn);
                            list.addView(group, gp);
                        } else {
                            View line = new View(c);
                            line.setBackgroundColor(0x14FFFFFF);
                            LinearLayout.LayoutParams ln = new LinearLayout.LayoutParams(-1, Math.max(1, Math.round(dn * 0.7f)));
                            ln.setMargins(Math.round(54 * dn), 0, Math.round(16 * dn), 0);
                            group.addView(line, ln);
                        }
                        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                        rp.setMargins(Math.round(4 * dn), Math.round(2 * dn), Math.round(4 * dn), Math.round(2 * dn));
                        group.addView(v, rp);
                    }
                    if (firstView == null) firstView = v;
                    if (n == focusAt[0]) focusView = v;
                    v.setTag(Integer.valueOf(n++));
                }
                View target = focusView != null ? focusView : firstView;
                if (target != null) target.requestFocus();
            }
        };
        // remember which row is focused, so a redraw keeps your place
        list.getViewTreeObserver().addOnGlobalFocusChangeListener(new android.view.ViewTreeObserver.OnGlobalFocusChangeListener() {
            @Override public void onGlobalFocusChanged(View oldFocus, View newFocus) {
                View v = newFocus;
                while (v != null && v != list) {
                    if (v.getTag() instanceof Integer) { focusAt[0] = (Integer) v.getTag(); return; }
                    v = v.getParent() instanceof View ? (View) v.getParent() : null;
                }
            }
        });
        render[0].run();
        current = render[0];

        FrameLayout root = new FrameLayout(c);
        FrameLayout.LayoutParams pl = calm ? new FrameLayout.LayoutParams(w + sideH, -1, Gravity.LEFT | Gravity.TOP)
                : new FrameLayout.LayoutParams(w, -2, Gravity.RIGHT | Gravity.TOP);
        if (!calm) pl.setMargins(0, topMargin, Safe.h(c) - Math.round(18 * dn), topMargin);
        root.addView(panel, pl);
        d.setContentView(root);
        Window win = d.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.setDimAmount(calm ? 0.6f : 0.45f);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        }
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface x) {
                if (current == render[0]) current = null;
                if (Sheet.chained) { Sheet.chained = false; return; }
                if (onClose != null) onClose.run();
            }
        });
        d.show();
        panel.setAlpha(0f);
        panel.setTranslationX((calm ? -36 : 36) * dn);
        panel.animate().alpha(1f).translationX(0f).setDuration(220).setInterpolator(new DecelerateInterpolator(1.6f)).start();
    }

    /** Three tiles per row, or four once there are more than six (so a longer list of tiles does not push the rows below out of view). */
    private static int tileCols(List<Sheet.Item> items) {
        int t = 0;
        for (Sheet.Item it : items) if (it.tile) t++;
        return t > 6 ? 4 : COLS;
    }

    /** Tile height in dp: 98 when there is room, down to 76 so the page fits without scrolling when the screen margins are large. */
    private static int tileHeight(List<Sheet.Item> items, float availDp) {
        int tiles = 0;
        float other = 0;
        boolean after = false;
        for (Sheet.Item it : items) {
            if (it.tile) { tiles++; continue; }
            if (tiles > 0) after = true;
            other += it.customView != null ? 110 : it.header ? 34 : it.swatches ? 62 : it.subtitle != null ? 56 : 47;
        }
        if (tiles == 0) return 98;
        int rows = (tiles + tileCols(items) - 1) / tileCols(items);
        float fit = (availDp - other - (after ? 22 : 0)) / rows - 8;
        return Math.round(Math.max(86, Math.min(100, fit)));
    }

    private static int blend(int a, int b, float k) {
        int r = Math.round(Color.red(a) * (1 - k) + Color.red(b) * k), g = Math.round(Color.green(a) * (1 - k) + Color.green(b) * k),
                bl = Math.round(Color.blue(a) * (1 - k) + Color.blue(b) * k);
        return Color.rgb(r, g, bl);
    }

    /** Idle: a faint fill. Focused: a softer light fill and a thin accent line. */
    private static GradientDrawable fill(float dn, boolean focused, float radiusDp) { return fill(dn, focused, radiusDp, 0x0FFFFFFF); }

    private static GradientDrawable fill(float dn, boolean focused, float radiusDp, int idle) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(focused ? 0x2AFFFFFF : idle);
        g.setCornerRadius(radiusDp * dn);
        if (focused) g.setStroke(Math.max(2, Math.round(2 * dn)), (Theme.accent & 0x00FFFFFF) | 0xCC000000);
        return g;
    }

    /** A round button with the icon, the name under it and (always the same height, so all tiles line up) a small value line. */
    private static View tile(final Context c, final Sheet.Item it, final float dn, final Dialog d, final Runnable render, boolean compact) {
        final LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setFocusable(true);
        t.setClickable(true);
        t.setPadding(Math.round(2 * dn), Math.round(3 * dn), Math.round(2 * dn), Math.round(1 * dn));
        final int disc = Math.round((compact ? 44 : 52) * dn);
        final FrameLayout circle = new FrameLayout(c);
        circle.setBackground(discBg(dn, false));
        final ImageView ic = new ImageView(c);
        ic.setImageResource(it.icon);
        Sheet.tint(ic, 0xFFC7D0E6);
        circle.addView(ic, new FrameLayout.LayoutParams(Math.round(26 * dn), Math.round(26 * dn), Gravity.CENTER));
        t.addView(circle, new LinearLayout.LayoutParams(disc, disc));

        final TextView name = Sheet.text(c, it.title, 12.5f, 0xFFE8ECF5, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = Math.round(5 * dn);
        t.addView(name, np);
        TextView v = Sheet.text(c, it.value != null ? it.value : " ", 10.5f, MUTED, false);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setGravity(Gravity.CENTER);
        v.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        if (it.value == null) v.setVisibility(View.INVISIBLE);              // keeps the line, so tiles without a value still align
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = Math.round(1 * dn);
        t.addView(v, vp);

        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View x, boolean f) {
                circle.setBackground(discBg(dn, f));
                circle.animate().scaleX(f ? 1.08f : 1f).scaleY(f ? 1.08f : 1f).setDuration(120).start();
                Sheet.tint(ic, f ? WHITE : 0xFFC7D0E6);
                name.setTextColor(f ? WHITE : 0xFFE8ECF5);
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

    /** The round button behind a tile's icon: a soft fill, with a clear accent ring while focused. */
    private static GradientDrawable discBg(float dn, boolean focused) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(focused ? 0x33FFFFFF : 0x17FFFFFF);
        if (focused) g.setStroke(Math.max(2, Math.round(2.5f * dn)), (Theme.accent & 0x00FFFFFF) | 0xFF000000);
        return g;
    }

    private static final int MUTE = 0xFF7F8AA3;

    private static View row(final Context c, final Sheet.Item it, final float dn, final Dialog d, final Runnable render) {
        final LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setClickable(true);
        r.setMinimumHeight(Math.round((Theme.calm ? 46 : 42) * dn));
        r.setPadding(Math.round(14 * dn), Math.round(4 * dn), Math.round(16 * dn), Math.round(4 * dn));
        r.setBackground(fill(dn, false, 16, 0));          // the card around the rows gives the fill

        final ImageView ic = new ImageView(c);
        final boolean own = it.iconDrawable != null;
        if (own) ic.setImageDrawable(it.iconDrawable); else ic.setImageResource(it.icon);
        final boolean lit = Theme.calm && it.active != null && it.active;
        final int idleTint = it.danger ? 0xFFFF8A80 : lit ? 0xFFFFC857 : 0xFFB9C4DD;
        if (!own) Sheet.tint(ic, idleTint);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Math.round((own ? 32 : 24) * dn), Math.round((own ? 32 : 24) * dn));
        ip.setMarginEnd(Math.round(14 * dn));
        r.addView(ic, ip);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView title = Sheet.text(c, it.title, 16.5f, it.danger ? 0xFFFFB4AB : WHITE, false);
        title.setTypeface(Fonts.medium);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(title);
        TextView subView0 = null, valView0 = null;
        final String subText = it.subtitle != null ? it.subtitle : (Theme.calm && it.active != null ? it.value : null);
        if (subText != null) {
            TextView sub = Sheet.text(c, subText, 12.5f, lit ? 0xFFE6C77A : MUTED, false);
            subView0 = sub;
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
            sp.topMargin = Math.round(2 * dn);
            col.addView(sub, sp);
        }
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        final Boolean sw = it.toggle != null ? it.toggle : (Theme.calm ? it.active : null);
        if (sw != null) {
            r.addView(new Switch(c, sw, dn, lit ? 0xFFFFC857 : 0), new LinearLayout.LayoutParams(Math.round(46 * dn), Math.round(26 * dn)));
        } else if (it.value != null) {
            TextView val = Sheet.text(c, it.value, 14, MUTED, false);
            valView0 = val;
            val.setSingleLine(true);
            val.setEllipsize(TextUtils.TruncateAt.END);
            val.setMaxWidth(Math.round(170 * dn));
            LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
            vp.setMarginStart(Math.round(10 * dn));
            r.addView(val, vp);
        }

        final TextView subView = subView0, valView = valView0;
        r.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                if (Theme.calm) {                              // the poster style: the focused row turns white with dark text, like the home screen's Open button
                    GradientDrawable g = new GradientDrawable();
                    g.setColor(f ? 0xFFFFFFFF : 0);
                    g.setCornerRadius(16 * dn);
                    r.setBackground(g);
                    title.setTextColor(f ? 0xFF0A0D16 : it.danger ? 0xFFFFB4AB : WHITE);
                    if (subView != null) subView.setTextColor(f ? 0xFF4A5368 : MUTE);
                    if (valView != null) valView.setTextColor(f ? 0xFF4A5368 : MUTE);
                    if (!own) Sheet.tint(ic, f ? 0xFF0A0D16 : idleTint);
                    if (subView != null) subView.setTextColor(f ? 0xFF4A5368 : lit ? 0xFFE6C77A : MUTE);
                    return;
                }
                r.setBackground(fill(dn, f, 16, 0));
                if (!own) Sheet.tint(ic, f ? WHITE : idleTint);
            }
        });
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (it.action != null) it.action.run();
                if (it.stay) render.run(); else d.dismiss();
            }
        });
        return r;
    }

    /** A row of round colour choices; OK picks the focused one. */
    private static View swatches(final Context c, final Sheet.Item it, final float dn, final Dialog d, final Runnable render) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Math.round(4 * dn), Math.round(4 * dn), 0, Math.round(4 * dn));
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < Theme.NAMES.length; i++) {
            final int idx = i;
            final Dot dot = new Dot(c, Theme.swatch(i), i == it.selected, dn);
            dot.setFocusable(true);
            dot.setClickable(true);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { if (it.pick != null) it.pick.pick(idx); render.run(); }
            });
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Math.round(52 * dn), Math.round(52 * dn));
            dp.setMarginEnd(Math.round(6 * dn));
            row.addView(dot, dp);
        }
        box.addView(row);
        return box;
    }

    /** One colour dot: a ring when it is the current theme, a bright ring while focused. */
    private static final class Dot extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private final boolean current;
        private final float dn;

        Dot(Context c, int color, boolean current, float dn) {
            super(c);
            this.color = color;
            this.current = current;
            this.dn = dn;
        }

        @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }

        @Override protected void onDraw(Canvas cv) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) - 10 * dn;
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            cv.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * dn);
            p.setColor(0x40FFFFFF);
            cv.drawCircle(cx, cy, r, p);                      // a faint rim so a black swatch still shows
            p.setStrokeWidth(2.5f * dn);
            if (isFocused()) { p.setColor(WHITE); cv.drawCircle(cx, cy, r + 6 * dn, p); }
            else if (current) { p.setColor(0x99FFFFFF); cv.drawCircle(cx, cy, r + 5 * dn, p); }
        }

        @Override protected void onFocusChanged(boolean gain, int dir, android.graphics.Rect prev) {
            super.onFocusChanged(gain, dir, prev);
            invalidate();
        }
    }

    /** A real on/off switch drawn in the theme's accent. */
    private static final class Switch extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean on;

        private final int onColor;

        Switch(Context c, boolean on, float dn, int onColor) { super(c); this.on = on; this.onColor = onColor; }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            p.setColor(on ? (onColor != 0 ? onColor : Theme.calm ? 0xFF34C759 : Theme.accent) : (Theme.calm ? 0x66808AA3 : 0x33FFFFFF));
            cv.drawRoundRect(0, 0, w, h, r, r, p);
            p.setColor(on ? (Theme.calm ? 0xFFFFFFFF : 0xFF0B1226) : 0xFFE8ECF5);
            cv.drawCircle(on ? w - r : r, r, r - h * 0.14f, p);
        }
    }
}
