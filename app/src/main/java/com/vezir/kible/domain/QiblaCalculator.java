package com.vezir.kible.domain;

import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.domain.model.QiblaResult;

/**
 * Computes great-circle Qibla bearing (relative to True North) and Haversine distance.
 */
public final class QiblaCalculator {

    public static final GeoPoint KAABA = new GeoPoint(21.422487, 39.826206);
    public static final double NEAR_KAABA_THRESHOLD_METERS = 1500.0;
    private static final double EARTH_RADIUS_METERS = 6371000.0;

    private QiblaCalculator() {
    }

    public static QiblaResult calculate(GeoPoint from) {
        if (from == null) {
            throw new IllegalArgumentException("Origin point must not be null");
        }
        double distance = haversineMeters(from, KAABA);
        double bearing = forwardAzimuthDegrees(from, KAABA);
        boolean nearKaaba = distance <= NEAR_KAABA_THRESHOLD_METERS;
        return new QiblaResult(bearing, distance, nearKaaba);
    }

    public static double forwardAzimuthDegrees(GeoPoint from, GeoPoint to) {
        double lat1 = Math.toRadians(from.latitude);
        double lat2 = Math.toRadians(to.latitude);
        double dLon = Math.toRadians(to.longitude - from.longitude);

        double y = Math.sin(dLon) * Math.cos(lat2);
        double x = Math.cos(lat1) * Math.sin(lat2)
                - Math.sin(lat1) * Math.cos(lat2) * Math.cos(dLon);

        double deg = Math.toDegrees(Math.atan2(y, x));
        return (deg + 360.0) % 360.0;
    }

    public static double haversineMeters(GeoPoint a, GeoPoint b) {
        double lat1 = Math.toRadians(a.latitude);
        double lat2 = Math.toRadians(b.latitude);
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(b.longitude - a.longitude);

        double sinHalfLat = Math.sin(dLat / 2.0);
        double sinHalfLon = Math.sin(dLon / 2.0);

        double h = sinHalfLat * sinHalfLat
                + Math.cos(lat1) * Math.cos(lat2) * sinHalfLon * sinHalfLon;
        double c = 2.0 * Math.atan2(Math.sqrt(h), Math.sqrt(Math.max(0.0, 1.0 - h)));
        return EARTH_RADIUS_METERS * c;
    }

    /**
     * Shortest signed angular difference in [-180, 180) from current to target.
     */
    public static double shortestAngleDelta(double currentDeg, double targetDeg) {
        double diff = (targetDeg - currentDeg + 540.0) % 360.0 - 180.0;
        return diff;
    }
}
