package com.vezir.kible.domain.compass;

/**
 * Pure-Java compass health evaluator based on availability,
 * data freshness, magnetic field magnitude, and accuracy level.
 */
public final class CompassDiagnostics {

    public static final float MIN_NORMAL_FIELD_UT = 20f;
    public static final float MAX_NORMAL_FIELD_UT = 70f;
    public static final long UNRESPONSIVE_TIMEOUT_MS = 2000L;

    private CompassDiagnostics() {
    }

    public static int evaluateHealth(
            boolean sensorAvailable,
            boolean sensorRunning,
            long startTimeMs,
            long lastEventMs,
            long nowMs,
            float magneticFieldUt,
            boolean hasFieldReading,
            int accuracyLevel,
            boolean hasAccuracyReading) {
        if (!sensorAvailable) {
            return CompassHealth.UNAVAILABLE;
        }
        if (sensorRunning && lastEventMs <= 0L && (nowMs - startTimeMs) >= UNRESPONSIVE_TIMEOUT_MS) {
            return CompassHealth.UNRESPONSIVE;
        }
        if (sensorRunning && lastEventMs > 0L && (nowMs - lastEventMs) >= UNRESPONSIVE_TIMEOUT_MS) {
            return CompassHealth.UNRESPONSIVE;
        }
        if (hasFieldReading && (magneticFieldUt < MIN_NORMAL_FIELD_UT || magneticFieldUt > MAX_NORMAL_FIELD_UT)) {
            return CompassHealth.INTERFERENCE;
        }
        if (hasAccuracyReading && accuracyLevel <= 1) { // UNRELIABLE(0) or ACCURACY_LOW(1)
            return CompassHealth.DOUBT;
        }
        return CompassHealth.GOOD;
    }

    public static double yawDeltaAbs(double angleA, double angleB) {
        double diff = ((angleB - angleA + 540.0) % 360.0 + 360.0) % 360.0 - 180.0;
        return Math.abs(diff);
    }
}
