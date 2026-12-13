package com.vezir.kible.domain;

import com.vezir.kible.domain.model.GeoPoint;

/**
 * Web Mercator (EPSG:3857) slippy-map tile and pixel coordinate math,
 * supporting both integer tile zoom and continuous fractional over-zoom.
 */
public final class TileMath {

    public static final int TILE_SIZE = 256;
    public static final int MIN_ZOOM = 3;
    public static final int MAX_ZOOM = 22;
    public static final float MIN_ZOOM_F = 3.0f;
    public static final float MAX_ZOOM_F = 22.0f;
    private static final double MAX_LAT = 85.05112878;

    private TileMath() {
    }

    public static double clampLatitude(double lat) {
        if (lat > MAX_LAT) return MAX_LAT;
        if (lat < -MAX_LAT) return -MAX_LAT;
        return lat;
    }

    public static double wrapLongitude(double lon) {
        double wrapped = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
        return (wrapped == -180.0 && lon > 0.0) ? 180.0 : wrapped;
    }

    public static int clampZoom(int zoom) {
        if (zoom < MIN_ZOOM) return MIN_ZOOM;
        if (zoom > MAX_ZOOM) return MAX_ZOOM;
        return zoom;
    }

    public static float clampZoom(float zoom) {
        if (zoom < MIN_ZOOM_F) return MIN_ZOOM_F;
        if (zoom > MAX_ZOOM_F) return MAX_ZOOM_F;
        return zoom;
    }

    public static double lonToWorldX(double lon, float zoom) {
        double mapSize = Math.pow(2.0, zoom) * TILE_SIZE;
        return ((wrapLongitude(lon) + 180.0) / 360.0) * mapSize;
    }

    public static double latToWorldY(double lat, float zoom) {
        double clamped = clampLatitude(lat);
        double rad = Math.toRadians(clamped);
        double merc = Math.log(Math.tan(rad) + 1.0 / Math.cos(rad));
        double mapSize = Math.pow(2.0, zoom) * TILE_SIZE;
        return ((1.0 - merc / Math.PI) / 2.0) * mapSize;
    }

    public static double worldXToLon(double worldX, float zoom) {
        double mapSize = Math.pow(2.0, zoom) * TILE_SIZE;
        return wrapLongitude((worldX / mapSize) * 360.0 - 180.0);
    }

    public static double worldYToLat(double worldY, float zoom) {
        double mapSize = Math.pow(2.0, zoom) * TILE_SIZE;
        double clampedY = Math.max(0.0, Math.min(mapSize, worldY));
        double n = Math.PI - 2.0 * Math.PI * clampedY / mapSize;
        return clampLatitude(Math.toDegrees(Math.atan(Math.sinh(n))));
    }

    public static GeoPoint worldToGeo(double worldX, double worldY, float zoom) {
        return new GeoPoint(worldYToLat(worldY, zoom), worldXToLon(worldX, zoom));
    }

    public static int wrapTileX(int tileX, int zoom) {
        int count = 1 << zoom;
        return ((tileX % count) + count) % count;
    }
}
