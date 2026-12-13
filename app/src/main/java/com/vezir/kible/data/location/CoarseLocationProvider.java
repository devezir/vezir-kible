package com.vezir.kible.data.location;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;

import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.platform.PermissionCompat;

/**
 * Provides combined GPS + Network + Passive location with best-fix selection
 * and horizontal accuracy reporting.
 */
public final class CoarseLocationProvider implements LocationListener {

    public interface Listener {
        void onLocationFix(GeoPoint point, float accuracyMeters);
    }

    private static final long TWO_MINUTES_MS = 120000L;

    private final Context context;
    private final LocationManager locationManager;
    private Listener listener;
    private Location currentBestLocation;
    private boolean listening;

    public CoarseLocationProvider(Context context) {
        this.context = context.getApplicationContext();
        this.locationManager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
    }

    @Override
    public void onLocationChanged(Location location) {
        if (location != null && isBetterLocation(location, currentBestLocation)) {
            currentBestLocation = location;
            if (listener != null) {
                float acc = location.hasAccuracy() ? location.getAccuracy() : -1f;
                listener.onLocationFix(new GeoPoint(location.getLatitude(), location.getLongitude()), acc);
            }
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

    public GeoPoint getLastKnownPoint() {
        Location best = getBestLastKnownLocation();
        return best != null ? new GeoPoint(best.getLatitude(), best.getLongitude()) : null;
    }

    public float getLastKnownAccuracy() {
        Location best = getBestLastKnownLocation();
        return (best != null && best.hasAccuracy()) ? best.getAccuracy() : -1f;
    }

    private Location getBestLastKnownLocation() {
        if (locationManager == null || !PermissionCompat.hasLocationPermission(context)) {
            return null;
        }
        Location best = currentBestLocation;
        Location gps = safeLastKnown(LocationManager.GPS_PROVIDER);
        if (gps != null && isBetterLocation(gps, best)) best = gps;
        Location net = safeLastKnown(LocationManager.NETWORK_PROVIDER);
        if (net != null && isBetterLocation(net, best)) best = net;
        Location pas = safeLastKnown(LocationManager.PASSIVE_PROVIDER);
        if (pas != null && isBetterLocation(pas, best)) best = pas;
        return best;
    }

    public void start(Listener listener) {
        this.listener = listener;
        if (listening || locationManager == null || !PermissionCompat.hasLocationPermission(context)) {
            return;
        }
        try {
            Location last = getBestLastKnownLocation();
            if (last != null) {
                currentBestLocation = last;
                if (listener != null) {
                    float acc = last.hasAccuracy() ? last.getAccuracy() : -1f;
                    listener.onLocationFix(new GeoPoint(last.getLatitude(), last.getLongitude()), acc);
                }
            }
            if (isProviderAvailable(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER, 1500L, 2f, this);
                listening = true;
            }
            if (isProviderAvailable(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER, 5000L, 20f, this);
                listening = true;
            }
            if (!listening && isProviderAvailable(LocationManager.PASSIVE_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.PASSIVE_PROVIDER, 15000L, 20f, this);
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

    private static boolean isBetterLocation(Location candidate, Location currentBest) {
        if (currentBest == null) return true;

        long timeDelta = candidate.getTime() - currentBest.getTime();
        boolean isSignificantlyNewer = timeDelta > TWO_MINUTES_MS;
        boolean isSignificantlyOlder = timeDelta < -TWO_MINUTES_MS;
        boolean isNewer = timeDelta > 0;

        if (isSignificantlyNewer) return true;
        if (isSignificantlyOlder) return false;

        int accuracyDelta = (int) (candidate.getAccuracy() - currentBest.getAccuracy());
        boolean isMoreAccurate = accuracyDelta < 0;
        boolean isLessAccurate = accuracyDelta > 0;
        boolean isSignificantlyLessAccurate = accuracyDelta > 200;

        if (isMoreAccurate) return true;
        if (isNewer && !isLessAccurate) return true;
        return isNewer && !isSignificantlyLessAccurate && isSameProvider(candidate.getProvider(), currentBest.getProvider());
    }

    private static boolean isSameProvider(String a, String b) {
        if (a == null) return b == null;
        return a.equals(b);
    }
}
