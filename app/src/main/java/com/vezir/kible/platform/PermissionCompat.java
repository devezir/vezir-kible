package com.vezir.kible.platform;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * Runtime permission compatibility for API 8 through API 35+ (Fine + Coarse location).
 */
public final class PermissionCompat {

    public static final int REQUEST_LOCATION = 1001;

    private PermissionCompat() {
    }

    public static boolean hasLocationPermission(Context context) {
        if (Build.VERSION.SDK_INT < 23) {
            return true;
        }
        return Api23.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || Api23.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static void requestLocation(Activity activity) {
        if (Build.VERSION.SDK_INT >= 23) {
            Api23.requestPermissions(
                    activity,
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    REQUEST_LOCATION
            );
        }
    }

    private static final class Api23 {
        static int checkSelfPermission(Context context, String permission) {
            return context.checkSelfPermission(permission);
        }

        static void requestPermissions(Activity activity, String[] permissions, int requestCode) {
            activity.requestPermissions(permissions, requestCode);
        }
    }
}
