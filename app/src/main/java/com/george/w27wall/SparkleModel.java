package com.george.w27wall;

import android.content.SharedPreferences;

import java.util.Random;

/**
 * Модель блёсток — одна и та же в обоях и в предпросмотре.
 * Координаты 0..1 (x вправо, y вниз). Направление, скорость, яркость, количество и цвет — из настроек.
 */
final class SparkleModel {

    static final int MAX = 140;

    static final String DIR = "fx_sp_dir";         // up | down | right | left | float
    static final String SPEED = "fx_sp_speed";     // 0..100
    static final String BRIGHT = "fx_sp_bright";   // 0..100
    static final String AMOUNT = "fx_sp_amount";   // 0..100
    static final String COLOR = "fx_sp_color";     // gold | silver | ice

    final float[] x = new float[MAX], y = new float[MAX], size = new float[MAX];
    private final float[] spd = new float[MAX], drift = new float[MAX], phase = new float[MAX], ang = new float[MAX];
    private final Random rnd = new Random();

    String dir = "up";
    float speedMul = 1f, bright = 0.9f;
    int count = 70;
    float r = 1f, g = 0.84f, b = 0.52f;          // цвет ореола

    SparkleModel() {
        for (int i = 0; i < MAX; i++) spawn(i, true);
    }

    void configure(SharedPreferences p) {
        String d = p.getString(DIR, "up");
        if (!d.equals(dir)) { dir = d; for (int i = 0; i < MAX; i++) spawn(i, true); }
        speedMul = 0.25f + p.getInt(SPEED, 40) / 100f * 2.75f;        // 0,25×…3×
        bright = 0.25f + p.getInt(BRIGHT, 60) / 100f * 0.95f;
        count = Math.max(10, Math.round(10 + p.getInt(AMOUNT, 45) / 100f * (MAX - 10)));
        switch (p.getString(COLOR, "gold")) {
            case "silver": r = 0.86f; g = 0.9f; b = 1f; break;
            case "ice": r = 0.55f; g = 0.82f; b = 1f; break;
            default: r = 1f; g = 0.84f; b = 0.52f;
        }
    }

    private void spawn(int i, boolean anywhere) {
        spd[i] = 0.006f + rnd.nextFloat() * 0.018f;
        drift[i] = (rnd.nextFloat() - 0.5f) * 0.006f;
        phase[i] = rnd.nextFloat() * 6.283f;
        size[i] = 3f + rnd.nextFloat() * rnd.nextFloat() * 14f;
        ang[i] = rnd.nextFloat() * 6.283f;
        float a = rnd.nextFloat(), o = anywhere ? rnd.nextFloat() : -0.05f;
        switch (dir) {
            case "down":  x[i] = a; y[i] = anywhere ? o : -0.05f; break;
            case "right": y[i] = a; x[i] = anywhere ? o : -0.05f; break;
            case "left":  y[i] = a; x[i] = anywhere ? o : 1.05f; break;
            case "float": x[i] = rnd.nextFloat(); y[i] = rnd.nextFloat(); break;
            default:      x[i] = a; y[i] = anywhere ? o : 1.05f;     // up
        }
    }

    void step(float dt, float t) {
        for (int i = 0; i < count; i++) {
            float v = spd[i] * speedMul * dt;
            switch (dir) {
                case "down":  y[i] += v; x[i] += drift[i] * dt; break;
                case "right": x[i] += v; y[i] += drift[i] * dt; break;
                case "left":  x[i] -= v; y[i] += drift[i] * dt; break;
                case "float":
                    // медленное блуждание в разные стороны, как пылинки в луче света
                    ang[i] += (float) Math.sin(t * 0.3f + phase[i]) * 0.6f * dt;
                    x[i] += (float) Math.cos(ang[i]) * v * 0.6f;
                    y[i] += (float) Math.sin(ang[i]) * v * 0.6f;
                    break;
                default:      y[i] -= v; x[i] += drift[i] * dt;
            }
            if (x[i] < -0.06f || x[i] > 1.06f || y[i] < -0.06f || y[i] > 1.06f) {
                if ("float".equals(dir)) { x[i] = (x[i] + 1f) % 1f; y[i] = (y[i] + 1f) % 1f; }
                else spawn(i, false);
            }
        }
    }

    /** Яркость мерцания частицы i в момент t (0..1). */
    float alpha(int i, float t) {
        float tw = (float) Math.max(0, Math.sin(phase[i] + t * (0.8f + (i % 5) * 0.35f)));
        return Math.min(1f, (0.15f + 0.85f * tw * tw * tw) * bright);
    }
}
