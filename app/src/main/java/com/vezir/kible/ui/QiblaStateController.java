package com.vezir.kible.ui;

import com.vezir.kible.data.sensor.CompassSensorManager;
import com.vezir.kible.domain.QiblaCalculator;
import com.vezir.kible.domain.SolarCalculator;
import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.domain.model.MapLayer;
import com.vezir.kible.domain.model.QiblaResult;
import com.vezir.kible.domain.model.SolarPosition;

/**
 * Holds UI-independent state for Vezir Kible, keeping MainActivity thin.
 */
public final class QiblaStateController {

    private static final double LOCATION_MOVED_THRESHOLD_METERS = 20000.0;

    public GeoPoint activePoint;
    public GeoPoint lastLivePoint;
    public float accuracyMeters = -1f;
    public boolean pinLocked = true;
    public boolean locationMovedFar;

    public boolean compassEnabled;
    public boolean hasHeading;
    public float headingDeg;
    public int compassHealth = CompassSensorManager.HEALTH_GOOD;
    public boolean offlineMapWarning;

    public MapLayer currentLayer = MapLayer.OSM_STANDARD;
    public boolean compassFollowMode;
    public float mapRotationDeg;
    public int buttonStyle; // 0=BOTH, 1=ICON, 2=TEXT

    public QiblaResult qiblaResult;
    public SolarPosition solarPosition;

    public void setInitialSavedPoint(GeoPoint savedPoint, boolean pinLocked) {
        this.activePoint = savedPoint;
        this.pinLocked = pinLocked;
        recalculate();
    }

    public void onLocationFix(GeoPoint point, float accuracy) {
        this.lastLivePoint = point;
        if (!pinLocked && activePoint != null) {
            double moved = QiblaCalculator.haversineMeters(activePoint, point);
            locationMovedFar = moved > LOCATION_MOVED_THRESHOLD_METERS;
            return;
        }
        this.activePoint = point;
        this.accuracyMeters = accuracy;
        this.locationMovedFar = false;
        recalculate();
    }

    public void onManualPinMoved(GeoPoint newPoint) {
        this.activePoint = newPoint;
        this.accuracyMeters = -1f;
        this.locationMovedFar = false;
        recalculate();
    }

    public boolean recenterToLive(GeoPoint fallbackPoint, float fallbackAccuracy) {
        GeoPoint target = lastLivePoint != null ? lastLivePoint : fallbackPoint;
        if (target == null) return false;
        this.locationMovedFar = false;
        this.activePoint = target;
        if (fallbackAccuracy > 0f) {
            this.accuracyMeters = fallbackAccuracy;
        }
        recalculate();
        return true;
    }

    public void recalculate() {
        if (activePoint == null) {
            qiblaResult = null;
            solarPosition = null;
            return;
        }
        qiblaResult = QiblaCalculator.calculate(activePoint);
        solarPosition = SolarCalculator.calculate(activePoint, System.currentTimeMillis());
    }

    public boolean isAligned() {
        if (!compassEnabled || qiblaResult == null || !hasHeading) return false;
        return Math.abs(QiblaCalculator.shortestAngleDelta(headingDeg, qiblaResult.bearingDegrees)) <= 5.0;
    }
}
