package com.george.w27wall;

import android.content.SharedPreferences;

import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Настройки с учётом «Разных эффектов на экранах». Когда режим включён, настройки эффектов
 * (рябь, параллакс, блик, затемнение, искры…) хранятся отдельно для каждого экрана: ключ + "@cover" / "@inner".
 * Всё остальное — общее. Режим выключен — работает как обычные настройки.
 */
final class FxPrefs implements SharedPreferences {

    static final String SPLIT = "fx_split";

    static final Set<String> KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            Store.FX_RIPPLE, Store.FX_PARALLAX, Store.FX_DIM, Store.FX_DIM_LEVEL, Store.FX_NIGHT, Store.FX_NIGHT_FROM,
            Store.FX_NIGHT_TO, Store.FX_NIGHT_LEVEL, Store.FX_SPARKLES, Store.FX_GLARE, Store.FX_GLARE_LEVEL, Store.FX_TAPSPARK,
            SparkleModel.DIR, SparkleModel.SPEED, SparkleModel.BRIGHT, SparkleModel.AMOUNT, SparkleModel.COLOR, "fx_preset"));

    private final SharedPreferences p;
    private final Supplier<String> screen;

    FxPrefs(SharedPreferences base, Supplier<String> screen) { this.p = base; this.screen = screen; }

    /** Режим «разные эффекты» включён. */
    static boolean split(SharedPreferences base) {
        SharedPreferences b = base instanceof FxPrefs ? ((FxPrefs) base).p : base;
        return b.getBoolean(SPLIT, false);
    }

    /** Ключ для этого экрана (или общий, если режим выключен / экран неизвестен). */
    String map(String key) {
        if (key == null || !KEYS.contains(key)) return key;
        String s = screen.get();
        if (s == null || !p.getBoolean(SPLIT, false)) return key;
        return key + "@" + s;
    }

    /** Включить/выключить режим. При включении текущие общие значения копируются обоим экранам — ничего не меняется. */
    static void setSplit(SharedPreferences base, boolean on) {
        SharedPreferences b = base instanceof FxPrefs ? ((FxPrefs) base).p : base;
        SharedPreferences.Editor e = b.edit();
        if (on) {
            Map<String, ?> all = b.getAll();
            for (String k : KEYS) {
                Object v = all.get(k);
                for (String s : new String[]{Store.COVER, Store.INNER}) {
                    String mk = k + "@" + s;
                    if (all.containsKey(mk)) continue;            // уже настраивали раньше — оставляем
                    if (v instanceof Boolean) e.putBoolean(mk, (Boolean) v);
                    else if (v instanceof Integer) e.putInt(mk, (Integer) v);
                    else if (v instanceof String) e.putString(mk, (String) v);
                }
            }
        }
        e.putBoolean(SPLIT, on).apply();
    }

    @Override public Map<String, ?> getAll() { return p.getAll(); }
    @Override public String getString(String k, String d) { return p.getString(map(k), d); }
    @Override public Set<String> getStringSet(String k, Set<String> d) { return p.getStringSet(map(k), d); }
    @Override public int getInt(String k, int d) { return p.getInt(map(k), d); }
    @Override public long getLong(String k, long d) { return p.getLong(map(k), d); }
    @Override public float getFloat(String k, float d) { return p.getFloat(map(k), d); }
    @Override public boolean getBoolean(String k, boolean d) { return p.getBoolean(map(k), d); }
    @Override public boolean contains(String k) { return p.contains(map(k)); }
    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { p.registerOnSharedPreferenceChangeListener(l); }
    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { p.unregisterOnSharedPreferenceChangeListener(l); }

    @Override public Editor edit() {
        Editor e = p.edit();
        return new Editor() {
            @Override public Editor putString(String k, String v) { e.putString(map(k), v); return this; }
            @Override public Editor putStringSet(String k, Set<String> v) { e.putStringSet(map(k), v); return this; }
            @Override public Editor putInt(String k, int v) { e.putInt(map(k), v); return this; }
            @Override public Editor putLong(String k, long v) { e.putLong(map(k), v); return this; }
            @Override public Editor putFloat(String k, float v) { e.putFloat(map(k), v); return this; }
            @Override public Editor putBoolean(String k, boolean v) { e.putBoolean(map(k), v); return this; }
            @Override public Editor remove(String k) { e.remove(map(k)); return this; }
            @Override public Editor clear() { e.clear(); return this; }
            @Override public boolean commit() { return e.commit(); }
            @Override public void apply() { e.apply(); }
        };
    }
}
