package com.albrhi.tvwidget;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Keeps a plain-text copy of your layout (app order, hidden apps, HDMI names) next to the app's files,
 * where `adb pull` can reach it, and imports a copy that `adb push` left in the import folder.
 */
final class LayoutBackup {
    private LayoutBackup() { }

    /**
     * Makes the hand-over folder ourselves. A folder created by `adb` (owner: shell) is invisible to the app on newer
     * Android, so a layout pushed into it is never read; one created by the app is fine.
     */
    static void ensureImportDir(Context c) {
        try {
            File dir = c.getExternalFilesDir(null);
            if (dir != null) new File(dir, "import").mkdirs();
        } catch (Throwable ignored) { }
    }

    static File file(Context c) {
        File dir = c.getExternalFilesDir(null);
        return dir == null ? null : new File(dir, "layout.json");
    }

    static void export(Context c) {
        try {
            File f = file(c);
            if (f == null) return;
            SharedPreferences l = c.getSharedPreferences("layout", Context.MODE_PRIVATE);
            SharedPreferences h = c.getSharedPreferences("hdmi", Context.MODE_PRIVATE);
            JSONObject o = new JSONObject();
            o.put("order", l.getString("order", ""));
            o.put("hidden", l.getString("hidden", ""));
            o.put("names", l.getString("names", "{}"));
            o.put("safe", c.getSharedPreferences("ui", Context.MODE_PRIVATE).getInt("safe", 0));
            JSONObject ui = new JSONObject();                                   // theme, clock format, name, sports...
            for (java.util.Map.Entry<String, ?> e : c.getSharedPreferences("ui", Context.MODE_PRIVATE).getAll().entrySet()) ui.put(e.getKey(), e.getValue());
            o.put("ui", ui);
            JSONObject mods = new JSONObject();                                 // which services are on or off, and the setup state
            for (java.util.Map.Entry<String, ?> e : Module.prefs(c).getAll().entrySet()) mods.put(e.getKey(), e.getValue());
            o.put("modules", mods);
            o.put("keymap", new org.json.JSONArray(KeyMap.exportJson(c)));
            o.put("sportsKey", c.getSharedPreferences("fx", Context.MODE_PRIVATE).getString("key", "123"));
            JSONObject names = new JSONObject();
            for (String k : h.getAll().keySet()) names.put(k, String.valueOf(h.getAll().get(k)));
            o.put("hdmi", names);
            o.put("savedAt", System.currentTimeMillis());
            FileOutputStream out = new FileOutputStream(f);
            out.write(o.toString(2).getBytes("UTF-8"));
            out.close();
        } catch (Throwable ignored) { }
    }

    /** If a layout.json was pushed into files/import/, apply it once and remove it. Returns true if applied. */
    static boolean importPending(Context c) {
        Lights.importPending(c);                                            // lights.json (Tuya devices and keys), see tools/tuya-keys.py
        try {
            File dir = c.getExternalFilesDir(null);
            if (dir == null) return false;
            File f = new File(new File(dir, "import"), "layout.json");
            if (!f.exists()) return false;
            InputStream in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            in.close();
            JSONObject o = new JSONObject(bo.toString("UTF-8"));
            // only what the file actually contains is applied: a small settings file (just "ui" and "modules") must never wipe your layout
            SharedPreferences.Editor le = c.getSharedPreferences("layout", Context.MODE_PRIVATE).edit();
            if (o.has("order")) le.putString("order", o.optString("order"));
            if (o.has("hidden")) le.putString("hidden", o.optString("hidden"));
            if (o.has("names")) le.putString("names", o.optString("names", "{}"));
            le.apply();
            JSONObject names = o.optJSONObject("hdmi");
            if (names != null) {
                SharedPreferences.Editor e = c.getSharedPreferences("hdmi", Context.MODE_PRIVATE).edit().clear();
                java.util.Iterator<String> it = names.keys();
                while (it.hasNext()) { String k = it.next(); e.putString(k, names.optString(k)); }
                e.apply();
            }
            if (o.has("safe")) c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putInt("safe", o.optInt("safe", 0)).apply();
            org.json.JSONArray km = o.optJSONArray("keymap");
            if (km != null) KeyMap.importJson(c, km.toString());
            JSONObject ui = o.optJSONObject("ui");
            if (ui != null) {
                SharedPreferences.Editor ue = c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit();
                java.util.Iterator<String> ki = ui.keys();
                while (ki.hasNext()) {
                    String k = ki.next();
                    Object v = ui.opt(k);
                    if (v instanceof Boolean) ue.putBoolean(k, (Boolean) v);
                    else if (v instanceof Integer) ue.putInt(k, (Integer) v);
                    else if (v instanceof String) ue.putString(k, (String) v);
                }
                ue.apply();
            }
            JSONObject mods = o.optJSONObject("modules");
            if (mods != null) {
                SharedPreferences.Editor me = Module.prefs(c).edit();
                java.util.Iterator<String> mi = mods.keys();
                while (mi.hasNext()) {
                    String k = mi.next();
                    Object v = mods.opt(k);
                    if (v instanceof Boolean) me.putBoolean(k, (Boolean) v);
                    else if (v instanceof Integer && !"schema".equals(k)) me.putInt(k, (Integer) v);
                }
                me.apply();
            }
            JSONObject ac = o.optJSONObject("ac");                              // import only: export() never writes the token
            if (ac != null && ac.optString("token").length() > 0) Ac.setToken(c, ac.optString("token"));
            if (o.has("sportsKey")) c.getSharedPreferences("fx", Context.MODE_PRIVATE).edit().putString("key", o.optString("sportsKey", "123")).apply();
            f.delete();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
