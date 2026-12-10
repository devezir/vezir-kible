package com.vezir.kible.data.sensor;

import android.content.Context;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.WindowManager;

import com.vezir.kible.domain.LowPassFilter;
import com.vezir.kible.domain.model.GeoPoint;

/**
 * Manages compass heading with selectable sensor modes:
 * - MODE_AUTO: Rotation Vector (API 9+) with 2-second watchdog fallback to Accel+Mag
 * - MODE_ROTATION_VECTOR: Force Rotation Vector
 * - MODE_ACCEL_MAG: Force Accelerometer + Magnetometer
 * Includes 3-element Rotation Vector fix, upright pitch hysteresis, and calibration detection.
 */
public final class CompassSensorManager implements SensorEventListener {

    public static final int MODE_OFF = -1;
    public static final int MODE_AUTO = 0;
    public static final int MODE_ROTATION_VECTOR = 1;
    public static final int MODE_ACCEL_MAG = 2;

    public static final int HEALTH_GOOD = 0;
    public static final int HEALTH_UNSTABLE = 1;
    public static final int HEALTH_INTERFERENCE = 2;

    public interface Listener {
        void onHeadingChanged(float trueNorthHeadingDeg);
        void onHealthChanged(int healthState);
    }

    private static final float MIN_NORMAL_FIELD_UT = 20f;
    private static final float MAX_NORMAL_FIELD_UT = 70f;
    private static final double DECLINATION_REFRESH_DEG = 0.1;
    private static final long WATCHDOG_DELAY_MS = 2000L;

    private final SensorManager sensorManager;
    private final WindowManager windowManager;
    private final Sensor rotationSensor;
    private final Sensor accelSensor;
    private final Sensor magSensor;
    private final LowPassFilter filter = new LowPassFilter(0.18f);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final WatchdogRunnable watchdogRunnable = new WatchdogRunnable(this);

    private final float[] rotationVector3 = new float[3];
    private final float[] rotationVector4 = new float[4];
    private final float[] rotationMatrix = new float[9];
    private final float[] remappedMatrix = new float[9];
    private final float[] orientation = new float[3];
    private final float[] gravity = new float[3];
    private final float[] geomagnetic = new float[3];

    private int requestedMode = MODE_OFF;
    private boolean usingRotationVector;
    private boolean receivedRotationEvent;
    private boolean uprightState;

    private boolean hasGravity;
    private boolean hasGeomagnetic;
    private float declinationDeg;
    private GeoPoint lastDeclinationPoint;
    private boolean lowAccuracyFlag;
    private boolean fieldAnomalyFlag;
    private int lastHealthState = -1;
    private Listener listener;

    public CompassSensorManager(Context context) {
        this.sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (sensorManager != null) {
            this.rotationSensor = Build.VERSION.SDK_INT >= 9
                    ? Api9.getRotationVectorSensor(sensorManager)
                    : null;
            this.accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            this.magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        } else {
            this.rotationSensor = null;
            this.accelSensor = null;
            this.magSensor = null;
        }
    }

    public boolean isCompassAvailable() {
        return rotationSensor != null || (accelSensor != null && magSensor != null);
    }

    public boolean hasRotationVector() {
        return rotationSensor != null;
    }

    public boolean hasAccelMag() {
        return accelSensor != null && magSensor != null;
    }

    public void setMode(int mode) {
        this.requestedMode = mode;
    }

    public int getMode() {
        return requestedMode;
    }

    public void updateDeclination(GeoPoint point) {
        if (point == null) return;
        if (lastDeclinationPoint != null
                && Math.abs(point.latitude - lastDeclinationPoint.latitude) < DECLINATION_REFRESH_DEG
                && Math.abs(point.longitude - lastDeclinationPoint.longitude) < DECLINATION_REFRESH_DEG) {
            return;
        }
        lastDeclinationPoint = point;
        GeomagneticField field = new GeomagneticField(
                (float) point.latitude,
                (float) point.longitude,
                0f,
                System.currentTimeMillis()
        );
        this.declinationDeg = field.getDeclination();
    }

    public void start(Listener listener) {
        this.listener = listener;
        mainHandler.removeCallbacks(watchdogRunnable);
        if (requestedMode == MODE_OFF || sensorManager == null || !isCompassAvailable()) {
            stop();
            return;
        }
        sensorManager.unregisterListener(this);
        filter.reset();
        hasGravity = false;
        hasGeomagnetic = false;
        lowAccuracyFlag = false;
        fieldAnomalyFlag = false;
        lastHealthState = -1;
        receivedRotationEvent = false;
        uprightState = false;

        boolean wantRotation = (requestedMode == MODE_ROTATION_VECTOR && rotationSensor != null)
                || (requestedMode == MODE_AUTO && rotationSensor != null);

        if (wantRotation) {
            usingRotationVector = true;
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
            if (magSensor != null) {
                sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_NORMAL);
            }
            if (requestedMode == MODE_AUTO && hasAccelMag()) {
                mainHandler.postDelayed(watchdogRunnable, WATCHDOG_DELAY_MS);
            }
        } else if (hasAccelMag()) {
            usingRotationVector = false;
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
            sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI);
        }
    }

    public void stop() {
        mainHandler.removeCallbacks(watchdogRunnable);
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        listener = null;
    }

    void onWatchdogTimeout() {
        if (listener == null || receivedRotationEvent || !usingRotationVector || !hasAccelMag()) {
            return;
        }
        // Fallback to classic Accel + Mag when Rotation Vector stays silent
        sensorManager.unregisterListener(this);
        usingRotationVector = false;
        hasGravity = false;
        hasGeomagnetic = false;
        sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
        sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (listener == null) return;

        boolean matrixReady = false;
        if (usingRotationVector && Build.VERSION.SDK_INT >= 9 && event.sensor.getType() == Api9.TYPE_ROTATION_VECTOR) {
            receivedRotationEvent = true;
            mainHandler.removeCallbacks(watchdogRunnable);
            if (event.values.length == 3) {
                System.arraycopy(event.values, 0, rotationVector3, 0, 3);
                Api9.getRotationMatrixFromVector(rotationMatrix, rotationVector3);
            } else {
                int len = Math.min(event.values.length, 4);
                System.arraycopy(event.values, 0, rotationVector4, 0, len);
                Api9.getRotationMatrixFromVector(rotationMatrix, rotationVector4);
            }
            matrixReady = true;
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            smoothVector(event.values, gravity);
            hasGravity = true;
            if (hasGeomagnetic && !usingRotationVector) {
                matrixReady = SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic);
            }
        } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            float mx = event.values[0];
            float my = event.values[1];
            float mz = event.values[2];
            float magUt = (float) Math.sqrt(mx * mx + my * my + mz * mz);
            fieldAnomalyFlag = (magUt < MIN_NORMAL_FIELD_UT || magUt > MAX_NORMAL_FIELD_UT);
            notifyCalibrationIfChanged();

            if (!usingRotationVector) {
                smoothVector(event.values, geomagnetic);
                hasGeomagnetic = true;
                if (hasGravity) {
                    matrixReady = SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic);
                }
            }
        }

        if (!matrixReady) return;

        SensorManager.getOrientation(rotationMatrix, orientation);
        float absPitchDeg = Math.abs((float) Math.toDegrees(orientation[1]));
        if (!uprightState && absPitchDeg > 55f) {
            uprightState = true;
        } else if (uprightState && absPitchDeg < 35f) {
            uprightState = false;
        }

        remapForDisplayRotation(uprightState);
        SensorManager.getOrientation(remappedMatrix, orientation);
        float magneticAzimuth = (float) Math.toDegrees(orientation[0]);
        float trueNorthAzimuth = filter.filterAngle(magneticAzimuth + declinationDeg);
        listener.onHeadingChanged(trueNorthAzimuth);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        if (sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD
                || (Build.VERSION.SDK_INT >= 9 && sensor.getType() == Api9.TYPE_ROTATION_VECTOR)) {
            lowAccuracyFlag = (accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE
                    || accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW);
            notifyCalibrationIfChanged();
        }
    }

    private void notifyCalibrationIfChanged() {
        int health = HEALTH_GOOD;
        if (fieldAnomalyFlag) {
            health = HEALTH_INTERFERENCE;
        } else if (lowAccuracyFlag) {
            health = HEALTH_UNSTABLE;
        }
        if (health != lastHealthState && listener != null) {
            lastHealthState = health;
            listener.onHealthChanged(health);
        }
    }

    private void remapForDisplayRotation(boolean upright) {
        int rotation = Surface.ROTATION_0;
        if (windowManager != null && windowManager.getDefaultDisplay() != null) {
            rotation = windowManager.getDefaultDisplay().getRotation();
        }
        int axisX = SensorManager.AXIS_X;
        int axisY = upright ? SensorManager.AXIS_Z : SensorManager.AXIS_Y;
        if (rotation == Surface.ROTATION_90) {
            axisX = upright ? SensorManager.AXIS_Z : SensorManager.AXIS_Y;
            axisY = SensorManager.AXIS_MINUS_X;
        } else if (rotation == Surface.ROTATION_180) {
            axisX = SensorManager.AXIS_MINUS_X;
            axisY = upright ? SensorManager.AXIS_MINUS_Z : SensorManager.AXIS_MINUS_Y;
        } else if (rotation == Surface.ROTATION_270) {
            axisX = upright ? SensorManager.AXIS_MINUS_Z : SensorManager.AXIS_MINUS_Y;
            axisY = SensorManager.AXIS_X;
        }
        SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedMatrix);
    }

    private static void smoothVector(float[] input, float[] output) {
        final float alpha = 0.25f;
        output[0] = output[0] + alpha * (input[0] - output[0]);
        output[1] = output[1] + alpha * (input[1] - output[1]);
        output[2] = output[2] + alpha * (input[2] - output[2]);
    }

    private static final class WatchdogRunnable implements Runnable {
        private final CompassSensorManager manager;

        WatchdogRunnable(CompassSensorManager manager) {
            this.manager = manager;
        }

        @Override
        public void run() {
            manager.onWatchdogTimeout();
        }
    }

    private static final class Api9 {
        static final int TYPE_ROTATION_VECTOR = Sensor.TYPE_ROTATION_VECTOR;

        static Sensor getRotationVectorSensor(SensorManager sm) {
            return sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }

        static void getRotationMatrixFromVector(float[] matrix, float[] vector) {
            SensorManager.getRotationMatrixFromVector(matrix, vector);
        }
    }
}
