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
import com.vezir.kible.domain.compass.CompassDiagnostics;
import com.vezir.kible.domain.compass.CompassHealth;
import com.vezir.kible.domain.model.GeoPoint;

/**
 * Manages compass heading with selectable sensor modes (Auto / RotationVector / Accel+Mag),
 * sensitivity levels, 3-element RotationVector fix, upright pitch hysteresis,
 * and CompassDiagnostics health evaluation.
 */
public final class CompassSensorManager implements SensorEventListener {

    public static final int MODE_AUTO = 0;
    public static final int MODE_ROTATION_VECTOR = 1;
    public static final int MODE_ACCEL_MAG = 2;

    public interface Listener {
        void onHeadingChanged(float trueNorthHeadingDeg);
        void onCompassHealth(int healthState);
    }

    private static final double DECLINATION_REFRESH_DEG = 0.1;
    private static final long WATCHDOG_DELAY_MS = 2000L;

    private final SensorManager sensorManager;
    private final WindowManager windowManager;
    private final Sensor rotationSensor;
    private final Sensor accelSensor;
    private final Sensor magSensor;
    private final LowPassFilter filter = new LowPassFilter(LowPassFilter.alphaForSensitivity(LowPassFilter.SENSITIVITY_BALANCED));
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final WatchdogRunnable watchdogRunnable = new WatchdogRunnable(this);

    private final float[] rotationVector3 = new float[3];
    private final float[] rotationVector4 = new float[4];
    private final float[] rotationMatrix = new float[9];
    private final float[] remappedMatrix = new float[9];
    private final float[] orientation = new float[3];
    private final float[] gravity = new float[3];
    private final float[] geomagnetic = new float[3];

    private int requestedMode = MODE_AUTO;
    private int sensitivityLevel = LowPassFilter.SENSITIVITY_BALANCED;
    private boolean running;
    private boolean usingRotationVector;
    private boolean receivedRotationEvent;
    private boolean uprightState;

    private boolean hasGravity;
    private boolean hasGeomagnetic;
    private float declinationDeg;
    private GeoPoint lastDeclinationPoint;

    private long startTimeMs;
    private long lastEventMs;
    private long rateWindowStartMs;
    private int rateEventCount;
    private float sampleRateHz;
    private float lastFieldUt;
    private boolean hasFieldReading;
    private int lastAccuracy = -1;
    private boolean hasAccuracyReading;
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

    public boolean isRunning() {
        return running;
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

    public void setSensitivity(int level) {
        this.sensitivityLevel = level;
        this.filter.setAlpha(LowPassFilter.alphaForSensitivity(level));
    }

    public int getSensitivity() {
        return sensitivityLevel;
    }

    public String getActiveSensorName() {
        if (!isCompassAvailable()) return "None";
        return usingRotationVector ? "RotationVector" : "Accel+Mag";
    }

    public float getLastFieldUt() {
        return lastFieldUt;
    }

    public int getLastAccuracy() {
        return lastAccuracy;
    }

    public float getSampleRateHz() {
        return sampleRateHz;
    }

    public float getDeclinationDeg() {
        return declinationDeg;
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
        if (sensorManager == null || !isCompassAvailable()) {
            running = false;
            if (listener != null) {
                listener.onCompassHealth(CompassHealth.UNAVAILABLE);
            }
            return;
        }
        sensorManager.unregisterListener(this);
        filter.reset();
        hasGravity = false;
        hasGeomagnetic = false;
        hasFieldReading = false;
        hasAccuracyReading = false;
        lastHealthState = -1;
        receivedRotationEvent = false;
        uprightState = false;
        startTimeMs = System.currentTimeMillis();
        lastEventMs = 0L;
        rateWindowStartMs = startTimeMs;
        rateEventCount = 0;
        sampleRateHz = 0f;
        running = true;

        boolean wantRotation = (requestedMode == MODE_ROTATION_VECTOR && rotationSensor != null)
                || (requestedMode == MODE_AUTO && rotationSensor != null);

        if (wantRotation) {
            usingRotationVector = true;
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
            if (magSensor != null) {
                sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_NORMAL);
            }
        } else if (hasAccelMag()) {
            usingRotationVector = false;
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
            sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI);
        }
        mainHandler.postDelayed(watchdogRunnable, WATCHDOG_DELAY_MS);
    }

    public void stop() {
        running = false;
        mainHandler.removeCallbacks(watchdogRunnable);
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        listener = null;
    }

    void onWatchdogTick() {
        if (!running || listener == null) {
            return;
        }
        if (requestedMode == MODE_AUTO && usingRotationVector && !receivedRotationEvent && hasAccelMag()) {
            sensorManager.unregisterListener(this);
            usingRotationVector = false;
            hasGravity = false;
            hasGeomagnetic = false;
            startTimeMs = System.currentTimeMillis();
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
            sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI);
            mainHandler.postDelayed(watchdogRunnable, WATCHDOG_DELAY_MS);
            return;
        }
        evaluateAndNotifyHealth();
        mainHandler.postDelayed(watchdogRunnable, WATCHDOG_DELAY_MS);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!running || listener == null) return;

        long now = System.currentTimeMillis();
        boolean matrixReady = false;

        if (usingRotationVector && Build.VERSION.SDK_INT >= 9 && event.sensor.getType() == Api9.TYPE_ROTATION_VECTOR) {
            receivedRotationEvent = true;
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
            lastFieldUt = (float) Math.sqrt(mx * mx + my * my + mz * mz);
            hasFieldReading = true;

            if (!usingRotationVector) {
                smoothVector(event.values, geomagnetic);
                hasGeomagnetic = true;
                if (hasGravity) {
                    matrixReady = SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic);
                }
            }
        }

        if (matrixReady) {
            lastEventMs = now;
            rateEventCount++;
            long elapsed = now - rateWindowStartMs;
            if (elapsed >= 1000L) {
                sampleRateHz = (rateEventCount * 1000f) / elapsed;
                rateWindowStartMs = now;
                rateEventCount = 0;
            }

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

        evaluateAndNotifyHealth();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        if (!running) return;
        if (sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD
                || (Build.VERSION.SDK_INT >= 9 && sensor.getType() == Api9.TYPE_ROTATION_VECTOR)) {
            lastAccuracy = accuracy;
            hasAccuracyReading = true;
            evaluateAndNotifyHealth();
        }
    }

    private void evaluateAndNotifyHealth() {
        if (!running || listener == null) return;
        int health = CompassDiagnostics.evaluateHealth(
                isCompassAvailable(),
                running,
                startTimeMs,
                lastEventMs,
                System.currentTimeMillis(),
                lastFieldUt,
                hasFieldReading,
                lastAccuracy,
                hasAccuracyReading
        );
        if (health != lastHealthState) {
            lastHealthState = health;
            listener.onCompassHealth(health);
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
            manager.onWatchdogTick();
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
