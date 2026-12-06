package com.vezir.kible.domain.model;

/**
 * Immutable geographic coordinate (WGS84 latitude and longitude in degrees).
 */
public final class GeoPoint {
    public final double latitude;
    public final double longitude;

    public GeoPoint(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GeoPoint)) return false;
        GeoPoint other = (GeoPoint) o;
        return Double.compare(latitude, other.latitude) == 0
                && Double.compare(longitude, other.longitude) == 0;
    }

    @Override
    public int hashCode() {
        long latBits = Double.doubleToLongBits(latitude);
        long lonBits = Double.doubleToLongBits(longitude);
        int result = (int) (latBits ^ (latBits >>> 32));
        return 31 * result + (int) (lonBits ^ (lonBits >>> 32));
    }
}
