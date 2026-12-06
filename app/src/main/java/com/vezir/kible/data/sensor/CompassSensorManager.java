package com.vezir.kible.data.sensor;

import android.content.Context;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.view.Surface;
import android.view.WindowManager;

import com.vezir.kible.domain.LowPassFilter;
import com.vezir.kible.domain.model.GeoPoint;

/**
 * Manages compass heading using Rotation Vector (API 9+, 4-element safe copy)
 * with Accelerometer+Magnetometer fallback (API 8+), tilt-aware axis remapping,
 * throttled geomagnetic declination, and calibration/interference detection.
 */
public final class CompassSensorManager implements SensorEventListener {

    public interface Listener {
        void onHeadingChanged(float trueNorthHeadingDeg);
        void onCalibrationWarning(boolean needsCalibration);
    }

    private static final float MIN_NORMAL_FIELD_UT = 20f;
    private static final float MAX_NORMAL_FIELD_UT = 70f;
    private static final double DECLINATION_REFRESH_DEG = 0.1;

    private final SensorManager sensorManager;
    private final WindowManager windowManager;
    private final Sensor rotationSensor;
    private final Sensor accelSensor;
    private final Sensor magSensor;
    private final LowPassFilter filter = new LowPassFilter(0.18f);

    private final float[] rotationVector4 = new float[4];
    private final float[] rotationMatrix = new float[9];
    private final float[] remappedMatrix = new float[9];
    private final float[] orientation = new float[3];
    private final float[] gravity = new float[3];
    private final float[] geomagnetic = new float[3];

    private boolean hasGravity;
    private boolean hasGeomagnetic;
    private float declinationDeg;
    private GeoPoint lastDeclinationPoint;
    private boolean lowAccuracyFlag;
    private boolean fieldAnomalyFlag;
    private boolean lastWarningState;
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
        if (sensorManager == null || !isCompassAvailable()) {
            return;
        }
        filter.reset();
        hasGravity = false;
        hasGeomagnetic = false;
        lowAccuracyFlag = false;
        fieldAnomalyFlag = false;
        lastWarningState = false;
        if (rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
            if (magSensor != null) {
                sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_NORMAL);
            }
        } else {
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
            sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI);
        }
    }

    public void stop() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        listener = null;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (listener == null) return;

        boolean matrixReady = false;
        if (Build.VERSION.SDK_INT >= 9 && event.sensor.getType() == Api9.TYPE_ROTATION_VECTOR) {
            int len = Math.min(event.values.length, 4);
            System.arraycopy(event.values, 0, rotationVector4, 0, len);
            if (len < 4) {
                rotationVector4[3] = 0f;
            }
            Api9.getRotationMatrixFromVector(rotationMatrix, rotationVector4);
            matrixReady = true;
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            smoothVector(event.values, gravity);
            hasGravity = true;
            if (hasGeomagnetic && rotationSensor == null) {
                matrixReady = SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic);
            }
        } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            float mx = event.values[0];
            float my = event.values[1];
            float mz = event.values[2];
            float magUt = (float) Math.sqrt(mx * mx + my * my + mz * mz);
            fieldAnomalyFlag = (magUt < MIN_NORMAL_FIELD_UT || magUt > MAX_NORMAL_FIELD_UT);
            notifyCalibrationIfChanged();

            if (rotationSensor == null) {
                smoothVector(event.values, geomagnetic);
                hasGeomagnetic = true;
                if (hasGravity) {
                    matrixReady = SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic);
                }
            }
        }

        if (!matrixReady) return;

        // Check pitch to support both flat and upright-held phone orientations
        SensorManager.getOrientation(rotationMatrix, orientation);
        float pitchDeg = (float) Math.toDegrees(orientation[1]);
        boolean upright = Math.abs(pitchDeg) > 45f;

        remapForDisplayRotation(upright);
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
        boolean warning = lowAccuracyFlag || fieldAnomalyFlag;
        if (warning != lastWarningState && listener != null) {
            lastWarningState = warning;
            listener.onCalibrationWarning(warning);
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
