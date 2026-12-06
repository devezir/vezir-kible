package com.vezir.kible.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import com.vezir.kible.domain.TileMath;
import com.vezir.kible.domain.model.GeoPoint;

/**
 * Lightweight SharedPreferences wrapper using async apply() on API 9+
 * and explicit null when no location has been determined yet.
 */
public final class AppPreferences {

    private static final String PREFS_NAME = "vezir_kible_prefs";
    private static final String KEY_LAT = "lat";
    private static final String KEY_LON = "lon";
    private static final String KEY_ZOOM = "zoom";
    private static final String KEY_MANUAL = "manual_pin";
    private static final String KEY_HAS_POS = "has_pos";
    private static final String KEY_ONBOARDING_DONE = "onboarding_done";

    public static final GeoPoint NEUTRAL_MAP_CENTER = new GeoPoint(28.0, 35.0);
    public static final int DEFAULT_ZOOM_WITH_POS = 15;
    public static final int DEFAULT_ZOOM_NEUTRAL = 4;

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

    public int getZoom() {
        int fallback = hasSavedPosition() ? DEFAULT_ZOOM_WITH_POS : DEFAULT_ZOOM_NEUTRAL;
        return TileMath.clampZoom(prefs.getInt(KEY_ZOOM, fallback));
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

    public void saveZoom(int zoom) {
        saveEditor(prefs.edit().putInt(KEY_ZOOM, TileMath.clampZoom(zoom)));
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
