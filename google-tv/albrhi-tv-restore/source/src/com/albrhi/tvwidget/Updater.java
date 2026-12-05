package com.albrhi.tvwidget;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Updates from this project's GitHub Releases. The app asks the GitHub API for the newest release of the chosen channel
 * (tags "tv-vX.Y.Z"), reads that release's manifest.json, and only then downloads the APK. Before anything is installed:
 * the download must match the manifest's SHA-256 and size, be this same package with the announced versionCode, run on
 * this Android version, and be signed by the same certificate as the installed app. Android itself refuses an APK signed
 * by anyone else, so a file on GitHub alone is never enough to take over the app. Installing still asks you on the TV
 * (Android decides whether a silent update is allowed; see {@link #silentPossible}).
 */
final class Updater {
    private Updater() { }

    private static final String API = "https://api.github.com/repos/ibrahim2100/smart-tv-mods/releases?per_page=20";
    private static final long INTERVAL_MS = 12L * 3600 * 1000;
    private static final Handler H = new Handler(Looper.getMainLooper());

    static final int IDLE = 0, CHECKING = 1, DOWNLOADING = 2;
    static volatile int busy = IDLE;
    static volatile int percent;
    static volatile String lastError;

    private static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("update", Context.MODE_PRIVATE); }

    // ---- settings -------------------------------------------------------------------------------

    static boolean auto(Context c) { return prefs(c).getBoolean("auto", true); }
    static void setAuto(Context c, boolean on) { prefs(c).edit().putBoolean("auto", on).apply(); }
    static String channel(Context c) { return prefs(c).getString("channel", "stable"); }
    static void setChannel(Context c, String ch) { prefs(c).edit().putString("channel", ch).putLong("lastCheck", 0).apply(); }
    static long lastCheck(Context c) { return prefs(c).getLong("lastCheck", 0); }

    // ---- what is installed, what is offered -----------------------------------------------------

    static String currentName(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Throwable t) { return "?"; }
    }

    static int currentCode(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Throwable t) { return 0; }
    }

    /** The release offered by the last check, or null when none is newer. */
    static final class Offer {
        String version, notes, apkUrl, sha256, apkName;
        int code, minSdk;
        long size;
        boolean mandatory;
    }

    static Offer offer(Context c) {
        SharedPreferences p = prefs(c);
        int code = p.getInt("offerCode", 0);
        if (code <= currentCode(c)) return null;
        Offer o = new Offer();
        o.code = code;
        o.version = p.getString("offerVersion", "");
        o.notes = p.getString("offerNotes", "");
        o.apkUrl = p.getString("offerUrl", "");
        o.sha256 = p.getString("offerSha", "");
        o.apkName = p.getString("offerName", "");
        o.minSdk = p.getInt("offerMinSdk", 26);
        o.size = p.getLong("offerSize", 0);
        o.mandatory = p.getBoolean("offerMandatory", false);
        return o;
    }

    /** True when the last check found a release that needs a newer Android than this TV has. */
    static boolean blockedByAndroid(Context c) { return prefs(c).getBoolean("blocked", false); }

    static File downloaded(Context c) {
        Offer o = offer(c);
        if (o == null) return null;
        File f = new File(dir(c), o.apkName);
        return f.isFile() && f.length() == o.size ? f : null;
    }

    private static File dir(Context c) {
        File d = new File(c.getExternalFilesDir(null), "updates");
        d.mkdirs();
        return d;
    }

    /** The newest releases seen by the last check, for the history list: "1.0.1  ·  2026-12-05". */
    static String[] history(Context c) {
        String s = prefs(c).getString("history", "");
        return s.length() == 0 ? new String[0] : s.split("\n");
    }

    static String lastCheckText(Context c) {
        long t = lastCheck(c);
        return t == 0 ? "لم يتم بعد" : new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(t));
    }

    // ---- checking -------------------------------------------------------------------------------

    interface Done { void onDone(); }

    static boolean online(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Throwable t) { return false; }
    }

    /** Checks only if the last check is old enough (or {@code force}). Never blocks; with no network it quietly does nothing. */
    static void check(final Context ctx, final boolean force, final Done done) {
        final Context c = ctx.getApplicationContext();
        if (busy != IDLE) return;
        if (!force && System.currentTimeMillis() - lastCheck(c) < INTERVAL_MS) return;
        if (!online(c)) { lastError = "لا يوجد اتصال بالإنترنت"; post(done); return; }
        busy = CHECKING;
        lastError = null;
        new Thread(new Runnable() { public void run() {
            try {
                doCheck(c);
            } catch (Throwable t) {
                lastError = "تعذّر التحقق من التحديثات";
            } finally {
                busy = IDLE;
                post(done);
            }
        } }, "update-check").start();
    }

    private static void post(final Done d) { if (d != null) H.post(new Runnable() { public void run() { d.onDone(); } }); }

    private static void doCheck(Context c) throws Exception {
        String channel = channel(c);
        JSONArray rels = new JSONArray(getText(API));
        Version best = null;
        JSONObject bestRel = null;
        StringBuilder hist = new StringBuilder();
        int shown = 0;
        for (int i = 0; i < rels.length(); i++) {
            JSONObject r = rels.getJSONObject(i);
            if (r.optBoolean("draft")) continue;
            Version v = UpdateLogic.versionOfTag(r.optString("tag_name"));
            if (v == null || !UpdateLogic.channelAccepts(channel, r.optBoolean("prerelease"))) continue;
            if (shown < 6) {
                String day = r.optString("published_at", "").length() >= 10 ? r.optString("published_at").substring(0, 10) : "";
                hist.append(shown == 0 ? "" : "\n").append(v).append("  ·  ").append(day);
                shown++;
            }
            if (best == null || v.compareTo(best) > 0) { best = v; bestRel = r; }
        }
        SharedPreferences.Editor e = prefs(c).edit().putLong("lastCheck", System.currentTimeMillis()).putString("history", hist.toString());
        if (best == null) { clearOffer(e); e.apply(); return; }

        // the release's manifest tells us the facts; the release's own asset list tells us where the files are
        String manifestUrl = null, apkUrl = null;
        JSONArray assets = bestRel.optJSONArray("assets");
        for (int i = 0; assets != null && i < assets.length(); i++) {
            JSONObject a = assets.getJSONObject(i);
            if ("manifest.json".equals(a.optString("name"))) manifestUrl = a.optString("browser_download_url");
        }
        if (manifestUrl == null || !UpdateLogic.trustedUrl(manifestUrl)) { clearOffer(e); e.apply(); return; }
        JSONObject m = new JSONObject(getText(manifestUrl));
        String apkName = m.optString("apk");
        for (int i = 0; assets != null && i < assets.length(); i++) {
            JSONObject a = assets.getJSONObject(i);
            if (apkName.equals(a.optString("name"))) apkUrl = a.optString("browser_download_url");
        }
        int code = m.optInt("versionCode");
        // a manifest that disagrees with its own release tag, or has no usable hash or file, is ignored whole
        if (apkUrl == null || !UpdateLogic.trustedUrl(apkUrl) || !UpdateLogic.isSha256(m.optString("sha256"))
                || !best.toString().equals(m.optString("version")) || code != best.code() || apkName.contains("/") || apkName.contains("..")) {
            clearOffer(e); e.apply(); return;
        }
        UpdateLogic.Verdict v = UpdateLogic.verdict(currentCode(c), code, m.optInt("minSdk", 26), android.os.Build.VERSION.SDK_INT);
        e.putBoolean("blocked", v == UpdateLogic.Verdict.NEEDS_NEWER_ANDROID);
        if (v != UpdateLogic.Verdict.NEWER) { clearOffer(e); e.putBoolean("blocked", v == UpdateLogic.Verdict.NEEDS_NEWER_ANDROID).apply(); return; }
        e.putInt("offerCode", code).putString("offerVersion", best.toString()).putString("offerNotes", m.optString("notes"))
                .putString("offerUrl", apkUrl).putString("offerSha", m.optString("sha256").toLowerCase(Locale.US)).putString("offerName", apkName)
                .putInt("offerMinSdk", m.optInt("minSdk", 26)).putLong("offerSize", m.optLong("size")).putBoolean("offerMandatory", m.optBoolean("mandatory"));
        e.apply();
        announce(c);
        if (auto(c)) downloadNow(c);
    }

    private static void clearOffer(SharedPreferences.Editor e) { e.putInt("offerCode", 0).putBoolean("blocked", false); }

    /** One quiet card per new version (every launch for a mandatory one). */
    private static void announce(Context c) {
        Offer o = offer(c);
        if (o == null) return;
        SharedPreferences p = prefs(c);
        if (!o.mandatory && o.version.equals(p.getString("announced", ""))) return;
        p.edit().putString("announced", o.version).apply();
        Notice.show(c, Notice.DONE, R.drawable.ic_info, Ds.ACCENT, "Albrhi Home", "تحديث جديد " + o.version,
                "الإعدادات السريعة ← التحديثات", null);
    }

    // ---- downloading and verifying --------------------------------------------------------------

    /** Downloads (on the calling thread), verifies, and keeps the file only if every check passes. Returns an error text or null. */
    static String downloadNow(Context c) {
        Offer o = offer(c);
        if (o == null) return "لا يوجد تحديث";
        if (downloaded(c) != null && verify(c, downloaded(c), o) == null) return null;
        busy = DOWNLOADING;
        percent = 0;
        File part = new File(dir(c), o.apkName + ".part");
        try {
            HttpURLConnection h = open(o.apkUrl);
            long total = h.getContentLengthLong() > 0 ? h.getContentLengthLong() : o.size;
            InputStream in = h.getInputStream();
            FileOutputStream out = new FileOutputStream(part);
            byte[] buf = new byte[65536];
            long got = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                got += n;
                if (total > 0) percent = (int) Math.min(100, got * 100 / total);
            }
            out.close();
            in.close();
            if (got != o.size) { part.delete(); return fail("الملف ناقص"); }
            String bad = verify(c, part, o);
            if (bad != null) { part.delete(); return fail(bad); }
            File f = new File(dir(c), o.apkName);
            if (f.exists()) f.delete();
            if (!part.renameTo(f)) return fail("تعذّر حفظ التحديث");
            prune(c, f);
            return null;
        } catch (Throwable t) {
            part.delete();
            return fail("تعذّر تنزيل التحديث");
        } finally {
            busy = IDLE;
        }
    }

    private static String fail(String s) { lastError = s; return s; }

    /** Every check an update must pass before it can be installed. Returns null when all pass, else the reason. */
    static String verify(Context c, File apk, Offer o) {
        try {
            if (!sha256(apk).equals(o.sha256)) return "بصمة الملف لا تطابق (الملف تالف أو معدّل)";
            PackageManager pm = c.getPackageManager();
            PackageInfo ai = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (ai == null) return "الملف ليس تطبيقًا صالحًا";
            if (!c.getPackageName().equals(ai.packageName)) return "الملف لتطبيق آخر";
            if (ai.getLongVersionCode() != o.code) return "رقم الإصدار لا يطابق";
            if (ai.applicationInfo != null && ai.applicationInfo.minSdkVersion > android.os.Build.VERSION.SDK_INT) return "يحتاج Android أحدث";
            PackageInfo mine = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (ai.signingInfo == null || mine.signingInfo == null) return "تعذّر التحقق من التوقيع";
            if (!sameSigners(ai.signingInfo.getApkContentsSigners(), mine.signingInfo.getApkContentsSigners())) return "توقيع الملف يختلف عن التطبيق المثبّت";
            return null;
        } catch (Throwable t) {
            return "تعذّر فحص الملف";
        }
    }

    private static boolean sameSigners(Signature[] a, Signature[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) return false;
        Set<String> sa = new HashSet<String>(), sb = new HashSet<String>();
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (Signature s : a) sa.add(hex(md.digest(s.toByteArray())));
            for (Signature s : b) sb.add(hex(md.digest(s.toByteArray())));
        } catch (Throwable t) { return false; }
        return sa.equals(sb);
    }

    private static void prune(Context c, File keep) {
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) if (!f.equals(keep)) f.delete();
    }

    // ---- installing -----------------------------------------------------------------------------

    /** Android lets an app that installed itself update without a prompt (Android 12+); a sideloaded one still asks you. */
    static boolean silentPossible(Context c) {
        try {
            if (android.os.Build.VERSION.SDK_INT < 31) return false;
            String src = c.getPackageManager().getInstallSourceInfo(c.getPackageName()).getInstallingPackageName();
            return c.getPackageName().equals(src);
        } catch (Throwable t) { return false; }
    }

    /** Hands the verified file to Android's installer. Returns an error text, or null when it was handed over. */
    static String install(Context c) {
        Offer o = offer(c);
        File f = downloaded(c);
        if (o == null || f == null) return "التحديث غير جاهز";
        String bad = verify(c, f, o);                       // checked again at the last moment
        if (bad != null) { f.delete(); return bad; }
        try {
            LayoutBackup.export(c);                         // a plain copy of your layout and settings, beside the app's files
            Installer.installUpdate(c, f, "تحديث " + o.version);
            return null;
        } catch (Throwable t) {
            return "تعذّر بدء التثبيت";
        }
    }

    // ---- helpers --------------------------------------------------------------------------------

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setRequestProperty("User-Agent", "AlbrhiHome-updater");
        h.setRequestProperty("Accept", "application/vnd.github+json");
        h.setInstanceFollowRedirects(true);
        if (h.getResponseCode() / 100 != 2) throw new java.io.IOException("HTTP " + h.getResponseCode());
        return h;
    }

    private static String getText(String url) throws Exception {
        HttpURLConnection h = open(url);
        InputStream in = h.getInputStream();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) {
            bo.write(b, 0, n);
            if (bo.size() > 2 * 1024 * 1024) throw new java.io.IOException("too large");     // a manifest or release list is never this big
        }
        in.close();
        return bo.toString("UTF-8");
    }

    static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        InputStream in = new FileInputStream(f);
        byte[] b = new byte[65536];
        int n;
        while ((n = in.read(b)) > 0) md.update(b, 0, n);
        in.close();
        return hex(md.digest());
    }

    private static String hex(byte[] d) {
        StringBuilder s = new StringBuilder();
        for (byte x : d) s.append(String.format(Locale.US, "%02x", x));
        return s.toString();
    }

    static String sizeText(long bytes) { return String.format(Locale.US, "%.1f MB", bytes / 1048576.0); }

    // ---- the background loop (run from AppService) ----------------------------------------------

    /** Checks shortly after start, then twice a day, and when the network comes back. Each check is throttled to every 12 hours. */
    static void startBackground(final Context ctx) {
        final Context c = ctx.getApplicationContext();
        final Runnable loop = new Runnable() { public void run() {
            check(c, false, null);
            H.postDelayed(this, INTERVAL_MS);
        } };
        H.postDelayed(loop, 90000L);
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) { H.postDelayed(new Runnable() { public void run() { check(c, false, null); } }, 15000L); }
            });
        } catch (Throwable ignored) { }
    }

    /**
     * After an update, once: a quiet card says which version is now running, and the downloaded file is removed.
     * The first run ever only records the version (no card).
     */
    static void afterUpdate(Context c) {
        SharedPreferences p = prefs(c);
        String seen = p.getString("seen", ""), now = currentName(c);
        if (seen.equals(now)) return;
        p.edit().putString("seen", now).apply();
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) f.delete();
        if (seen.length() > 0) {
            Notice.show(c, Notice.DONE, R.drawable.ic_info, Ds.ACCENT, "Albrhi Home", "تم التحديث إلى " + now,
                    "التفاصيل: الإعدادات السريعة ← التحديثات", null);
        }
    }

    /** A mandatory update keeps asking: called when the home screen opens. */
    static void remind(Context c) {
        Offer o = offer(c);
        if (o != null && o.mandatory) announce(c);
    }
}
