package com.vezir.kible.domain;

/**
 * Exponential smoothing filter for compass azimuth angles with 0/360 wrap handling.
 */
public final class LowPassFilter {

    private final float alpha;
    private boolean initialized;
    private float currentAngle;

    public LowPassFilter(float alpha) {
        if (alpha <= 0f || alpha > 1f) {
            throw new IllegalArgumentException("alpha must be in (0, 1]");
        }
        this.alpha = alpha;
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
