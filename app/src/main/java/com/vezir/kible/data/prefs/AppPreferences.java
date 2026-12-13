package com.vezir.kible.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import com.vezir.kible.domain.LowPassFilter;
import com.vezir.kible.domain.TileMath;
import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.domain.model.MapLayer;

/**
 * SharedPreferences wrapper aligned with PLAN.md (with migration from older keys).
 */
public final class AppPreferences {

    private static final String PREFS_NAME = "vezir_kible_prefs";
    private static final String KEY_LAT = "lat";
    private static final String KEY_LON = "lon";
    private static final String KEY_ZOOM = "zoom";
    private static final String KEY_ZOOM_FLOAT = "zoom_f";
    private static final String KEY_MANUAL = "manual_pin";
    private static final String KEY_HAS_POS = "has_pos";
    private static final String KEY_MAP_LAYER = "map_layer";

    // PLAN.md keys
    private static final String KEY_COMPASS_TRUSTED = "compass_trusted";
    private static final String KEY_PIN_LOCKED = "pin_locked";
    private static final String KEY_MAP_FOLLOW = "map_follow";
    private static final String KEY_COMPASS_SENSITIVITY = "compass_sensitivity";
    private static final String KEY_COMPASS_MODE = "compass_mode";
    private static final String KEY_BUTTON_STYLE = "button_style";
    private static final String KEY_BUTTON_SIZE = "button_size";
    private static final String KEY_COMPACT_HUD = "compact_hud";
    private static final String KEY_TRUST_ONBOARDING_DONE = "trust_onboarding_done";
    private static final String KEY_HEALTH_WARNINGS_ENABLED = "health_warnings_enabled";
    private static final String KEY_VIBRATION_ENABLED = "vibration_enabled";
    private static final String KEY_LAST_TEST_DELTA = "last_test_delta";
    private static final String KEY_HUD_POSITION = "hud_position";

    public static final int HUD_TOP = 0;
    public static final int HUD_BOTTOM = 1;
    public static final int HUD_HIDDEN = 2;

    // Legacy keys for migration
    private static final String LEGACY_SENSOR_MODE = "sensor_mode";
    private static final String LEGACY_COMPASS_FOLLOW = "compass_follow";
    private static final String LEGACY_ONBOARDING = "onboarding_done";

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

    public boolean isCompassTrusted() {
        if (prefs.contains(KEY_COMPASS_TRUSTED)) {
            return prefs.getBoolean(KEY_COMPASS_TRUSTED, false);
        }
        if (prefs.contains(LEGACY_SENSOR_MODE)) {
            return prefs.getInt(LEGACY_SENSOR_MODE, -1) >= 0;
        }
        return false;
    }

    public void saveCompassTrusted(boolean trusted) {
        saveEditor(prefs.edit().putBoolean(KEY_COMPASS_TRUSTED, trusted));
    }

    public int getCompassMode() {
        if (prefs.contains(KEY_COMPASS_MODE)) {
            return prefs.getInt(KEY_COMPASS_MODE, 0);
        }
        if (prefs.contains(LEGACY_SENSOR_MODE)) {
            int legacy = prefs.getInt(LEGACY_SENSOR_MODE, 0);
            return legacy < 0 ? 0 : legacy;
        }
        return 0;
    }

    public void saveCompassMode(int mode) {
        saveEditor(prefs.edit().putInt(KEY_COMPASS_MODE, mode));
    }

    public int getCompassSensitivity() {
        return prefs.getInt(KEY_COMPASS_SENSITIVITY, LowPassFilter.SENSITIVITY_BALANCED);
    }

    public void saveCompassSensitivity(int level) {
        saveEditor(prefs.edit().putInt(KEY_COMPASS_SENSITIVITY, level));
    }

    public boolean isMapFollow() {
        if (prefs.contains(KEY_MAP_FOLLOW)) {
            return prefs.getBoolean(KEY_MAP_FOLLOW, true);
        }
        return prefs.getBoolean(LEGACY_COMPASS_FOLLOW, true);
    }

    public void saveMapFollow(boolean follow) {
        saveEditor(prefs.edit().putBoolean(KEY_MAP_FOLLOW, follow));
    }

    public boolean isPinLocked() {
        return prefs.getBoolean(KEY_PIN_LOCKED, true);
    }

    public void savePinLocked(boolean locked) {
        saveEditor(prefs.edit().putBoolean(KEY_PIN_LOCKED, locked));
    }

    public int getButtonStyle() {
        return prefs.getInt(KEY_BUTTON_STYLE, 0);
    }

    public void saveButtonStyle(int style) {
        saveEditor(prefs.edit().putInt(KEY_BUTTON_STYLE, style));
    }

    public int getButtonSize() {
        return prefs.getInt(KEY_BUTTON_SIZE, 1); // 0=Small, 1=Normal, 2=Large
    }

    public void saveButtonSize(int size) {
        saveEditor(prefs.edit().putInt(KEY_BUTTON_SIZE, size));
    }

    public boolean isCompactHud() {
        return prefs.getBoolean(KEY_COMPACT_HUD, false);
    }

    public void saveCompactHud(boolean compact) {
        saveEditor(prefs.edit().putBoolean(KEY_COMPACT_HUD, compact));
    }

    public boolean isTrustOnboardingDone() {
        if (prefs.contains(KEY_TRUST_ONBOARDING_DONE)) {
            return prefs.getBoolean(KEY_TRUST_ONBOARDING_DONE, false);
        }
        return prefs.getBoolean(LEGACY_ONBOARDING, false);
    }

    public void setTrustOnboardingDone() {
        saveEditor(prefs.edit().putBoolean(KEY_TRUST_ONBOARDING_DONE, true));
    }

    public boolean areHealthWarningsEnabled() {
        return prefs.getBoolean(KEY_HEALTH_WARNINGS_ENABLED, true);
    }

    public void saveHealthWarningsEnabled(boolean enabled) {
        saveEditor(prefs.edit().putBoolean(KEY_HEALTH_WARNINGS_ENABLED, enabled));
    }

    public boolean isVibrationEnabled() {
        return prefs.getBoolean(KEY_VIBRATION_ENABLED, true);
    }

    public void saveVibrationEnabled(boolean enabled) {
        saveEditor(prefs.edit().putBoolean(KEY_VIBRATION_ENABLED, enabled));
    }

    public float getLastTestDelta() {
        return prefs.getFloat(KEY_LAST_TEST_DELTA, -1f);
    }

    public void saveLastTestDelta(float deltaDeg) {
        saveEditor(prefs.edit().putFloat(KEY_LAST_TEST_DELTA, deltaDeg));
    }

    public int getHudPosition() {
        int pos = prefs.getInt(KEY_HUD_POSITION, HUD_TOP);
        return (pos < HUD_TOP || pos > HUD_HIDDEN) ? HUD_TOP : pos;
    }

    public void saveHudPosition(int pos) {
        saveEditor(prefs.edit().putInt(KEY_HUD_POSITION, pos));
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
