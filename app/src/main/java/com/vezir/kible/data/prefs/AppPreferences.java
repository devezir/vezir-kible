package com.vezir.kible.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import com.vezir.kible.domain.TileMath;
import com.vezir.kible.domain.model.GeoPoint;

/**
 * Lightweight SharedPreferences wrapper for persisting last position, manual pin state, and zoom.
 */
public final class AppPreferences {

    private static final String PREFS_NAME = "vezir_kible_prefs";
    private static final String KEY_LAT = "lat";
    private static final String KEY_LON = "lon";
    private static final String KEY_ZOOM = "zoom";
    private static final String KEY_MANUAL = "manual_pin";
    private static final String KEY_HAS_POS = "has_pos";

    // Default fallback: Istanbul center before first location fix
    private static final double DEFAULT_LAT = 41.0082;
    private static final double DEFAULT_LON = 28.9784;
    private static final int DEFAULT_ZOOM = 15;

    private final SharedPreferences prefs;

    public AppPreferences(Context context) {
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public boolean hasSavedPosition() {
        return prefs.getBoolean(KEY_HAS_POS, false);
    }

    public boolean isManualPin() {
        return prefs.getBoolean(KEY_MANUAL, false);
    }

    public GeoPoint getPosition() {
        if (!hasSavedPosition()) {
            return new GeoPoint(DEFAULT_LAT, DEFAULT_LON);
        }
        double lat = Double.longBitsToDouble(prefs.getLong(KEY_LAT, Double.doubleToRawLongBits(DEFAULT_LAT)));
        double lon = Double.longBitsToDouble(prefs.getLong(KEY_LON, Double.doubleToRawLongBits(DEFAULT_LON)));
        return new GeoPoint(lat, lon);
    }

    public int getZoom() {
        return TileMath.clampZoom(prefs.getInt(KEY_ZOOM, DEFAULT_ZOOM));
    }

    public void savePosition(GeoPoint point, boolean manual) {
        prefs.edit()
                .putBoolean(KEY_HAS_POS, true)
                .putBoolean(KEY_MANUAL, manual)
                .putLong(KEY_LAT, Double.doubleToRawLongBits(point.latitude))
                .putLong(KEY_LON, Double.doubleToRawLongBits(point.longitude))
                .commit();
    }

    public void saveZoom(int zoom) {
        prefs.edit().putInt(KEY_ZOOM, TileMath.clampZoom(zoom)).commit();
    }
}
