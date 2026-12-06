package com.vezir.kible.domain;

import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.domain.model.SolarPosition;

/**
 * Pure-Java solar azimuth and elevation calculator (NOAA simplified astronomical equations)
 * for sensor-free outdoor True North / Qibla verification.
 */
public final class SolarCalculator {

    private static final double MILLIS_PER_DAY = 86400000.0;
    private static final double UNIX_EPOCH_JULIAN_DAY = 2440587.5;

    private SolarCalculator() {
    }

    public static SolarPosition calculate(GeoPoint point, long epochMillis) {
        if (point == null) {
            throw new IllegalArgumentException("GeoPoint must not be null");
        }

        double jd = (epochMillis / MILLIS_PER_DAY) + UNIX_EPOCH_JULIAN_DAY;
        double n = jd - 2451545.0; // Days since J2000.0

        double meanLongDeg = normalize360(280.460 + 0.9856474 * n);
        double meanAnomRad = Math.toRadians(normalize360(357.528 + 0.9856003 * n));

        double eclipticLongRad = Math.toRadians(
                meanLongDeg + 1.915 * Math.sin(meanAnomRad) + 0.020 * Math.sin(2.0 * meanAnomRad));
        double obliquityRad = Math.toRadians(23.439 - 0.0000004 * n);

        double sinDec = Math.sin(obliquityRad) * Math.sin(eclipticLongRad);
        double decRad = Math.asin(sinDec);

        double raRad = Math.atan2(
                Math.cos(obliquityRad) * Math.sin(eclipticLongRad),
                Math.cos(eclipticLongRad));
        double raHours = Math.toDegrees(raRad) / 15.0;
        if (raHours < 0.0) raHours += 24.0;

        // Greenwich Mean Sidereal Time in hours
        double gmst = (18.697374558 + 24.06570982441908 * n) % 24.0;
        if (gmst < 0.0) gmst += 24.0;

        double lmstHours = gmst + point.longitude / 15.0;
        double hourAngleHours = lmstHours - raHours;
        double hourAngleRad = Math.toRadians(hourAngleHours * 15.0);

        double latRad = Math.toRadians(point.latitude);
        double sinElev = Math.sin(latRad) * Math.sin(decRad)
                + Math.cos(latRad) * Math.cos(decRad) * Math.cos(hourAngleRad);
        sinElev = Math.max(-1.0, Math.min(1.0, sinElev));
        double elevRad = Math.asin(sinElev);

        double y = -Math.sin(hourAngleRad);
        double x = Math.tan(decRad) * Math.cos(latRad) - Math.sin(latRad) * Math.cos(hourAngleRad);
        double azimuthDeg = normalize360(Math.toDegrees(Math.atan2(y, x)));

        return new SolarPosition(azimuthDeg, Math.toDegrees(elevRad));
    }

    private static double normalize360(double deg) {
        double r = deg % 360.0;
        return r < 0.0 ? r + 360.0 : r;
    }
}
