package com.george.w27wall;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** A backup may set only known preferences of the expected type, even on a fresh install. */
final class BackupSettings {
    private static String base(String key) {
        int suffix = key.indexOf('@');
        if (suffix < 0) return key;
        String name = key.substring(0, suffix);
        return (key.endsWith("@cover") || key.endsWith("@inner")) && suffix == key.length() - 6
                && FxPrefs.KEYS.contains(name) ? name : "";
    }

    static String type(String key) {
        String k = base(key);
        if (Arrays.asList(Store.ADJ_KEYS).contains(k)) return "i";
        return switch (k) {
            case "active_cover", "active_inner", "active_lock_cover", "active_lock_inner",
                 "sys_folder", "sys_rotate_fav_s", "app_lang", "fx_tab", Store.SYS_ROTATE_EVERY,
                 Store.KEY_MODE, Store.KEY_HOLD, Store.KEY_SPEED, Store.FX_NIGHT_FROM,
                 Store.FX_NIGHT_TO, SparkleModel.DIR, SparkleModel.COLOR -> "s";
            case Store.FX_DIM_LEVEL, Store.FX_GLARE_LEVEL, Store.FX_NIGHT_LEVEL,
                 Store.TINT_B, Store.TINT_C, Store.TINT_S, Store.TINT_W, SparkleModel.AMOUNT,
                 SparkleModel.SPEED, SparkleModel.BRIGHT, "fx_preset", "fx_settings_page", "adj_tool" -> "i";
            case Store.FX_RIPPLE, Store.FX_PARALLAX, Store.FX_DIM, Store.FX_REVERSE, Store.FX_UNLOCK,
                 Store.FX_NIGHT, Store.FX_SPARKLES, Store.FX_GLARE, Store.FX_TAPSPARK, FxPrefs.SPLIT,
                 Store.TINT_ON, Store.SYS_COLORS, Store.SYS_SAVER, Store.SYS_ROTATE,
                 Store.SYS_ROTATE_FAV, "sys_hide_daily" -> "b";
            default -> "";
        };
    }

    static Map<String, Object> parse(JSONObject settings) throws Exception {
        Map<String, Object> result = new LinkedHashMap<>();
        for (java.util.Iterator<String> it = settings.keys(); it.hasNext();) {
            String key = it.next(), type = type(key);
            if (type.isEmpty()) continue; // retired settings from an older app
            JSONObject entry = settings.getJSONObject(key);
            Object value = entry.get("v");
            if (!type.equals(entry.getString("t")) || !valid(base(key), type, value))
                throw new IOException("Invalid backup setting");
            result.put(key, value);
        }
        return result;
    }

    private static boolean valid(String k, String type, Object value) {
        if (type.equals("b")) return value instanceof Boolean;
        if (type.equals("i")) {
            if (!(value instanceof Integer n)) return false;
            if (k.equals("adj_tool")) return n >= 0 && n < Store.ADJ_KEYS.length;
            if (k.startsWith("adj_")) return n >= -100 && n <= 100;
            if (k.equals("fx_settings_page")) return n == 0 || n == 1;
            if (k.equals("fx_preset")) return n >= -1 && n <= 2;
            return n >= 0 && n <= 100;
        }
        if (!(value instanceof String text) || text.length() > 4096) return false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch < 32 && ch != '\n' && ch != '\t' && ch != '\r') return false;
        }
        if (k.startsWith("active_")) return text.isEmpty() || LibraryIndex.safeId(text);
        return switch (k) {
            case Store.SYS_ROTATE_EVERY -> text.matches("1|6|24");
            case Store.FX_NIGHT_FROM, Store.FX_NIGHT_TO -> text.matches("[01]?[0-9]|2[0-3]");
            case Store.KEY_SPEED -> text.matches("0[.]5|0[.]75|1|1[.]5|2");
            case Store.KEY_HOLD -> text.matches("end|middle");
            case Store.KEY_MODE -> text.matches("unfold|always");
            case "app_lang" -> text.isEmpty() || text.equals("ru") || text.equals("en");
            default -> true;
        };
    }

    private static void put(SharedPreferences.Editor editor, String key, Object v) throws IOException {
        if (v == null) editor.remove(key);
        else if (v instanceof Boolean b) editor.putBoolean(key, b);
        else if (v instanceof Integer i) editor.putInt(key, i);
        else if (v instanceof Long l) editor.putLong(key, l);
        else if (v instanceof String s) editor.putString(key, s);
        else throw new IOException("Invalid preference type");
    }

    // One commit is the receipt for both the index and the settings. SharedPreferences
    // can expose edits in memory even when a disk write fails, so undo those edits too.
    static void commit(Context c, Map<String, Object> values, String receipt) throws IOException {
        SharedPreferences prefs = Store.prefs(c);
        Map<String, ?> before = prefs.getAll();
        SharedPreferences.Editor next = prefs.edit(), undo = prefs.edit();
        values.put("library_rev", System.currentTimeMillis());
        values.put(LibraryIndex.RECEIPT, receipt);
        for (Map.Entry<String, Object> e : values.entrySet()) {
            String k = e.getKey();
            if (k.startsWith("active_") && !Lib.available(c, (String) e.getValue())) continue;
            put(undo, k, before.get(k));
            put(next, k, e.getValue());
        }
        boolean saved = false;
        try {
            saved = next.commit();
            if (!saved) throw new IOException("Settings commit");
        } finally {
            if (!saved && !undo.commit()) android.util.Log.w("FoldFlow", "Settings rollback pending");
        }
    }

    private BackupSettings() {}
}
