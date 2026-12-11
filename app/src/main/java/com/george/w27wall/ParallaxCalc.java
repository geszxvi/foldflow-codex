package com.george.w27wall;

import android.hardware.SensorManager;

/**
 * Наклон телефона → смещение для параллакса. Считается изменение поворота относительно исходного положения
 * (getAngleChange), а не абсолютные углы: те при вертикальном телефоне перескакивают, и картинка дёргалась.
 * Медленный «возврат к центру» и учёт поворота экрана.
 */
final class ParallaxCalc {
    private final float[] rot = new float[9], base = new float[9], ch = new float[3];
    private boolean hasBase;
    private float driftX, driftY;

    void reset() { hasBase = false; }

    /** out[0], out[1] — целевое смещение в долях половины экрана (−0.055…0.055). false — пересчитали базу. */
    boolean update(float[] rotationVector, int displayRotation, float[] out) {
        SensorManager.getRotationMatrixFromVector(rot, rotationVector);
        if (!hasBase) { System.arraycopy(rot, 0, base, 0, 9); hasBase = true; driftX = driftY = 0f; }
        SensorManager.getAngleChange(ch, rot, base);
        float pitch = ch[1], roll = ch[2];
        if (Math.abs(pitch) > 1.2f || Math.abs(roll) > 1.2f) {
            System.arraycopy(rot, 0, base, 0, 9);
            driftX = driftY = 0f;
            return false;
        }
        driftX += (roll - driftX) * 0.004f;
        driftY += (pitch - driftY) * 0.004f;
        float x = (roll - driftX) * 0.12f, y = -(pitch - driftY) * 0.12f;
        if (displayRotation == android.view.Surface.ROTATION_90) { float t = x; x = -y; y = t; }
        else if (displayRotation == android.view.Surface.ROTATION_270) { float t = x; x = y; y = -t; }
        else if (displayRotation == android.view.Surface.ROTATION_180) { x = -x; y = -y; }
        out[0] = clamp(x);
        out[1] = clamp(y);
        return true;
    }

    private static float clamp(float v) { return Math.max(-0.055f, Math.min(0.055f, v)); }
}
