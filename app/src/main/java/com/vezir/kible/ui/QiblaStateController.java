package com.vezir.kible.ui;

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
    public GeoPoint lastCoarsePoint;
    public boolean manualPinActive;
    public boolean locationMovedFar;

    public boolean hasHeading;
    public float headingDeg;
    public boolean calibrationWarning;
    public boolean offlineMapWarning;

    public MapLayer currentLayer = MapLayer.OSM_STANDARD;
    public boolean compassFollowMode;
    public float mapRotationDeg;

    public QiblaResult qiblaResult;
    public SolarPosition solarPosition;

    public void setInitialSavedPoint(GeoPoint savedPoint, boolean manual) {
        this.activePoint = savedPoint;
        this.manualPinActive = manual && savedPoint != null;
        recalculate();
    }

    public void onCoarseLocation(GeoPoint coarse) {
        this.lastCoarsePoint = coarse;
        if (manualPinActive && activePoint != null) {
            double moved = QiblaCalculator.haversineMeters(activePoint, coarse);
            locationMovedFar = moved > LOCATION_MOVED_THRESHOLD_METERS;
            return;
        }
        this.activePoint = coarse;
        this.locationMovedFar = false;
        recalculate();
    }

    public void onManualPinMoved(GeoPoint newPoint) {
        this.activePoint = newPoint;
        this.manualPinActive = true;
        this.locationMovedFar = false;
        recalculate();
    }

    public boolean recenterToCoarse(GeoPoint fallbackCoarse) {
        GeoPoint target = lastCoarsePoint != null ? lastCoarsePoint : fallbackCoarse;
        if (target == null) return false;
        this.manualPinActive = false;
        this.locationMovedFar = false;
        this.activePoint = target;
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
        if (qiblaResult == null || !hasHeading) return false;
        return Math.abs(QiblaCalculator.shortestAngleDelta(headingDeg, qiblaResult.bearingDegrees)) <= 5.0;
    }
}
