package com.vezir.kible.domain;

import com.vezir.kible.domain.compass.CompassDiagnostics;
import com.vezir.kible.domain.compass.CompassHealth;
import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.domain.model.MapLayer;
import com.vezir.kible.domain.model.QiblaResult;
import com.vezir.kible.domain.model.SolarPosition;

/**
 * Zero-dependency unit test runner for the pure Java domain layer.
 */
public final class DomainTestRunner {

    private static int passed = 0;

    public static void main(String[] args) {
        testIstanbulQibla();
        testTokyoQibla();
        testNewYorkQibla();
        testNearKaaba();
        testShortestAngleDelta();
        testTileMathRoundTrip();
        testLowPassFilterWrapAround();
        testSolarAzimuthNoonAndNight();
        testMapLayerUrls();
        testCompassDiagnosticsAndSensitivity();
        System.out.println("ALL DOMAIN TESTS PASSED (" + passed + " assertions)");
    }

    private static void testIstanbulQibla() {
        QiblaResult res = QiblaCalculator.calculate(new GeoPoint(41.0082, 28.9784));
        assertRange("Istanbul bearing", res.bearingDegrees, 150.0, 153.0);
        assertRange("Istanbul distance km", res.distanceMeters / 1000.0, 2380.0, 2420.0);
        assertTrue("Istanbul not near Kaaba", !res.nearKaaba);
    }

    private static void testTokyoQibla() {
        QiblaResult res = QiblaCalculator.calculate(new GeoPoint(35.6762, 139.6503));
        assertRange("Tokyo bearing", res.bearingDegrees, 292.0, 294.5);
        assertTrue("Tokyo not near Kaaba", !res.nearKaaba);
    }

    private static void testNewYorkQibla() {
        QiblaResult res = QiblaCalculator.calculate(new GeoPoint(40.7128, -74.0060));
        assertRange("New York bearing", res.bearingDegrees, 57.5, 59.5);
        assertTrue("New York not near Kaaba", !res.nearKaaba);
    }

    private static void testNearKaaba() {
        QiblaResult res = QiblaCalculator.calculate(new GeoPoint(21.4150, 39.8262));
        assertTrue("Near Kaaba flag should be true within 1500m", res.nearKaaba);
        assertRange("Near Kaaba distance m", res.distanceMeters, 700.0, 950.0);
        assertRange("South of Kaaba bearing ~North", res.bearingDegrees, -1.0, 1.0);
    }

    private static void testShortestAngleDelta() {
        assertRange("Wrap 350 -> 10", QiblaCalculator.shortestAngleDelta(350.0, 10.0), 19.99, 20.01);
        assertRange("Wrap 10 -> 350", QiblaCalculator.shortestAngleDelta(10.0, 350.0), -20.01, -19.99);
    }

    private static void testTileMathRoundTrip() {
        GeoPoint ist = new GeoPoint(41.0082, 28.9784);
        int z = 15;
        double wx = TileMath.lonToWorldX(ist.longitude, z);
        double wy = TileMath.latToWorldY(ist.latitude, z);
        GeoPoint back = TileMath.worldToGeo(wx, wy, z);
        assertRange("Roundtrip lat", back.latitude, ist.latitude - 0.0001, ist.latitude + 0.0001);
        assertRange("Roundtrip lon", back.longitude, ist.longitude - 0.0001, ist.longitude + 0.0001);

        float fz = 20.6f;
        double fwx = TileMath.lonToWorldX(ist.longitude, fz);
        double fwy = TileMath.latToWorldY(ist.latitude, fz);
        GeoPoint fback = TileMath.worldToGeo(fwx, fwy, fz);
        assertRange("Fractional roundtrip lat", fback.latitude, ist.latitude - 0.0001, ist.latitude + 0.0001);
        assertRange("Fractional roundtrip lon", fback.longitude, ist.longitude - 0.0001, ist.longitude + 0.0001);
    }

    private static void testLowPassFilterWrapAround() {
        LowPassFilter filter = new LowPassFilter(0.5f);
        filter.filterAngle(355f);
        float next = filter.filterAngle(5f);
        assertRange("Filter wrap across 0/360", next, 0.0, 1.0);
    }

    private static void testSolarAzimuthNoonAndNight() {
        long noonUtcMillis = 1782036240000L;
        SolarPosition noon = SolarCalculator.calculate(new GeoPoint(41.0082, 28.9784), noonUtcMillis);
        assertTrue("Sun is above horizon at noon", noon.isDaylight());
        assertRange("Noon sun azimuth near South (~180)", noon.azimuthDegrees, 155.0, 205.0);

        SolarPosition night = SolarCalculator.calculate(new GeoPoint(41.0082, 28.9784), noonUtcMillis + 43200000L);
        assertTrue("Sun is below horizon at midnight", !night.isDaylight());
    }

    private static void testMapLayerUrls() {
        String osmUrl = MapLayer.OSM_STANDARD.formatUrl(15, 100, 200);
        assertTrue("OSM z/x/y order", osmUrl.endsWith("/15/100/200.png"));
        String esriUrl = MapLayer.ESRI_SATELLITE.formatUrl(15, 100, 200);
        assertTrue("Esri z/y/x order", esriUrl.endsWith("/15/200/100"));
        assertTrue("Legacy carto_dark migration", MapLayer.fromId("carto_dark") == MapLayer.OSM_DARK);
        assertTrue("Legacy carto_light migration", MapLayer.fromId("carto_light") == MapLayer.ESRI_LIGHT_GRAY);
        assertTrue("Legacy esri migration", MapLayer.fromId("esri") == MapLayer.ESRI_SATELLITE);
        assertTrue("Layer count == 8", MapLayer.ALL.length == 8);
    }

    private static void testCompassDiagnosticsAndSensitivity() {
        assertTrue("Unavailable when no sensor",
                CompassDiagnostics.evaluateHealth(false, false, 0, 0, 5000, 45f, true, 3, true)
                        == CompassHealth.UNAVAILABLE);
        assertTrue("Unresponsive after 2s no data",
                CompassDiagnostics.evaluateHealth(true, true, 1000, 0, 3500, 45f, false, 3, false)
                        == CompassHealth.UNRESPONSIVE);
        assertTrue("Interference when field > 70uT",
                CompassDiagnostics.evaluateHealth(true, true, 1000, 3400, 3500, 95f, true, 3, true)
                        == CompassHealth.INTERFERENCE);
        assertTrue("Doubt when accuracy low",
                CompassDiagnostics.evaluateHealth(true, true, 1000, 3400, 3500, 45f, true, 1, true)
                        == CompassHealth.DOUBT);
        assertTrue("Good when normal",
                CompassDiagnostics.evaluateHealth(true, true, 1000, 3400, 3500, 45f, true, 2, true)
                        == CompassHealth.GOOD);
        assertRange("Yaw delta 350 vs 10", CompassDiagnostics.yawDeltaAbs(350.0, 10.0), 19.99, 20.01);
        assertRange("Fast alpha", LowPassFilter.alphaForSensitivity(LowPassFilter.SENSITIVITY_FAST), 0.34, 0.36);
        assertRange("Smooth alpha", LowPassFilter.alphaForSensitivity(LowPassFilter.SENSITIVITY_SMOOTH), 0.07, 0.09);
    }

    private static void assertRange(String name, double actual, double min, double max) {
        if (actual < min || actual > max || Double.isNaN(actual)) {
            throw new AssertionError(name + " expected in [" + min + ", " + max + "] but was " + actual);
        }
        passed++;
    }

    private static void assertTrue(String name, boolean cond) {
        if (!cond) {
            throw new AssertionError("Assertion failed: " + name);
        }
        passed++;
    }
}
