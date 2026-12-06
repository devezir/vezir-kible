package com.vezir.kible.platform;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * Runtime permission compatibility for API 8 through API 35+.
 */
public final class PermissionCompat {

    public static final int REQUEST_COARSE_LOCATION = 1001;

    private PermissionCompat() {
    }

    public static boolean hasCoarseLocationPermission(Context context) {
        if (Build.VERSION.SDK_INT < 23) {
            return true;
        }
        return Api23.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static void requestCoarseLocation(Activity activity) {
        if (Build.VERSION.SDK_INT >= 23) {
            Api23.requestPermissions(
                    activity,
                    new String[]{Manifest.permission.ACCESS_COARSE_LOCATION},
                    REQUEST_COARSE_LOCATION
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
