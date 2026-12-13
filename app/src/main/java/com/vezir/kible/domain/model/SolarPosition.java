package com.vezir.kible.domain.model;

/**
 * Solar azimuth (degrees clockwise from True North) and elevation angle above horizon.
 */
public final class SolarPosition {
    public final double azimuthDegrees;
    public final double elevationDegrees;

    public SolarPosition(double azimuthDegrees, double elevationDegrees) {
        this.azimuthDegrees = azimuthDegrees;
        this.elevationDegrees = elevationDegrees;
    }

    public boolean isDaylight() {
        return elevationDegrees > 0.0;
    }
}
