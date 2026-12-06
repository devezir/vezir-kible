package com.vezir.kible.domain.model;

/**
 * Calculated Qibla bearing and distance from a user position to the Kaaba.
 */
public final class QiblaResult {
    public final double bearingDegrees;
    public final double distanceMeters;
    public final boolean nearKaaba;

    public QiblaResult(double bearingDegrees, double distanceMeters, boolean nearKaaba) {
        this.bearingDegrees = bearingDegrees;
        this.distanceMeters = distanceMeters;
        this.nearKaaba = nearKaaba;
    }
}
