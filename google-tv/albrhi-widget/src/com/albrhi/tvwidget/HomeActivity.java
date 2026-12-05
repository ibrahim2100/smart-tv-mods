package com.albrhi.tvwidget;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.albrhi.tvwidget.WidgetView.*;

/**
 * Albrhi Home: a light launcher - a short header (clock + next match), a status row, and the apps.
 * Your apps come first; the TV's own tools (Settings, Play Store, Live TV...) sit in their own row below.
 * Long-press OK on an app: move it, rename it, hide it, or uninstall it.
 */
public class HomeActivity extends Activity {
    private static final String HIDDEN = "__hidden";
    private static final String ALL = "__all";          // the poster style's last dock tile: opens every app and tool
    private static boolean isSpecial(String pkg) { return HIDDEN.equals(pkg) || ALL.equals(pkg); }
    /** First-run order, until you move something yourself. */
    private static final List<String> PRESET = Arrays.asList(
            "io.gh.reisxd.tizentube.cobalt", "com.google.android.youtube.tv", "net.mbc.shahidTV",
            "com.intigral.jawwytv", "com.netflix.ninja", "com.amazon.amazonvideo.livingroom",
            "com.disneyplus.mea", "com.apple.atve.androidtv.appletv", "com.movieboxpro.androidtv",
            "com.thmanyah.shasha.tv", "com.hilal.play", "com.spacetoon.vod", "com.crunchyroll.crunchyroid",
            "org.videolan.vlc", "com.mediatek.wwtv.tvcenter", "com.android.vending", "com.android.tv.settings");
    /** Packages that belong in the "TV tools" row instead of among your apps. */
    private static final String[] TOOL_PREFIXES = {"com.android.", "com.mediatek.", "com.haier.",
            "com.google.android.apps.tv.", "com.google.android.tv", "android."};

    private static final class App {
        String label, pkg;
        ComponentName cn;
        Drawable banner, icon;
        Bitmap tile;               // the tile picture, pre-scaled and pre-rounded once (no clipping or big-texture scaling while navigating)
        boolean system;
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TopPills header;
    private StatusBar statusTop, statusBottom, statusInputs;
    private LinearLayout pagesBox, page2View;                // the poster: page one is the hero and dock, page two sits below it
    private int page1H;
    private boolean onPage2;
    private android.animation.ValueAnimator pageAnim;
    private LinearLayout listMore;
    private HorizontalScrollView rowMore;
    private TextView moreLabel;
    private FrameLayout rootView;
    private LinearLayout contentCol;
    private ContextMenu ctxMenu;
    private Ambient ambient;
    private ImageView watermark;
    private TextView heroGreet, heroName, heroSub, appsCount, toolsLabel, vendorLabel;
    private View heroBox, btnOpen, btnOpts, heroBtns;
    private boolean appliedClean;
    private HorizontalScrollView rowApps, rowTools, rowVendor;
    private TileGrid listApps;
    private LinearLayout listTools, listVendor;
    /** A third row for the maker's own apps (on a TCL TV: every com.tcl.* app, under the title "TCL"); null on other brands. */
    private String vendorTitle, vendorPrefix;
    private int appliedRows = 1;
    static String perf = "";            // debug only: comma list of effects to switch off while measuring (am start --es perf nowm,noamb,nozoom,notext)
    private long lastKeyAt;
    private int lastKeyCode;
    private App current;
    private int heroIndex = -1, heroDir = 1;
    private String heroShown;
    private FrameLayout.LayoutParams watermarkLp;
    private View appsHeadView;
    private long lastHeroAt;
    private String sigApps = "";
    private App pendingArtApp;
    private final Runnable applyArt = new Runnable() { public void run() { applyArtwork(); } };
    private int appliedSafe;
    private String appliedLook;

    /** A setting changed while the home is on screen (Quick settings > Appearance): update the screen right now, no rebuild. */
    private void applyLookLive() {
        if (header == null) return;
        boolean edges = Safe.level(this) != appliedSafe || Theme.rows != appliedRows || Theme.clean != appliedClean;
        appliedLook = look();
        ambient.retheme(current != null && !isSpecial(current.pkg) ? current.pkg : null,
                current == null ? null : (current.banner != null ? current.banner : current.icon));
        header.relook();
        refreshGreeting();
        if (edges) {                                         // screen margins: padding, name size and tile size all follow
            appliedSafe = Safe.level(this);
            applyRows();
            contentCol.setPadding(Safe.h(this), Safe.v(this), Safe.h(this), Safe.v(this));
            heroName.setTextSize(TypedValue.COMPLEX_UNIT_SP, new int[]{38, 35, 32}[Safe.level(this)]);
            sigApps = "";                                    // tile pictures are sized per level: build them again
            loadApps();
        } else {
            ui.post(applyArt);                               // re-places the artwork (the top block may have changed height)
        }
    }

    /** One row of apps or two; with two the line under the name goes, to make room. */
    private void applyRows() {
        appliedRows = Theme.rows;
        appliedClean = Theme.clean;
        listApps.setRows(Theme.rows);
        heroSub.setVisibility(Theme.rows == 2 || Theme.clean ? View.GONE : View.VISIBLE);
        heroName.setVisibility(Theme.clean ? View.GONE : View.VISIBLE);       // the clean layout drops the name, the two buttons and the artwork
        heroBtns.setVisibility(Theme.clean || Theme.calm ? View.GONE : View.VISIBLE);
        int titles = Theme.calm ? View.GONE : View.VISIBLE;                  // the calm style drops the section titles
        if (appsHeadView != null) appsHeadView.setVisibility(titles);
        if (toolsLabel != null) toolsLabel.setVisibility(titles);
        if (vendorLabel != null) vendorLabel.setVisibility(titles);
    }

    /** Fallback (settings changed while the home was not on screen): rebuild once. */
    void applyLookIfChanged() {
        Theme.load(this);
        if (header != null && (Safe.level(this) != appliedSafe || !look().equals(appliedLook))) recreate();
    }

    private String look() { return Registry.signature(this) + "|" + Theme.index + "|" + Theme.rows + "|" + Theme.clean + "|" + Theme.calm + "|" + Theme.prayer + "|" + Theme.sports + Theme.hijri + Theme.weather + Theme.clock24 + Theme.follow + "|" + Theme.name; }
    private float dn;

    /** Tile width in dp: smaller with larger screen margins, and smaller again with two rows so both fit. */
    private float rowScale = 1f;       // the calm style sizes each row on its own: a big dock, a small "more" row
    private int tileDp(Context c) {
        if (Theme.calm) {                                      // poster: six equal columns across the safe width (the dock and page two share them)
            int avail = getResources().getDisplayMetrics().widthPixels - 2 * Safe.h(c);
            return Math.round((avail / (compact ? 7f : 6f) - px(14)) / dn);                // page two: seven smaller tiles per row, each with its name
        }
        int base = 116 - 14 * Safe.level(c);
        float k = (Theme.rows == 2 ? 0.84f : 1f) * (Theme.clean ? (vendorPrefix != null ? 1.12f : 1.3f) : 1f);       // a third row (the maker's) needs smaller tiles to fit
        return Math.round(base * k * rowScale);
    }
    private boolean loading, showHidden, moving, compact;      // compact: building page two (smaller tiles with a name under each)
    private String movingPkg, lastFocusPkg;
    private WidgetPager pager;
    private LinearLayout scenesRow;
    private final Runnable pagerTick = new Runnable() { public void run() { if (pager != null) pager.refresh(); ui.postDelayed(this, 10000); } };
    private List<App> moveBackup;          // the order before arranging: BACK puts it back
    private TextView moveHint, hintView;
    private List<App> all = new ArrayList<App>();          // every launchable app, in your order
    private final Set<String> hidden = new HashSet<String>();
    private final Map<String, String> custom = new HashMap<String, String>();   // pkg -> name you gave it
    private final Map<String, View> tiles = new HashMap<String, View>();
    private SharedPreferences prefs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dn = getResources().getDisplayMetrics().density;
        if (CrashGuard.tripped(this)) { showEmergency(); return; }
        appliedSafe = Safe.level(this);
        Theme.load(this);
        if (Setup.due(this)) Setup.start(this);          // a fresh install gets the short setup once; an update never does
        vendorTitle = Platform.get().vendorTitle();
        vendorPrefix = Platform.get().vendorPrefix();
        appliedLook = look();
        prefs = getSharedPreferences("layout", MODE_PRIVATE);
        loadGroups();
        LayoutBackup.ensureImportDir(this);
        LayoutBackup.importPending(this);     // a layout.json pushed from the Mac (see restore.sh)
        ControlService.healLoop(getApplicationContext());     // re-binds the remote-button service if the system left it unbound
        loadHidden();
        loadNames();
        Fixtures.init(this);
        try { startForegroundService(new Intent(this, AppService.class)); } catch (Throwable ignored) { }
        LayoutBackup.export(this);

        FrameLayout root = new FrameLayout(this);
        ambient = new Ambient(this);
        root.addView(ambient, new FrameLayout.LayoutParams(-1, -1));

        // the focused app's artwork, big and faint, on the side opposite the text
        watermark = new ImageView(this);
        watermark.setScaleType(ImageView.ScaleType.CENTER_CROP);
        watermark.setAlpha(0f);
        watermark.setClipToOutline(true);
        watermark.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), px(30)); }
        });
        FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(px(330), px(186), Gravity.RIGHT | Gravity.TOP);
        wl.rightMargin = Safe.h(this) + px(40);
        wl.topMargin = px(104);
        root.addView(watermark, wl);
        watermarkLp = wl;

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        col.setClipChildren(false);
        col.setClipToPadding(false);          // zoomed buttons and focus rings may use the padding area
        col.setPadding(Safe.h(this), Safe.v(this), Safe.h(this), Safe.v(this));

        // top row: clock + next match on one side, settings on the other
        LinearLayout topRow = new LinearLayout(this);
        topRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setClipChildren(false);
        topRow.setClipToPadding(false);
        topRow.setPadding(0, px(4), 0, px(0));
        header = new TopPills(this);
        topRow.addView(header, new LinearLayout.LayoutParams(0, -2, 1f));
        statusTop = new StatusBar(this, true);
        topRow.addView(statusTop, new LinearLayout.LayoutParams(-2, -2));
        col.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

        // hero: greeting, big name, kind of app, and the two buttons
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.TOP);
        hero.setPadding(0, px(4), 0, px(2));
        hero.setClipToPadding(false);
        hero.setClipChildren(false);
        heroBox = hero;

        heroGreet = text(15, Ds.TEXT2, false);
        LinearLayout greetRow = new LinearLayout(this);
        greetRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        greetRow.addView(heroGreet);
        hero.addView(greetRow, new LinearLayout.LayoutParams(-2, -2));

        heroName = text(Theme.calm ? 46 : new int[]{38, 35, 32}[Safe.level(this)], Ds.TEXT, true);
        heroName.setMaxWidth(px(620));
        if (Theme.calm) heroName.setPadding(0, 0, 0, px(8));         // room for the tails of Arabic letters (ي، ج، ع)
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.topMargin = px(2);
        hero.addView(heroName, nl);
        heroSub = text(14.5f, 0xB3FFFFFF, false);
        heroSub.setMaxWidth(px(620));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.topMargin = px(3);
        hero.addView(heroSub, sl);

        LinearLayout btns = new LinearLayout(this);
        btns.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        btns.setClipChildren(false);
        btns.setClipToPadding(false);
        btnOpen = heroButton("فتح", true, new Runnable() { public void run() { heroOpen(); } });
        btnOpts = heroButton("خيارات", false, new Runnable() { public void run() { heroOptions(); } });
        btns.addView(btnOpen, new LinearLayout.LayoutParams(-2, px(Theme.calm ? 32 : 36)));
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-2, px(Theme.calm ? 32 : 36));
        ol.setMarginStart(px(12));
        btns.addView(btnOpts, ol);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
        bl.topMargin = px(8);
        hero.addView(btns, bl);
        heroBtns = btns;
        if (Theme.calm) {                                      // the lights scenes: round buttons under the name
            scenesRow = new LinearLayout(this);
            scenesRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            scenesRow.setClipChildren(false);
            scenesRow.setClipToPadding(false);
            LinearLayout.LayoutParams sr = new LinearLayout.LayoutParams(-2, -2);
            sr.topMargin = px(8);
            hero.addView(scenesRow, sr);
            buildScenes();
        }
        if (Theme.calm) {                                      // poster: the next match on the left, the hero text on the right (Arabic reading order)
            LinearLayout heroRow = new LinearLayout(this);
            heroRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            heroRow.setGravity(Gravity.CENTER_VERTICAL);
            heroRow.setClipChildren(false);
            heroRow.setClipToPadding(false);
            hero.setGravity(Gravity.LEFT);
            heroRow.addView(hero, new LinearLayout.LayoutParams(0, -2, 1f));
            View mv = header.matchView();
            if (mv != null && mv.getParent() != null) ((ViewGroup) mv.getParent()).removeView(mv);
            pager = new WidgetPager(this, mv, new WidgetPager.Host() { public void openInputs() { if (statusBottom != null) statusBottom.showInputs(); } });
            heroRow.addView(pager, new LinearLayout.LayoutParams(px(460), -2));
            heroGreet.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            LinearLayout.LayoutParams hrl = new LinearLayout.LayoutParams(-1, 0, 1f);
            hrl.bottomMargin = px(8);
            col.addView(heroRow, hrl);
        } else {
            col.addView(hero, new LinearLayout.LayoutParams(-1, -2));
            col.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1f));      // spring: pushes the rows to the bottom
        }

        // rows
        LinearLayout.LayoutParams lab = new LinearLayout.LayoutParams(-2, -2);
        lab.topMargin = px(4);
        lab.bottomMargin = px(0);
        LinearLayout appsHead = new LinearLayout(this);
        appsHead.setGravity(Gravity.CENTER_VERTICAL);
        appsHead.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        TextView ah = text(13, Ds.TEXT2, true);
        ah.setText("التطبيقات");
        appsHead.addView(ah);
        appsCount = text(12, Ds.TEXT2, false);               // kept for the code below; not shown
        appsCount.setVisibility(View.GONE);
        appsHead.addView(appsCount);
        col.addView(appsHead, lab);
        appsHeadView = appsHead;

        listApps = new TileGrid(this);
        listApps.setRows(Theme.rows);
        listApps.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        listApps.setClipChildren(false);
        rowApps = hscroll(listApps);
        col.addView(rowApps, new LinearLayout.LayoutParams(-1, -2));
        if (Theme.calm) {
            TextView hint = text(12, Ds.TEXT3, false);
            hintView = hint;
            hint.setText("↓ للمزيد من التطبيقات   ·   اضغط مطولًا على OK للخيارات والترتيب");
            hint.setGravity(Gravity.LEFT);
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
            hl.topMargin = px(4);
            hl.bottomMargin = px(6);
            col.addView(hint, hl);
        }

        LinearLayout page2 = null;
        if (Theme.calm) {                                      // poster page two: more apps, TV tools, the maker's apps and every input
            page2 = new LinearLayout(this);
            page2.setOrientation(LinearLayout.VERTICAL);
            page2.setClipChildren(false);
            page2.setClipToPadding(false);
            page2.setPadding(Safe.h(this), Safe.v(this) + px(8), Safe.h(this), Safe.v(this));
            moreLabel = text(13, Ds.TEXT2, true);
            moreLabel.setText("كل التطبيقات");
            LinearLayout.LayoutParams mlab = new LinearLayout.LayoutParams(-2, -2);
            mlab.gravity = Gravity.LEFT;
            mlab.bottomMargin = px(4);
            page2.addView(moreLabel, mlab);
            listMore = new FlowGrid(this, getResources().getDisplayMetrics().widthPixels - 2 * Safe.h(this), false);
            listMore.setClipChildren(false);
            rowMore = hscroll(listMore);
            page2.addView(rowMore, new LinearLayout.LayoutParams(-1, -2));
        }
        final LinearLayout more = page2 != null ? page2 : col;
        toolsLabel = text(13, Ds.TEXT2, true);
        toolsLabel.setText("أدوات التلفزيون");
        LinearLayout.LayoutParams tlab = new LinearLayout.LayoutParams(-2, -2);
        tlab.topMargin = px(2);
        tlab.bottomMargin = px(2);
        if (Theme.calm) { tlab.gravity = Gravity.LEFT; tlab.topMargin = px(6); }
        more.addView(toolsLabel, tlab);
        listTools = Theme.calm ? new FlowGrid(this, getResources().getDisplayMetrics().widthPixels - 2 * Safe.h(this), false) : new LinearLayout(this);
        listTools.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        listTools.setClipChildren(false);
        rowTools = hscroll(listTools);
        more.addView(rowTools, new LinearLayout.LayoutParams(-1, -2));

        if (vendorPrefix != null) {                          // the maker's apps get a section of their own
            vendorLabel = text(13, Ds.TEXT2, true);
            vendorLabel.setText(vendorTitle);
            LinearLayout.LayoutParams vlab = new LinearLayout.LayoutParams(-2, -2);
            vlab.topMargin = px(2);
            vlab.bottomMargin = px(2);
            if (Theme.calm) { vlab.gravity = Gravity.LEFT; vlab.topMargin = px(6); }
            more.addView(vendorLabel, vlab);
            listVendor = Theme.calm ? new FlowGrid(this, getResources().getDisplayMetrics().widthPixels - 2 * Safe.h(this), false) : new LinearLayout(this);
            listVendor.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            listVendor.setClipChildren(false);
            rowVendor = hscroll(listVendor);
            more.addView(rowVendor, new LinearLayout.LayoutParams(-1, -2));
        }

        statusBottom = new StatusBar(this, false);
        if (Theme.calm) {                                      // the inputs are one segmented bar at the top centre
            statusInputs = new StatusBar(this, false);
            statusInputs.setAllInputs(true);
            statusBottom.setLightsOnly(true);
        }
        LinearLayout.LayoutParams sbl = new LinearLayout.LayoutParams(-1, -2);
        sbl.topMargin = px(4);
        if (Theme.calm) {                                      // poster: PS5 and the lights sit in the top bar beside the network
            topRow.removeView(statusTop);
            topRow.removeView(header);
            topRow.addView(header, new LinearLayout.LayoutParams(0, -2, 1f));
            topRow.addView(statusInputs, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout cluster = new LinearLayout(this);
            cluster.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            cluster.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            cluster.setBackground(Ds.fill(getResources().getDisplayMetrics().density, Ds.SURFACE, 28));
            cluster.setPadding(px(6), px(4), px(6), px(4));
            cluster.addView(statusBottom, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams tpl = new LinearLayout.LayoutParams(-2, -2);
            tpl.setMarginStart(px(2));
            cluster.addView(statusTop, tpl);
            LinearLayout.LayoutParams cpl = new LinearLayout.LayoutParams(-2, -2);
            cpl.setMarginStart(px(14));
            topRow.addView(cluster, cpl);
        } else {
            col.addView(statusBottom, sbl);
        }

        if (Theme.calm && page2 != null) {
            page1H = getResources().getDisplayMetrics().heightPixels;
            LinearLayout pages = new LinearLayout(this);
            pages.setOrientation(LinearLayout.VERTICAL);
            pages.setClipChildren(false);
            pages.addView(col, new LinearLayout.LayoutParams(-1, page1H));
            pages.addView(page2, new LinearLayout.LayoutParams(-1, page1H));      // exact sizes: the two pages are one screen tall each
            FrameLayout host = new FrameLayout(this);
            host.setClipChildren(false);
            host.addView(pages, new FrameLayout.LayoutParams(-1, page1H * 2));
            root.addView(host, new FrameLayout.LayoutParams(-1, -1));
            pagesBox = pages;
            page2View = page2;
        } else {
            root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        }
        rootView = root;
        contentCol = col;
        ctxMenu = new ContextMenu(this, root, col);
        refreshGreeting();
        applyRows();

        setContentView(root);
        getWindow().setBackgroundDrawable(null);          // the background view paints every pixel: no window background underneath (less overdraw)
    }

    private TextView text(float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) t.setTypeface(Fonts.bold);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return t;
    }

    private GradientDrawable roundBg(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(r));
        return g;
    }

    private HorizontalScrollView hscroll(LinearLayout inner) {
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        h.setClipChildren(false);
        h.setClipToPadding(false);
        h.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        h.setPadding(0, px(4), 0, px(4));
        h.setOverScrollMode(View.OVER_SCROLL_NEVER);
        h.addView(inner, new FrameLayout.LayoutParams(-2, -2));
        return h;
    }

    /** Pill button under the name. The first is solid white, the second translucent. */
    private View heroButton(String label, boolean solid, final Runnable action) {
        final FrameLayout f = new FrameLayout(this);
        f.setFocusable(true);
        f.setClickable(true);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(19));
        bg.setColor(Theme.calm ? (solid ? Ds.TEXT : Ds.SURFACE) : solid ? 0xFAFFFFFF : 0x40FFFFFF);
        bg.setStroke(Math.max(1, px(1)), Theme.calm ? (solid ? Ds.TEXT : Ds.HAIR) : solid ? Ds.TEXT : 0x66FFFFFF);
        f.setBackground(bg);
        final TextView t = text(15, solid ? (Theme.calm ? Ds.BG : Ds.INK) : Ds.TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setText(label);
        t.setPadding(px(24), 0, px(24), 0);
        f.addView(t, new FrameLayout.LayoutParams(-2, -1, Gravity.CENTER));
        final GradientDrawable ring = new GradientDrawable();
        ring.setColor(0);
        ring.setCornerRadius(px(22));
        ring.setStroke(px(3), solid && !Theme.calm ? Ds.ACCENT : Ds.TEXT);
        ring.setAlpha(0);
        f.setForeground(new android.graphics.drawable.InsetDrawable(ring, Math.round(3 * getResources().getDisplayMetrics().density)));
        f.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                ring.setAlpha(has ? 255 : 0);
                f.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).setDuration(120).start();
            }
        });
        f.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { action.run(); } });
        return f;
    }

    private void refreshGreeting() {
        heroGreet.setText(greeting(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)));
        heroGreet.setVisibility(Theme.name.length() > 0 ? View.VISIBLE : View.GONE);     // a greeting only when you gave a name
        if (Theme.calm) { heroGreet.setText("تابع من حيث توقفت"); heroGreet.setVisibility(View.VISIBLE); }
    }

    private void heroOpen() {
        if (current == null) return;
        if (ALL.equals(current.pkg)) scrollToMore();
        else if (HIDDEN.equals(current.pkg)) { showHidden = !showHidden; fill(); }
        else if (!moving) launch(current);
    }

    /** Poster: focus on page one shows the hero and dock; focus on page two moves the screen down to it. */
    private void snapPage(View tile) {
        goPage(!(listApps != null && isInside(tile, listApps)));
    }

    /**
     * The move between the two pages: the whole screen glides up with a soft ease-out, page one dims and shrinks a
     * little as it leaves, and the sections of page two rise into place one after another. Going back reverses it.
     */
    private void goPage(final boolean down) {
        if (pagesBox == null || down == onPage2) return;
        onPage2 = down;
        if (pageAnim != null) pageAnim.cancel();
        final float to = down ? -page1H : 0f;
        pageAnim = android.animation.ValueAnimator.ofFloat(pagesBox.getTranslationY(), to);
        pageAnim.setDuration(down ? 520 : 420);
        pageAnim.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0.9f, 0.25f, 1f));
        pageAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator va) {
                float v = (Float) va.getAnimatedValue();
                pagesBox.setTranslationY(v);
                float p = Math.min(1f, Math.abs(v) / page1H);
                contentCol.setAlpha(1f - 0.75f * p);
                contentCol.setScaleX(1f - 0.04f * p);
                contentCol.setScaleY(1f - 0.04f * p);
            }
        });
        pageAnim.start();
        if (page2View == null) return;
        for (int i = 0; i < page2View.getChildCount(); i++) {
            View c = page2View.getChildAt(i);
            c.animate().cancel();
            if (down) {
                c.setAlpha(0f);
                c.setTranslationY(px(56));
                c.animate().alpha(1f).translationY(0f).setStartDelay(140 + i * 70L).setDuration(460)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f)).start();
            } else {
                c.animate().setStartDelay(0);
                c.setAlpha(1f);
                c.setTranslationY(0f);
            }
        }
    }

    /** Poster: back from page two returns to the dock. */
    private boolean backToDock() {
        if (pagesBox == null || !onPage2 || listApps == null || listApps.getChildCount() == 0) return false;
        View first = ((ViewGroup) listApps.getChildAt(0)).getChildAt(0);
        goPage(false);
        if (first != null) first.requestFocus();
        return true;
    }

    /** Poster: the "all apps" tile moves down to page two and focuses its first tile. */
    private void scrollToMore() {
        if (pagesBox == null) return;
        goPage(true);
        ViewGroup[] rows = {listMore, listTools, listVendor};
        for (ViewGroup r : rows) {
            if (r != null && r.getChildCount() > 0) { ((ViewGroup) r.getChildAt(0)).getChildAt(0).requestFocus(); return; }
        }
    }

    private static boolean isInside(View v, View root) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == root) return true;
        return false;
    }

    /** Every app and tool in one list: your apps, the TV's tools, and the maker's apps. */
    private void openAllApps() {
        final HomeActivity me = this;
        Panel.show(this, "كل التطبيقات", "اضغط OK لفتح التطبيق", new Panel.Builder() { public List<Sheet.Item> items() {
            List<Sheet.Item> items = Sheet.list();
            if (statusBottom != null) {
                items.add(Sheet.Item.of("مداخل HDMI", R.drawable.ic_tv, new Runnable() { public void run() { statusBottom.showInputs(); } }).sub("PS5 وغيره"));
            }
            items.add(Sheet.Item.header("التطبيقات"));
            for (final App a : group(false)) {
                items.add(Sheet.Item.of(nameOf(a), R.drawable.ic_apps, new Runnable() { public void run() { launch(a); } }).icon(a.icon));
            }
            List<App> tools = group(true);
            if (!tools.isEmpty()) items.add(Sheet.Item.header("أدوات التلفزيون"));
            for (final App a : tools) {
                items.add(Sheet.Item.of(nameOf(a), R.drawable.ic_apps, new Runnable() { public void run() { launch(a); } }).icon(a.icon));
            }
            List<App> mk = listVendor != null ? vendorGroup() : new ArrayList<App>();
            if (!mk.isEmpty()) items.add(Sheet.Item.header(vendorTitle == null ? "تطبيقات الشركة" : vendorTitle));
            for (final App a : mk) {
                items.add(Sheet.Item.of(nameOf(a), R.drawable.ic_apps, new Runnable() { public void run() { launch(a); } }).icon(a.icon));
            }
            return items;
        } }, null, null);
    }

    private void heroOptions() {
        if (current == null || isSpecial(current.pkg) || moving) return;
        appMenu(current);
    }

    private volatile long resumedAt;

    /** Only when we are the TV's Home does coming back to us mean "the Home button was just pressed". */
    private boolean isDefaultHome() {
        try {
            android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
            return ri != null && getPackageName().equals(ri.activityInfo.packageName);
        } catch (Throwable t) { return false; }
    }

    @Override protected void onResume() {
        try { Updater.afterUpdate(this); Updater.remind(this); Updater.check(this, false, null); } catch (Throwable ignored) { }
        resumedAt = android.os.SystemClock.uptimeMillis();
        super.onResume();
        if (header == null) return;                          // emergency screen is showing
        Theme.load(this);
        if (Safe.level(this) != appliedSafe || !look().equals(appliedLook)) { recreate(); return; }
        ControlService.ensureEnabled(this);
        Theme.onChange = new Runnable() { public void run() { applyLookLive(); } };
        ui.postDelayed(calm, 60000);                         // a full calm minute clears the crash counter
        refreshGreeting();
        header.start();
        statusTop.start();
        statusBottom.start();
        if (statusInputs != null) statusInputs.start();
        if (pager != null) { ui.removeCallbacks(pagerTick); ui.post(pagerTick); }
        loadApps();
    }

    @Override protected void onPause() {
        Theme.onChange = null;
        ui.removeCallbacks(calm);
        if (header == null) { super.onPause(); return; }
        if (ctxMenu != null) ctxMenu.dismissNow();
        if (moving) endMove(true);
        header.stop();
        statusTop.stop();
        statusBottom.stop();
        if (statusInputs != null) statusInputs.stop();
        ui.removeCallbacks(pagerTick);
        super.onPause();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i != null && i.hasExtra("perf")) { perf = i.getStringExtra("perf"); fill(); return; }
        if (CrashGuard.tripped(this)) { recreate(); return; }
        // Home pressed again: jump back to the top
        lastFocusPkg = null;
        View first = listApps.getChildCount() > 0 ? ((ViewGroup) listApps.getChildAt(0)).getChildAt(0) : null;
        if (first != null) { first.requestFocus(); reveal(first); }
    }

    @Override public void onBackPressed() {
        if (ctxMenu != null && ctxMenu.isOpen()) { ctxMenu.close(null); return; }
        if (moving) { endMove(false); return; }
        if (showHidden) { showHidden = false; fill(); return; }
        /* this is the home screen */
    }

    private final Runnable calm = new Runnable() { public void run() { CrashGuard.reset(HomeActivity.this); } };

    /** Shown instead of the normal screen after three crashes in two minutes: gives you a way out. */
    private void showEmergency() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        col.setBackgroundColor(Ds.BG);
        col.setPadding(px(80), px(40), px(80), px(40));
        TextView t = new TextView(this);
        t.setText("الواجهة تعطّلت عدة مرات");
        t.setTextColor(GOLD);
        t.setTypeface(Fonts.bold);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        t.setGravity(Gravity.CENTER);
        col.addView(t);
        TextView m = new TextView(this);
        m.setText("اختر وش تسوي. ما ضاع شي من تعديلاتك.\n" + CrashGuard.lastError(this));
        m.setTextColor(MUTED);
        m.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        m.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-2, -2);
        mp.topMargin = px(10);
        mp.bottomMargin = px(26);
        col.addView(m, mp);
        View first = emergencyButton(col, "إعادة المحاولة", BLUE, new Runnable() { public void run() { CrashGuard.reset(HomeActivity.this); recreate(); } });
        emergencyButton(col, "الرجوع لواجهة Google TV (زر Enable)", Ds.ACCENT, new Runnable() { public void run() { openGoogleTvPage(); } });
        emergencyButton(col, "استرجاع واجهة Google تلقائيًا", Ds.ACCENT, new Runnable() { public void run() {
            Notice.show(HomeActivity.this, Notice.WORKING, R.drawable.ic_home, Ds.ACCENT, "الشاشة الرئيسية", "جاري الاسترجاع…", null, null);
            HomeSwitch.restore(HomeActivity.this, new HomeSwitch.Result() { public void done(boolean ok, String message) {
                Notice.show(HomeActivity.this, ok ? Notice.DONE : Notice.FAIL, R.drawable.ic_home, ok ? Ds.ACCENT : Ds.DANGER, "الشاشة الرئيسية", message, null, null);
            } });
        } });
        emergencyButton(col, "الإعدادات", Ds.SURFACE3, new Runnable() { public void run() {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) { }
        } });
        setContentView(col);
        first.requestFocus();
    }

    private View emergencyButton(LinearLayout col, String text, final int color, final Runnable action) {
        final TextView b = new TextView(this);
        b.setText(text);
        b.setTextColor(Ds.TEXT);
        b.setTypeface(Fonts.bold);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        b.setGravity(Gravity.CENTER);
        b.setFocusable(true);
        b.setClickable(true);
        final GradientDrawable idle = new GradientDrawable();
        idle.setColor(color);
        idle.setCornerRadius(px(14));
        final GradientDrawable on = new GradientDrawable();
        on.setColor(color);
        on.setCornerRadius(px(14));
        on.setStroke(px(3), Ds.TEXT);
        b.setBackground(idle);
        b.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean f) { b.setBackground(f ? on : idle); }
        });
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { action.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(420), px(52));
        lp.topMargin = px(10);
        col.addView(b, lp);
        return b;
    }

    /** Opens Google TV's launcher page in Settings - it has the Enable button once it is disabled. */
    private void openGoogleTvPage() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:com.google.android.apps.tv.launcherx"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) { }
        }
    }

    private int px(float dp) { return Math.round(dp * dn); }

    // ---- saved layout -----------------------------------------------------------------------

    private void loadHidden() {
        hidden.clear();
        String s = prefs.getString("hidden", "");
        if (s.length() > 0) hidden.addAll(Arrays.asList(s.split(",")));
    }

    private void saveHidden() {
        prefs.edit().putString("hidden", TextUtils.join(",", hidden)).apply();
        LayoutBackup.export(this);
    }

    private void loadNames() {
        custom.clear();
        try {
            JSONObject o = new JSONObject(prefs.getString("names", "{}"));
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) { String k = it.next(); custom.put(k, o.optString(k)); }
        } catch (Throwable ignored) { }
    }

    private void saveNames() {
        JSONObject o = new JSONObject();
        try { for (Map.Entry<String, String> e : custom.entrySet()) o.put(e.getKey(), e.getValue()); } catch (Throwable ignored) { }
        prefs.edit().putString("names", o.toString()).apply();
        LayoutBackup.export(this);
    }

    private String nameOf(App a) {
        String c = custom.get(a.pkg);
        return c != null && c.length() > 0 ? c : a.label;
    }

    private void saveOrder() {
        List<String> p = new ArrayList<String>();
        for (App a : all) p.add(a.pkg);
        prefs.edit().putString("order", TextUtils.join(",", p)).apply();
        LayoutBackup.export(this);
    }

    private void sortApps(List<App> list) {
        String saved = prefs.getString("order", "");
        final List<String> order = saved.length() == 0 ? new ArrayList<String>() : Arrays.asList(saved.split(","));
        Collections.sort(list, new Comparator<App>() {
            public int compare(App x, App y) {
                int ox = order.indexOf(x.pkg), oy = order.indexOf(y.pkg);
                if (ox >= 0 && oy >= 0) return ox - oy;
                if (ox >= 0) return -1;     // apps you have placed come first
                if (oy >= 0) return 1;
                int ix = PRESET.indexOf(x.pkg), iy = PRESET.indexOf(y.pkg);
                if (ix < 0) ix = 999;
                if (iy < 0) iy = 999;
                return ix != iy ? ix - iy : x.label.compareToIgnoreCase(y.label);
            }
        });
    }

    // an app can be moved by hand between the three groups (apps / TV tools / the maker's apps); the choice is remembered
    private final java.util.Set<String> forceTools = new java.util.HashSet<String>(), forceApps = new java.util.HashSet<String>();

    private void loadGroups() {
        forceTools.clear();
        forceApps.clear();
        for (String kv : prefs.getString("grp", "").split(",")) {
            int i = kv.lastIndexOf('=');
            if (i <= 0) continue;
            (kv.charAt(i + 1) == 't' ? forceTools : forceApps).add(kv.substring(0, i));
        }
    }

    private void saveGroups() {
        StringBuilder sb = new StringBuilder();
        for (String p : forceTools) sb.append(p).append("=t,");
        for (String p : forceApps) sb.append(p).append("=a,");
        prefs.edit().putString("grp", sb.toString()).apply();
        LayoutBackup.export(this);
    }

    private boolean isVendor(String pkg) { return vendorPrefix != null && pkg.startsWith(vendorPrefix) && !forceTools.contains(pkg) && !forceApps.contains(pkg); }

    private boolean isTool(String pkg) {
        if (forceTools.contains(pkg)) return true;
        if (forceApps.contains(pkg)) return false;
        return isSystemTool(pkg);
    }

    private static boolean isSystemTool(String pkg) {
        for (String p : TOOL_PREFIXES) if (pkg.startsWith(p)) return true;
        return false;
    }

    // ---- apps -------------------------------------------------------------------------------

    private void loadApps() {
        if (loading) return;
        loading = true;
        final Context c = this;
        new Thread(new Runnable() {
            public void run() {
                final List<App> list = new ArrayList<App>();
                try {
                    PackageManager pm = c.getPackageManager();
                    Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
                    for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
                        if (ri.activityInfo.packageName.equals(c.getPackageName())) continue;
                        App a = new App();
                        a.pkg = ri.activityInfo.packageName;
                        a.cn = new ComponentName(a.pkg, ri.activityInfo.name);
                        a.label = String.valueOf(ri.loadLabel(pm));
                        a.banner = ri.activityInfo.loadBanner(pm);
                        a.icon = ri.loadIcon(pm);
                        a.system = (ri.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                        list.add(a);
                    }
                    sortApps(list);
                    int tw = tileDp(c);
                    for (App a : list) a.tile = makeTile(a, px(tw), px(tw * 9 / 16f));
                } catch (Throwable ignored) { }
                final StringBuilder sg = new StringBuilder();
                for (App x : list) sg.append(x.pkg).append(',');
                ui.post(new Runnable() {
                    public void run() {
                        loading = false;
                        if (moving) return;
                        String sig = sg.toString();
                        boolean same = sig.equals(sigApps) && listApps.getChildCount() > 0;
                        sigApps = sig;
                        all = list;
                        if (!same) fill();                // unchanged list: keep the screen (no flicker, no work)
                    }
                });
            }
        }).start();
    }

    /** The apps you open most come first: how often, with a bonus for the last days (the dock follows you). */
    private List<App> smartOrder(List<App> list) {
        final android.content.SharedPreferences st = getSharedPreferences("stats", MODE_PRIVATE);
        final long now = System.currentTimeMillis();
        List<App> out = new ArrayList<App>(list);
        final Map<String, Double> score = new java.util.HashMap<String, Double>();
        for (App a : list) {
            double s = st.getInt(a.pkg + "#n", 0);
            long t = st.getLong(a.pkg + "#t", 0);
            long age = now - t;
            if (t > 0) s += age < 2L * 86400000 ? 8 : age < 7L * 86400000 ? 4 : age < 30L * 86400000 ? 1 : 0;
            score.put(a.pkg, s);
        }
        Collections.sort(out, new Comparator<App>() {
            public int compare(App x, App y) { return Double.compare(score.get(y.pkg), score.get(x.pkg)); }      // stable: ties keep your order
        });
        return out;
    }

    private List<App> visible() {
        List<App> v = new ArrayList<App>();
        for (App a : all) if (showHidden || !hidden.contains(a.pkg)) v.add(a);
        return v;
    }

    private List<App> group(boolean tools) {
        List<App> g = new ArrayList<App>();
        for (App a : visible()) if (!isVendor(a.pkg) && isTool(a.pkg) == tools) g.add(a);
        return g;
    }

    private List<App> vendorGroup() {
        List<App> g = new ArrayList<App>();
        for (App a : visible()) if (isVendor(a.pkg)) g.add(a);
        return g;
    }

    private void fill() {
        View f = getCurrentFocus();
        String want = f != null && f.getTag() instanceof String ? (String) f.getTag() : lastFocusPkg;
        if (moving) want = movingPkg;
        if (want == null && current != null) want = current.pkg;
        final int scrollApps = rowApps.getScrollX(), scrollTools = rowTools.getScrollX();

        listApps.removeAllViews();
        listTools.removeAllViews();
        if (listVendor != null) listVendor.removeAllViews();
        tiles.clear();
        List<App> mine = group(false);
        appsCount.setText(String.valueOf(mine.size()));
        List<App> rest = new ArrayList<App>();
        if (Theme.calm) {                                      // poster: five favourites in the dock, the rest on page two
            List<App> dock = new ArrayList<App>();
            List<App> src = Theme.smartDock ? smartOrder(mine) : mine;
            for (App a : src) { if (dock.size() >= 5) break; dock.add(a); }
            for (App a : mine) if (!dock.contains(a)) rest.add(a);
            App all = new App();
            all.pkg = ALL;
            all.label = "كل التطبيقات";
            dock.add(all);
            mine = dock;
        } else if (hidden.size() > 0) {
            App t = new App();
            t.pkg = HIDDEN;
            t.label = showHidden ? "إخفاء المخفية" : "المخفية (" + hidden.size() + ")";
            mine.add(t);
        }
        rowScale = 1f;
        for (App a : mine) listApps.addView(tile(a));
        List<App> tools = group(true);
        rowScale = 1f;
        List<App> mk = listVendor != null ? vendorGroup() : new ArrayList<App>();
        if (Theme.calm) {                                      // poster page two
            listMore.removeAllViews();
            compact = true;
            for (App a : rest) listMore.addView(tile(a));
            for (App a : tools) listTools.addView(tile(a));
            if (listVendor != null) for (App a : mk) listVendor.addView(tile(a));
            compact = false;
            rowScale = 1f;
            moreLabel.setVisibility(rest.isEmpty() ? View.GONE : View.VISIBLE);
            rowMore.setVisibility(rest.isEmpty() ? View.GONE : View.VISIBLE);
            toolsLabel.setVisibility(tools.isEmpty() ? View.GONE : View.VISIBLE);
            rowTools.setVisibility(tools.isEmpty() ? View.GONE : View.VISIBLE);
            if (listVendor != null) { vendorLabel.setVisibility(mk.isEmpty() ? View.GONE : View.VISIBLE); rowVendor.setVisibility(mk.isEmpty() ? View.GONE : View.VISIBLE); }
        } else {
            for (App a : tools) listTools.addView(tile(a));
            rowTools.setVisibility(tools.isEmpty() ? View.GONE : View.VISIBLE);
            toolsLabel.setVisibility(tools.isEmpty() ? View.GONE : View.VISIBLE);
            if (listVendor != null) {
                for (App a : mk) listVendor.addView(tile(a));
                vendorLabel.setVisibility(mk.isEmpty() ? View.GONE : View.VISIBLE);
                rowVendor.setVisibility(mk.isEmpty() ? View.GONE : View.VISIBLE);
            }
        }

        View target = want == null ? null : tiles.get(want);
        if (target == null && listApps.getChildCount() > 0) target = ((ViewGroup) listApps.getChildAt(0)).getChildAt(0);
        heroShown = null;                      // the grid was rebuilt: show the hero again for the focused tile
        if (target != null) { target.requestFocus(); reveal(target); }
    }

    /** Draws the app's banner (or its icon on a plain card) at the exact tile size with rounded corners. */
    private Bitmap makeTile(App a, int w, int h) {
        try {
            Bitmap src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas sc = new Canvas(src);
            sc.drawColor(Ds.SURFACE);
            Drawable d = a.banner != null ? a.banner : a.icon;
            if (isSettingsApp(a.pkg)) {                                  // the system's own picture is a flat grey slab: draw a tidy card instead
                drawSettingsTile(sc, w, h, a.label);
                d = null;
            }
            if (d != null) {
                int dw = d.getIntrinsicWidth(), dh = d.getIntrinsicHeight();
                if (dw <= 0 || dh <= 0) { dw = w; dh = h; }
                int padX = a.banner != null ? 0 : px(14), padY = a.banner != null ? 0 : px(9);
                float k = a.banner != null ? Math.max((float) w / dw, (float) h / dh)
                        : Math.min((float) (w - 2 * padX) / dw, (float) (h - 2 * padY) / dh);
                int tw = Math.round(dw * k), th = Math.round(dh * k);
                int l = (w - tw) / 2, t = (h - th) / 2;
                if (d instanceof android.graphics.drawable.BitmapDrawable && ((android.graphics.drawable.BitmapDrawable) d).getBitmap() != null) {
                    Bitmap b = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
                    while (b.getWidth() > tw * 2 && b.getHeight() > th * 2) b = Bitmap.createScaledBitmap(b, b.getWidth() / 2, b.getHeight() / 2, true);   // gentle downscale
                    Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
                    sc.drawBitmap(b, null, new android.graphics.Rect(l, t, l + tw, t + th), bp);
                } else {
                    d.setBounds(l, t, l + tw, t + th);
                    d.draw(sc);
                }
            }
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            p.setShader(new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            new Canvas(out).drawRoundRect(0, 0, w, h, px(Theme.calm ? 16 : 14), px(Theme.calm ? 16 : 14), p);
            src.recycle();
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isSettingsApp(String pkg) { return "com.android.tv.settings".equals(pkg) || "com.android.settings".equals(pkg); }

    /** A dark card with a clear gear in the theme's accent and the name under it. */
    private void drawSettingsTile(Canvas c, int w, int h, String label) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, w, h, Ds.SURFACE2, Ds.SURFACE, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        Drawable gear = getResources().getDrawable(R.drawable.ic_gear, null).mutate();
        gear.setColorFilter(Theme.accent, android.graphics.PorterDuff.Mode.SRC_IN);
        int gs = Math.round(h * 0.40f);
        int gl = (w - gs) / 2, gt = Math.round(h * 0.14f);
        gear.setBounds(gl, gt, gl + gs, gt + gs);
        gear.draw(c);
        p.setColor(Ds.TEXT);
        p.setTypeface(Fonts.bold);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(Math.max(px(12), Math.round(h * 0.15f)));
        c.drawText(label, w / 2f, h - Math.round(h * 0.16f), p);
    }

    private View tile(final App a) {
        final boolean special = isSpecial(a.pkg);
        final boolean dim = !special && hidden.contains(a.pkg);
        final boolean isMoving = moving && a.pkg.equals(movingPkg);
        final int tw = tileDp(this);
        final int w = px(tw), h = px(tw * 9 / 16f);

        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setClipChildren(false);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        if (Theme.clean) cl.setMargins(px(9), px(7), px(9), px(7));        // room for the focus frame between rows
        else cl.setMargins(px(7), px(Safe.level(this) == 0 ? 2 : 0), px(7), px(Safe.level(this) == 0 ? 2 : 0));
        cell.setLayoutParams(cl);

        final FrameLayout t = new FrameLayout(this);
        t.setFocusable(true);
        t.setClickable(true);
        t.setTag(a.pkg);
        t.setAlpha(dim ? 0.4f : 1f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ds.SURFACE);
        bg.setCornerRadius(px(Theme.calm ? 16 : 14));
        if (a.tile == null) {          // no prepared picture: fall back to clipping the live drawable
            t.setBackground(bg);
            t.setClipToOutline(true);
            t.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), px(Theme.calm ? 16 : 14)); }
            });
        }

        if (special) {
            GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Ds.SURFACE2, Ds.SURFACE});
            sg.setCornerRadius(px(Theme.calm ? 16 : 14));
            t.setBackground(sg);
            if (ALL.equals(a.pkg)) {
                ImageView gi = new ImageView(this);
                gi.setImageResource(R.drawable.ic_apps);
                gi.setColorFilter(Ds.TEXT2);
                int gp = px(Math.round(tw * 9 / 16f * 0.3f));
                gi.setPadding(gp, gp, gp, gp);
                t.addView(gi, new FrameLayout.LayoutParams(-1, -1));
            }
            TextView g = new TextView(this);
            g.setText(ALL.equals(a.pkg) ? "" : showHidden ? "رجوع" : hidden.size() + " مخفية");
            g.setTextColor(Ds.TEXT);
            g.setTypeface(Fonts.bold);
            g.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            g.setGravity(Gravity.CENTER);
            t.addView(g, new FrameLayout.LayoutParams(-1, -1));
        } else if (a.tile != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(a.tile);
            iv.setScaleType(ImageView.ScaleType.FIT_XY);
            t.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        } else {
            ImageView iv = new ImageView(this);
            if (a.banner != null) {
                iv.setImageDrawable(a.banner);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            } else {
                iv.setImageDrawable(a.icon);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setPadding(px(14), px(9), px(14), px(9));
            }
            t.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        }

        final GradientDrawable ring = new GradientDrawable();   // drawn over the tile, never changes its size
        ring.setColor(0);
        ring.setCornerRadius(px(Theme.calm ? 16 : 14));
        ring.setStroke(px(2.5f), isMoving ? (Theme.calm ? Ds.ACCENT : GOLD) : Ds.TEXT);
        ring.setAlpha(isMoving ? 255 : 0);
        final android.graphics.drawable.Drawable fgd = Theme.clean && !isMoving ? focusFrame()
                : new android.graphics.drawable.InsetDrawable(ring, Math.round(3 * getResources().getDisplayMetrics().density));
        fgd.setAlpha(isMoving ? 255 : 0);
        t.setForeground(fgd);
        if (isMoving) { t.setScaleX(1.15f); t.setScaleY(1.15f); t.setElevation(px(12)); }
        cell.addView(t, new LinearLayout.LayoutParams(w, h));
        if (compact && !special) {                                  // page two: the name under the tile
            TextView nm = text(11.5f, Ds.TEXT2, false);
            nm.setText(nameOf(a));
            nm.setGravity(Gravity.CENTER);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(w, -2);
            nl.topMargin = px(6);
            cell.addView(nm, nl);
        }

        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                if (f) {
                    String prev = lastFocusPkg;
                    lastFocusPkg = a.pkg;
                    boolean arrow = lastKeyCode == KeyEvent.KEYCODE_DPAD_RIGHT || lastKeyCode == KeyEvent.KEYCODE_DPAD_LEFT;
                    if (prev != null && !prev.equals(a.pkg) && arrow && android.os.SystemClock.uptimeMillis() - lastKeyAt < 300) {
                        t.playSoundEffect(lastKeyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                                ? android.view.SoundEffectConstants.NAVIGATION_RIGHT : android.view.SoundEffectConstants.NAVIGATION_LEFT);
                    }
                }
                if (moving && a.pkg.equals(movingPkg)) { reveal(t); if (Theme.calm) snapPage(t); return; }
                float zoom = Theme.calm ? Ds.ZOOM : Theme.clean ? 1.06f : 1.08f;
                if (!perf.contains("nozoom")) t.animate().scaleX(f ? zoom : 1f).scaleY(f ? zoom : 1f).setDuration(140).start();
                fgd.setAlpha(f ? 255 : 0);
                if (Theme.clean) ((View) t.getParent()).setTranslationZ(f ? px(6) : 0);          // the framed tile draws above its neighbours
                if (f) { showHero(a, special); reveal(t); if (Theme.calm) snapPage(t); }
            }
        });
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (moving) { endMove(true); return; }
                if (ALL.equals(a.pkg)) scrollToMore();
                else if (HIDDEN.equals(a.pkg)) { showHidden = !showHidden; fill(); }
                else launch(a);
            }
        });
        if (!special) {
            t.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    if (!moving) appMenu(a);
                    return true;
                }
            });
        }
        tiles.put(a.pkg, t);
        return cell;
    }

    /** The clean layout's focus frame: a crisp ring in the theme's accent, a few dp outside the tile, over a faint wider halo. */
    private android.graphics.drawable.Drawable focusFrame() {
        GradientDrawable halo = new GradientDrawable();
        halo.setColor(0);
        halo.setCornerRadius(px(22));
        halo.setStroke(px(5), (Theme.accent & 0x00FFFFFF) | 0x38000000);
        GradientDrawable crisp = new GradientDrawable();
        crisp.setColor(0);
        crisp.setCornerRadius(px(18));
        crisp.setStroke(px(2.5f), (Theme.accent & 0x00FFFFFF) | 0xFF000000);
        android.graphics.drawable.LayerDrawable l = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{halo, crisp});
        l.setLayerInset(0, -px(7), -px(7), -px(7), -px(7));
        l.setLayerInset(1, -px(3.5f), -px(3.5f), -px(3.5f), -px(3.5f));
        return l;
    }

    // ---- the hero ---------------------------------------------------------------------------

    /** Scrolls the tile's row so the tile is fully visible (works for the right-to-left rows). */
    private void reveal(final View tile) {
        tile.post(new Runnable() {
            public void run() {
                View cell = (View) tile.getParent();
                if (cell == null || !(cell.getParent() instanceof LinearLayout)) return;
                LinearLayout list = (LinearLayout) cell.getParent();
                HorizontalScrollView hs = (HorizontalScrollView) list.getParent();
                android.graphics.Rect r = new android.graphics.Rect(0, 0, cell.getWidth(), cell.getHeight());
                list.offsetDescendantRectToMyCoords(cell, r);
                r.inset(-px(16), 0);
                hs.requestChildRectangleOnScreen(list, r, true);
            }
        });
    }

    /** Colour and artwork of the focused app (runs once the focus has settled). */
    private void applyArtwork() {
        final App a = pendingArtApp;
        watermark.animate().cancel();
        final float travel = heroDir * px(26);
        Drawable art = a == null ? null : (a.banner != null ? a.banner : a.icon);
        if (perf.contains("nowm") || Theme.clean || Theme.calm) art = null;       // calm: the hero text and the match card carry the space, no watermark picture
        if (perf.contains("noamb") && a != null) { /* keep the colour still */ } else if (a != null) ambient.follow(a.pkg, art);
        if (art != null && art.getConstantState() != null) {
            positionWatermark();
            watermark.setImageDrawable(art.getConstantState().newDrawable().mutate());
            GradientDrawable rim = new GradientDrawable();           // a thin light in the app's own colour around the card
            rim.setColor(0);
            rim.setCornerRadius(px(30));
            int c = ambient.currentColor();
            rim.setStroke(px(1), (c & 0x00FFFFFF) | 0x66000000);
            watermark.setForeground(rim);
            watermark.setAlpha(0f);
            watermark.setScaleX(0.94f);
            watermark.setScaleY(0.94f);
            watermark.setTranslationX(travel);                        // arrives from the side you are moving towards
            watermark.animate().alpha(0.34f).scaleX(1f).scaleY(1f).translationX(0f).setDuration(280)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
        } else {
            watermark.animate().alpha(0f).setDuration(140).start();
        }
    }

    /**
     * Centres the artwork exactly: vertically in the free band between the top pills and the "Apps" title
     * (equal space above and below), horizontally on the next-match pill's centre line.
     */
    private void positionWatermark() {
        if (appsHeadView == null || watermarkLp == null || header == null) return;
        int[] a = new int[2], r = new int[2], m = new int[2];
        appsHeadView.getLocationInWindow(a);
        rootView.getLocationInWindow(r);
        header.getLocationInWindow(m);
        if (appsHeadView.getHeight() == 0 || header.getHeight() == 0) return;     // not laid out yet: keep the previous box
        int bandTop = m[1] - r[1] + header.getHeight();                           // bottom of the clock block
        int bandBottom = a[1] - r[1];                                              // top of the "Apps" title
        int pad = px(14);
        int hgt = Math.max(px(100), Math.min(px(200), bandBottom - bandTop - 2 * pad));
        int wdt = Math.round(hgt * 16f / 9f);
        int right = rootView.getWidth() - Safe.h(this);
        int left = Math.max(Safe.h(this), right - wdt - px(30));                  // on the right, opposite the name
        watermarkLp.gravity = Gravity.LEFT | Gravity.TOP;
        watermarkLp.leftMargin = left;
        watermarkLp.rightMargin = 0;
        watermarkLp.topMargin = bandTop + (bandBottom - bandTop - hgt) / 2;
        watermarkLp.width = wdt;
        watermarkLp.height = hgt;
        watermark.setLayoutParams(watermarkLp);
    }

    private static String ago(long t) {
        long m = Math.max(0, (System.currentTimeMillis() - t) / 60000);
        if (m < 2) return "قبل لحظات";
        if (m < 60) return "قبل " + m + " دقيقة";
        long h = m / 60;
        if (h < 24) return h == 1 ? "قبل ساعة" : h == 2 ? "قبل ساعتين" : "قبل " + h + " ساعات";
        long d = h / 24;
        return d == 1 ? "أمس" : d == 2 ? "قبل يومين" : "قبل " + d + " أيام";
    }

    private void showHero(final App a, boolean special) {
        current = a;
        if (heroBtns != null && !sceneFocused) heroBtns.setVisibility(Theme.clean || Theme.calm ? View.GONE : View.VISIBLE);
        String name = special ? a.label : nameOf(a);
        String sub;
        if (special && ALL.equals(a.pkg)) sub = "المزيد من التطبيقات والأدوات والمداخل · اضغط ↓";
        else if (special) sub = showHidden ? "اضغط OK للرجوع" : "تطبيقات أخفيتها · اضغط OK لإظهارها";
        else if (custom.containsKey(a.pkg) && !custom.get(a.pkg).equals(a.label)) sub = "الاسم الأصلي: " + a.label;
        else sub = a.system ? "تطبيق نظام" : "تطبيق";
        if (!special) {                                   // what the launcher itself knows: when you last opened it
            long t = getSharedPreferences("stats", MODE_PRIVATE).getLong(a.pkg + "#t", 0);
            int n = getSharedPreferences("stats", MODE_PRIVATE).getInt(a.pkg + "#n", 0);
            if (t > 0) sub += "  ·  آخر فتح " + ago(t) + (n > 2 ? "  ·  " + n + " مرة" : "");
        }
        if (a.pkg.equals(heroShown)) { heroSub.setText(sub); return; }
        heroShown = a.pkg;

        // fast scrolling (key held down): text switches instantly and the heavy visuals wait for the focus to settle
        View tv0 = tiles.get(a.pkg);
        if (tv0 != null && tv0.getParent() instanceof ViewGroup && ((View) tv0.getParent()).getParent() instanceof LinearLayout) {
            int idx = ((LinearLayout) ((View) tv0.getParent()).getParent()).indexOfChild((View) tv0.getParent());
            if (heroIndex >= 0 && idx != heroIndex) heroDir = idx > heroIndex ? 1 : -1;
            heroIndex = idx;
        }
        long now = android.os.SystemClock.uptimeMillis();
        final boolean fast = now - lastHeroAt < 130;
        lastHeroAt = now;
        pendingArtApp = special ? null : a;
        ui.removeCallbacks(applyArt);
        if (special) { ambient.setGlow(Theme.glow); applyArtwork(); } else ui.postDelayed(applyArt, fast ? 150 : 40);

        heroName.animate().cancel();
        heroSub.animate().cancel();
        heroName.setText(name);
        heroSub.setText(sub);
        if (fast || perf.contains("notext")) {
            heroName.setAlpha(1f); heroName.setTranslationX(0f);
            heroSub.setAlpha(1f); heroSub.setTranslationX(0f);
        } else {
            heroName.setAlpha(0f);
            heroSub.setAlpha(0f);
            heroName.setTranslationX(px(14) * heroDir);
            heroSub.setTranslationX(px(14) * heroDir);
            heroName.animate().alpha(1f).translationX(0f).setDuration(200).start();
            heroSub.animate().alpha(1f).translationX(0f).setStartDelay(40).setDuration(200).start();
        }
        ((TextView) ((ViewGroup) btnOpen).getChildAt(0)).setText(ALL.equals(a.pkg) ? "فتح" : special && showHidden ? "رجوع" : special ? "إظهار" : "فتح");
        btnOpts.setVisibility(special ? View.GONE : View.VISIBLE);
    }

    // ---- menu / move / rename / hide / uninstall --------------------------------------------

    private void appMenu(final App a) {
        final boolean isHidden = hidden.contains(a.pkg);
        final View tile = tiles.get(a.pkg);
        if (tile == null) return;
        java.util.List<Sheet.Item> items = Sheet.list();
        final boolean smartApp = Theme.calm && Theme.smartDock && !isTool(a.pkg) && !isVendor(a.pkg);
        if (!smartApp) items.add(Sheet.Item.of(Theme.calm ? "ترتيب" : "نقل", R.drawable.ic_move, new Runnable() { public void run() { startMove(a); } }));
        final boolean inApps = !isTool(a.pkg) && !isVendor(a.pkg);
        if (!inApps) items.add(Sheet.Item.of("نقل إلى التطبيقات", R.drawable.ic_apps, new Runnable() { public void run() { regroup(a, "a"); } }));
        if (isVendor(a.pkg) || inApps) items.add(Sheet.Item.of("نقل إلى أدوات التلفزيون", R.drawable.ic_tv, new Runnable() { public void run() { regroup(a, "t"); } }));
        items.add(Sheet.Item.of("إعادة تسمية", R.drawable.ic_edit, new Runnable() { public void run() { rename(a); } }));
        items.add(Sheet.Item.of(isHidden ? "إظهار" : "إخفاء", isHidden ? R.drawable.ic_eye : R.drawable.ic_eye_off,
                new Runnable() { public void run() {
                    if (hidden.contains(a.pkg)) hidden.remove(a.pkg); else hidden.add(a.pkg);
                    saveHidden();
                    if (hidden.isEmpty()) showHidden = false;
                    lastFocusPkg = null;
                    fill();
                } }));
        if (a.system) {
            items.add(Sheet.Item.of("معلومات التطبيق", R.drawable.ic_info, new Runnable() { public void run() { appDetails(a.pkg); } }));
        } else {
            items.add(Sheet.Item.of("حذف", R.drawable.ic_trash, new Runnable() { public void run() { uninstall(a.pkg); } }).danger());
        }
        // the lifted copy of the tile
        ImageView iv = new ImageView(this);
        if (a.banner != null && a.banner.getConstantState() != null) {
            iv.setImageDrawable(a.banner.getConstantState().newDrawable().mutate());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        } else {
            iv.setImageDrawable(a.icon);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setPadding(px(14), px(9), px(14), px(9));
        }
        ctxMenu.show(tile, iv, nameOf(a), items, new Runnable() {
            public void run() {
                View t = tiles.get(a.pkg);
                if (t != null) t.requestFocus();
            }
        });
    }

    // ---- lights scenes: round buttons under the hero name ------------------------------------

    /** One round button: its name, what it does, its glyph, and the lights it sets. */
    private static final class Scene { String title, desc; int icon; Lights.Routine r = new Lights.Routine(); }

    private static void act(Scene s, Lights.Dev d, Lights.Gang g, boolean on) {
        Lights.Action a = new Lights.Action();
        a.dev = d.id;
        a.dp = g.dp;
        a.on = on;
        s.r.actions.add(a);
    }

    private static Scene scene(String title, String desc, int icon) {
        Scene s = new Scene();
        s.title = title;
        s.desc = desc;
        s.icon = icon;
        s.r.name = title;
        return s;
    }

    /**
     * The four scenes, worked out from your own switches: "bright" switches everything on except the yellow bulb, "calm"
     * leaves only the small lights on, "sleep" switches everything off but the yellow bulb, "all off" really switches
     * everything off.
     */
    private List<Scene> scenes() {
        Scene bright = scene("مضيء", "يشغّل كل اللمبات ما عدا الصفراء", R.drawable.ic_sun);
        Scene calm = scene("هادئ", "اللمبات الصغيرة فقط، وكل الباقي مطفأ", R.drawable.ic_moon);
        Scene sleep = scene("نوم", "يطفئ كل شيء ويبقي الصفراء فقط", R.drawable.ic_bed);
        Scene off = scene("إطفاء الكل", "يطفئ كل اللمبات حتى الصفراء", R.drawable.ic_power);
        for (Lights.Dev d : Lights.devices(this)) {
            for (Lights.Gang g : d.gangs) {
                boolean small = g.name != null && g.name.contains("صغير");
                if (!g.manual) act(bright, d, g, true);       // the yellow bulb is never switched on by this one
                act(calm, d, g, small);
                act(sleep, d, g, g.manual);              // the manual (yellow) bulb is the one that stays on
                act(off, d, g, false);
            }
        }
        List<Scene> out = new ArrayList<Scene>();
        out.add(bright);
        out.add(calm);
        out.add(sleep);
        out.add(off);
        return out;
    }

    private void buildScenes() {
        scenesRow.removeAllViews();
        if (!Registry.show(this, "lights")) { scenesRow.setVisibility(View.GONE); return; }
        scenesRow.setVisibility(View.VISIBLE);
        List<Scene> rs = scenes();
        for (int i = 0; i < rs.size(); i++) {
            final Scene sc = rs.get(i);
            if (sc.r.actions.isEmpty()) continue;
            final Lights.Routine r = sc.r;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setClipChildren(false);
            final FrameLayout disc = new FrameLayout(this);
            disc.setFocusable(true);
            disc.setClickable(true);
            final GradientDrawable idle = new GradientDrawable();
            idle.setShape(GradientDrawable.OVAL);
            idle.setColor(Ds.SURFACE);
            final GradientDrawable lit = new GradientDrawable();
            lit.setShape(GradientDrawable.OVAL);
            lit.setColor(Ds.TEXT);
            disc.setBackground(idle);
            final ImageView ic = new ImageView(this);
            ic.setImageResource(sc.icon);
            ic.setColorFilter(Ds.ICON, android.graphics.PorterDuff.Mode.SRC_IN);
            disc.addView(ic, new FrameLayout.LayoutParams(px(21), px(21), Gravity.CENTER));
            final String title = sc.title, desc = sc.desc;
            final TextView lab = text(11, Ds.TEXT2, false);
            lab.setText(title);
            lab.setGravity(Gravity.CENTER);
            lab.setSingleLine(true);
            disc.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean f) {
                    disc.setBackground(f ? lit : idle);
                    ic.setColorFilter(f ? Ds.BG : Ds.ICON, android.graphics.PorterDuff.Mode.SRC_IN);
                    lab.setTextColor(f ? Ds.TEXT : Ds.TEXT2);
                    disc.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(Ds.MS).start();
                    if (f) showScene(title, desc);
                    else ui.post(new Runnable() { public void run() { restoreHero(); } });
                }
            });
            disc.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Lights.run(HomeActivity.this, r, new Lights.Done() { public void onDone(String error) { statusBottom.start(); } });
                }
            });
            cell.addView(disc, new LinearLayout.LayoutParams(px(42), px(42)));
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
            ll.topMargin = px(3);
            cell.addView(lab, ll);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(px(64), -2);
            cl.setMarginEnd(px(6));
            scenesRow.addView(cell, cl);
        }
        if (scenesRow.getChildCount() == 0) scenesRow.setVisibility(View.GONE);
    }

    private boolean sceneFocused;

    /** The hero text turns into the scene's name and what it does while a scene button has focus. */
    private void showScene(String title, String desc) {
        sceneFocused = true;
        heroShown = null;
        heroGreet.setText("مشهد الإضاءة");
        heroName.animate().cancel();
        heroName.setAlpha(1f);
        heroName.setTranslationX(0f);
        heroName.setText(title);
        heroSub.setAlpha(1f);
        heroSub.setTranslationX(0f);
        heroSub.setText(desc + "  ·  اضغط OK");
        if (!Theme.calm) heroBtns.setVisibility(View.INVISIBLE);
    }

    /** Focus left the scenes: the hero goes back to the app under the focus. */
    private void restoreHero() {
        View f = getCurrentFocus();
        boolean inScenes = false;
        for (View p = f; p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null) if (p == scenesRow) inScenes = true;
        if (inScenes) return;
        sceneFocused = false;
        if (!Theme.calm) heroBtns.setVisibility(View.VISIBLE);
        if (Theme.calm) heroGreet.setText("تابع من حيث توقفت");
        if (current != null) { heroShown = null; showHero(current, isSpecial(current.pkg)); }
    }

    /** Moves an app to another group: "a" = apps, "t" = TV tools. */
    private void regroup(App a, String to) {
        forceTools.remove(a.pkg);
        forceApps.remove(a.pkg);
        (to.equals("t") ? forceTools : forceApps).add(a.pkg);
        saveGroups();
        lastFocusPkg = a.pkg;
        Notice.toast(this, to.equals("t") ? "انتقل «" + nameOf(a) + "» إلى أدوات التلفزيون" : "انتقل «" + nameOf(a) + "» إلى التطبيقات");
        fill();
    }

    private void rename(final App a) {
        RenameDialog.show(this, nameOf(a), a.label, new RenameDialog.Callback() {
            @Override public void onName(String name) {
                if (name == null || name.trim().length() == 0 || name.trim().equals(a.label)) custom.remove(a.pkg);
                else custom.put(a.pkg, name.trim());
                saveNames();
                lastFocusPkg = a.pkg;
                fill();
            }
        });
    }

    private void startMove(App a) {
        if (hidden.contains(a.pkg) && !showHidden) return;
        moveBackup = new ArrayList<App>(all);
        moving = true;
        movingPkg = a.pkg;
        showMoveHint(true);
        fill();
    }

    /** {@code save}: keep the new order; otherwise put the old one back. */
    private void endMove(boolean save) {
        moving = false;
        movingPkg = null;
        if (save) saveOrder();
        else if (moveBackup != null) all = moveBackup;
        moveBackup = null;
        showMoveHint(false);
        fill();
    }

    /** One quiet bar that says what the arrow keys do while arranging. */
    private void showMoveHint(boolean on) {
        if (moveHint == null) {
            moveHint = text(14, Ds.TEXT, true);
            moveHint.setText("ترتيب التطبيقات   ·   الأسهم للتحريك   ·   OK للتثبيت   ·   رجوع للإلغاء");
            moveHint.setGravity(Gravity.CENTER);
            moveHint.setPadding(px(22), px(11), px(22), px(11));
            GradientDrawable g = new GradientDrawable();
            g.setColor(Ds.SURFACE2);
            g.setCornerRadius(px(24));
            g.setStroke(Math.max(1, px(1)), Ds.ACCENT);
            moveHint.setBackground(g);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            lp.bottomMargin = Safe.v(this) + px(2);
            moveHint.setElevation(px(8));
            rootView.addView(moveHint, lp);
        }
        moveHint.setVisibility(on ? View.VISIBLE : View.GONE);
        if (hintView != null) hintView.setAlpha(on ? 0f : 1f);
    }

    /**
     * Where the app goes for an arrow key, as a position in its own list. The poster's apps are one sequence: the first
     * five sit in the dock and the rest wrap in rows of six on page two, so Down from the dock lands on page two and
     * Up from its first row climbs back. The other lists are plain rows of six.
     */
    private static int moveTarget(int i, int n, int k, boolean dockFirst) {
        final int D = dockFirst ? 5 : 0, C = 7;
        if (dockFirst && i < D) {
            if (k == KeyEvent.KEYCODE_DPAD_RIGHT) return i + 1 < D && i + 1 < n ? i + 1 : i;
            if (k == KeyEvent.KEYCODE_DPAD_LEFT) return i > 0 ? i - 1 : i;
            if (k == KeyEvent.KEYCODE_DPAD_DOWN) return n > D ? Math.min(D + i, n - 1) : i;
            return i;
        }
        int r = i - D, col = r % C;
        if (k == KeyEvent.KEYCODE_DPAD_RIGHT) return col < C - 1 && i + 1 < n ? i + 1 : i;
        if (k == KeyEvent.KEYCODE_DPAD_LEFT) return col > 0 ? i - 1 : i;
        if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (i + C < n) return i + C;
            int lastRow = (n - 1 - D) / C;
            return r / C < lastRow ? n - 1 : i;
        }
        if (r < C) return dockFirst ? Math.min(col, D - 1) : i;
        return i - C;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (Theme.calm && !moving && pager != null && (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT || e.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT)
                && pager.contains(getCurrentFocus())) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) pager.flip(e.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
            return true;                                       // Left / Right turn the widget pages
        }
        if (Theme.calm && !moving && e.getAction() == KeyEvent.ACTION_DOWN
                && (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT || e.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT)) {
            View f = getCurrentFocus();
            ViewGroup[] rows = {listApps, listMore, listTools, listVendor};
            for (ViewGroup g : rows) {
                if (g == null || f == null || !isInside(f, g)) continue;
                View next = f.focusSearch(e.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : View.FOCUS_LEFT);
                if (next == null || !isInside(next, g)) return true;       // never leave a row sideways (the focus used to jump to the settings button)
                break;
            }
        }
        if (Theme.calm && e.getKeyCode() == KeyEvent.KEYCODE_BACK && onPage2 && !moving) {
            if (e.getAction() == KeyEvent.ACTION_UP) backToDock();
            return true;                                       // back from page two only returns to the dock
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) { lastKeyAt = android.os.SystemClock.uptimeMillis(); lastKeyCode = e.getKeyCode(); }
        if (!moving) return super.dispatchKeyEvent(e);
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP) endMove(false);            // cancel: the old order comes back
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            if (e.getAction() == KeyEvent.ACTION_UP) endMove(true);
            return true;
        }
        if (k != KeyEvent.KEYCODE_DPAD_RIGHT && k != KeyEvent.KEYCODE_DPAD_LEFT && k != KeyEvent.KEYCODE_DPAD_UP && k != KeyEvent.KEYCODE_DPAD_DOWN) return true;
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            boolean dockFirst = Theme.calm && !isVendor(movingPkg) && !isTool(movingPkg);
            List<App> g = isVendor(movingPkg) ? vendorGroup() : group(isTool(movingPkg));       // an app only moves inside its own group
            int i = -1;
            for (int n = 0; n < g.size(); n++) if (g.get(n).pkg.equals(movingPkg)) i = n;
            int j = i;
            if (i >= 0) {
                if (Theme.calm) j = moveTarget(i, g.size(), k, dockFirst);
                else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) j = Math.min(g.size() - 1, i + 1);
                else if (k == KeyEvent.KEYCODE_DPAD_LEFT) j = Math.max(0, i - 1);
            }
            if (i >= 0 && j != i) {
                App m = g.get(i), t = g.get(j);
                all.remove(m);
                int idx = all.indexOf(t);
                all.add(j > i ? idx + 1 : idx, m);                 // the others shift by one, like icons on a phone
                fill();
            }
        }
        return true;
    }

    private void uninstall(String pkg) {
        try {
            startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            appDetails(pkg);
        }
    }

    private void appDetails(String pkg) {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) { }
    }

    private void launch(App a) {
        try {                                              // remember it for the "last opened" line
            android.content.SharedPreferences st = getSharedPreferences("stats", MODE_PRIVATE);
            st.edit().putLong(a.pkg + "#t", System.currentTimeMillis()).putInt(a.pkg + "#n", st.getInt(a.pkg + "#n", 0) + 1).apply();
            if (Theme.autoClean && Health.read(this).ramFreeMb < 300) Cleaner.clean(this, a.pkg, null);   // low memory: free background apps first (never this one)
        } catch (Throwable ignored) { }
        if (isSystemTool(a.pkg) || isSettingsApp(a.pkg)) { KeyMap.launch(this, a.pkg); return; }      // the system's own tools: open at once, there is no screen worth restoring
        Recents.openOrLaunch(this, a.pkg, new Recents.Check() {
            public boolean stillHere() { return hasWindowFocus(); }
            public boolean justHome() { return isDefaultHome() && android.os.SystemClock.uptimeMillis() - resumedAt < 5500; }
        });      // back to where you left it if the app is open, otherwise a normal launch
    }
}
