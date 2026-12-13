package com.vezir.kible.domain;

/**
 * Exponential smoothing filter for compass azimuth angles with 0/360 wrap handling
 * and configurable sensitivity levels (Fast / Balanced / Smooth).
 */
public final class LowPassFilter {

    public static final int SENSITIVITY_FAST = 0;
    public static final int SENSITIVITY_BALANCED = 1;
    public static final int SENSITIVITY_SMOOTH = 2;

    private float alpha;
    private boolean initialized;
    private float currentAngle;

    public LowPassFilter(float alpha) {
        setAlpha(alpha);
    }

    public static float alphaForSensitivity(int level) {
        if (level == SENSITIVITY_FAST) return 0.35f;
        if (level == SENSITIVITY_SMOOTH) return 0.08f;
        return 0.18f;
    }

    public void setAlpha(float alpha) {
        if (alpha <= 0f || alpha > 1f) {
            throw new IllegalArgumentException("alpha must be in (0, 1]");
        }
        this.alpha = alpha;
    }

    public float getAlpha() {
        return alpha;
    }

    public float filterAngle(float newAngleDegrees) {
        float normalized = normalize360(newAngleDegrees);
        if (!initialized) {
            currentAngle = normalized;
            initialized = true;
            return currentAngle;
        }
        double delta = QiblaCalculator.shortestAngleDelta(currentAngle, normalized);
        currentAngle = normalize360((float) (currentAngle + alpha * delta));
        return currentAngle;
    }

    public void reset() {
        initialized = false;
        currentAngle = 0f;
    }

    public static float normalize360(float deg) {
        float r = deg % 360f;
        return r < 0f ? r + 360f : r;
    }
}
