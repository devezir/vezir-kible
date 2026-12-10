package com.vezir.kible.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import com.vezir.kible.domain.TileMath;
import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.domain.model.MapLayer;

/**
 * Lightweight SharedPreferences wrapper using async apply() on API 9+,
 * continuous float zoom, selected map layer, and rotation mode.
 */
public final class AppPreferences {

    private static final String PREFS_NAME = "vezir_kible_prefs";
    private static final String KEY_LAT = "lat";
    private static final String KEY_LON = "lon";
    private static final String KEY_ZOOM = "zoom";
    private static final String KEY_ZOOM_FLOAT = "zoom_f";
    private static final String KEY_MANUAL = "manual_pin";
    private static final String KEY_HAS_POS = "has_pos";
    private static final String KEY_ONBOARDING_DONE = "onboarding_done";
    private static final String KEY_MAP_LAYER = "map_layer";
    private static final String KEY_COMPASS_FOLLOW = "compass_follow";
    private static final String KEY_SENSOR_MODE = "sensor_mode";
    private static final String KEY_PIN_LOCKED = "pin_locked";
    private static final String KEY_BUTTON_STYLE = "button_style";

    public static final GeoPoint NEUTRAL_MAP_CENTER = new GeoPoint(28.0, 35.0);
    public static final float DEFAULT_ZOOM_WITH_POS = 17.0f;
    public static final float DEFAULT_ZOOM_NEUTRAL = 4.0f;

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

    public GeoPoint getSavedPositionOrNull() {
        if (!hasSavedPosition()) {
            return null;
        }
        double lat = Double.longBitsToDouble(prefs.getLong(KEY_LAT, 0L));
        double lon = Double.longBitsToDouble(prefs.getLong(KEY_LON, 0L));
        return new GeoPoint(lat, lon);
    }

    public float getZoomFloat() {
        if (prefs.contains(KEY_ZOOM_FLOAT)) {
            return TileMath.clampZoom(prefs.getFloat(KEY_ZOOM_FLOAT, DEFAULT_ZOOM_WITH_POS));
        }
        if (prefs.contains(KEY_ZOOM)) {
            return TileMath.clampZoom((float) prefs.getInt(KEY_ZOOM, 15));
        }
        return hasSavedPosition() ? DEFAULT_ZOOM_WITH_POS : DEFAULT_ZOOM_NEUTRAL;
    }

    public void savePosition(GeoPoint point, boolean manual) {
        if (point == null) return;
        SharedPreferences.Editor editor = prefs.edit()
                .putBoolean(KEY_HAS_POS, true)
                .putBoolean(KEY_MANUAL, manual)
                .putLong(KEY_LAT, Double.doubleToRawLongBits(point.latitude))
                .putLong(KEY_LON, Double.doubleToRawLongBits(point.longitude));
        saveEditor(editor);
    }

    public void saveZoomFloat(float zoom) {
        saveEditor(prefs.edit().putFloat(KEY_ZOOM_FLOAT, TileMath.clampZoom(zoom)));
    }

    public MapLayer getMapLayer() {
        return MapLayer.fromId(prefs.getString(KEY_MAP_LAYER, MapLayer.OSM_STANDARD.id));
    }

    public void saveMapLayer(MapLayer layer) {
        if (layer == null) return;
        saveEditor(prefs.edit().putString(KEY_MAP_LAYER, layer.id));
    }

    public boolean isCompassFollowMode() {
        return prefs.getBoolean(KEY_COMPASS_FOLLOW, true);
    }

    public void saveCompassFollowMode(boolean enabled) {
        saveEditor(prefs.edit().putBoolean(KEY_COMPASS_FOLLOW, enabled));
    }

    public int getSensorMode() {
        return prefs.getInt(KEY_SENSOR_MODE, -1); // Default: MODE_OFF (Map Only)
    }

    public void saveSensorMode(int mode) {
        saveEditor(prefs.edit().putInt(KEY_SENSOR_MODE, mode));
    }

    public boolean isPinLocked() {
        return prefs.getBoolean(KEY_PIN_LOCKED, true);
    }

    public void savePinLocked(boolean locked) {
        saveEditor(prefs.edit().putBoolean(KEY_PIN_LOCKED, locked));
    }

    public int getButtonStyle() {
        return prefs.getInt(KEY_BUTTON_STYLE, 0); // 0=BOTH, 1=ICON, 2=TEXT
    }

    public void saveButtonStyle(int style) {
        saveEditor(prefs.edit().putInt(KEY_BUTTON_STYLE, style));
    }

    public boolean isOnboardingDismissed() {
        return prefs.getBoolean(KEY_ONBOARDING_DONE, false);
    }

    public void setOnboardingDismissed() {
        saveEditor(prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true));
    }

    private static void saveEditor(SharedPreferences.Editor editor) {
        if (Build.VERSION.SDK_INT >= 9) {
            Api9.apply(editor);
        } else {
            editor.commit();
        }
    }

    private static final class Api9 {
        static void apply(SharedPreferences.Editor editor) {
            editor.apply();
        }
    }
}
