package com.vezir.kible.data.location;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;

import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.platform.PermissionCompat;

/**
 * Provides approximate (coarse) location using network/passive providers only.
 * Never requests fine GPS hardware.
 */
public final class CoarseLocationProvider implements LocationListener {

    public interface Listener {
        void onCoarseLocation(GeoPoint point);
    }

    private final Context context;
    private final LocationManager locationManager;
    private Listener listener;
    private boolean listening;

    @Override
    public void onLocationChanged(Location location) {
        if (location != null && listener != null) {
            listener.onCoarseLocation(new GeoPoint(location.getLatitude(), location.getLongitude()));
        }
    }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) {
    }

    @Override
    public void onProviderEnabled(String provider) {
    }

    @Override
    public void onProviderDisabled(String provider) {
    }

    public CoarseLocationProvider(Context context) {
        this.context = context.getApplicationContext();
        this.locationManager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
    }

    public GeoPoint getLastKnownCoarse() {
        if (locationManager == null || !PermissionCompat.hasCoarseLocationPermission(context)) {
            return null;
        }
        try {
            Location best = pickBetter(
                    safeLastKnown(LocationManager.NETWORK_PROVIDER),
                    safeLastKnown(LocationManager.PASSIVE_PROVIDER)
            );
            if (best != null) {
                return new GeoPoint(best.getLatitude(), best.getLongitude());
            }
        } catch (SecurityException ignored) {
        }
        return null;
    }

    public void start(Listener listener) {
        this.listener = listener;
        if (listening || locationManager == null || !PermissionCompat.hasCoarseLocationPermission(context)) {
            return;
        }
        try {
            GeoPoint last = getLastKnownCoarse();
            if (last != null && listener != null) {
                listener.onCoarseLocation(last);
            }
            if (isProviderAvailable(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER, 15000L, 100f, this);
                listening = true;
            } else if (isProviderAvailable(LocationManager.PASSIVE_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.PASSIVE_PROVIDER, 30000L, 100f, this);
                listening = true;
            }
        } catch (SecurityException ignored) {
        } catch (IllegalArgumentException ignored) {
        }
    }

    public void stop() {
        if (listening && locationManager != null) {
            try {
                locationManager.removeUpdates(this);
            } catch (SecurityException ignored) {
            }
        }
        listening = false;
        listener = null;
    }

    private Location safeLastKnown(String provider) {
        try {
            if (isProviderAvailable(provider)) {
                return locationManager.getLastKnownLocation(provider);
            }
        } catch (SecurityException ignored) {
        } catch (IllegalArgumentException ignored) {
        }
        return null;
    }

    private boolean isProviderAvailable(String provider) {
        try {
            return locationManager.getProvider(provider) != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static Location pickBetter(Location a, Location b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.getTime() >= b.getTime() ? a : b;
    }
}
