package com.george.w27wall;

import java.util.Random;

/**
 * Искры от касания: короткая вспышка в точке касания — разлетаются, тормозят, чуть оседают и гаснут.
 * Координаты 0..1 (x вправо, y вниз). Одна модель для обоев и для макета в приложении.
 */
final class BurstModel {

    static final int MAX = 96;
    static final int PER_TAP = 30;

    final float[] x = new float[MAX], y = new float[MAX], size = new float[MAX];
    private final float[] vx = new float[MAX], vy = new float[MAX], age = new float[MAX], life = new float[MAX], ph = new float[MAX];
    private final Random rnd = new Random();
    private int next;

    BurstModel() { for (int i = 0; i < MAX; i++) life[i] = 0f; }

    /** aspect = ширина / высота экрана — чтобы вспышка была круглой, а не сплюснутой. */
    void fire(float fx, float fy, float aspect) {
        for (int k = 0; k < PER_TAP; k++) {
            int i = next;
            next = (next + 1) % MAX;
            float a = rnd.nextFloat() * 6.2832f;
            float sp = 0.10f + rnd.nextFloat() * rnd.nextFloat() * 0.42f;      // больше медленных, немного быстрых
            x[i] = fx;
            y[i] = fy;
            vx[i] = (float) Math.cos(a) * sp / Math.max(0.2f, aspect);
            vy[i] = (float) Math.sin(a) * sp - 0.05f;
            age[i] = 0f;
            life[i] = 0.55f + rnd.nextFloat() * 0.6f;
            size[i] = 3f + rnd.nextFloat() * rnd.nextFloat() * 11f;
            ph[i] = rnd.nextFloat() * 6.2832f;
        }
    }

    /** Шаг; true — пока хоть одна искра ещё видна. */
    boolean step(float dt) {
        boolean alive = false;
        float drag = (float) Math.exp(-3.2f * dt);
        for (int i = 0; i < MAX; i++) {
            if (age[i] >= life[i]) continue;
            age[i] += dt;
            vx[i] *= drag;
            vy[i] = vy[i] * drag + 0.16f * dt;           // лёгкое оседание
            x[i] += vx[i] * dt;
            y[i] += vy[i] * dt;
            if (age[i] < life[i]) alive = true;
        }
        return alive;
    }

    boolean live(int i) { return age[i] < life[i]; }

    float alpha(int i) {
        if (age[i] >= life[i]) return 0f;
        float k = age[i] / life[i];
        float fade = (1f - k) * (1f - k);
        float flash = k < 0.08f ? k / 0.08f : 1f;         // мгновенная вспышка без «щелчка»
        float tw = 0.75f + 0.25f * (float) Math.sin(ph[i] + age[i] * 28f);
        return Math.min(1f, fade * flash * tw);
    }
}
