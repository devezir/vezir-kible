package com.vezir.kible.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.vezir.kible.R;
import com.vezir.kible.data.location.CoarseLocationProvider;
import com.vezir.kible.data.map.TileRepository;
import com.vezir.kible.data.prefs.AppPreferences;
import com.vezir.kible.data.sensor.CompassSensorManager;
import com.vezir.kible.domain.TileMath;
import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.domain.model.MapLayer;
import com.vezir.kible.platform.NetworkCompat;
import com.vezir.kible.platform.PermissionCompat;
import com.vezir.kible.platform.WindowCompat;

/**
 * Thin Activity host for Vezir Kible.
 */
public final class MainActivity extends Activity implements
        View.OnClickListener,
        DialogInterface.OnClickListener,
        WindowCompat.InsetsConsumer,
        QiblaMapView.MapInteractionListener,
        CoarseLocationProvider.Listener,
        CompassSensorManager.Listener {

    private static final long ALIGNMENT_VIBRATION_COOLDOWN_MS = 4000L;
    private static final int DIALOG_LAYER = 1;
    private static final int DIALOG_SENSOR = 2;

    private AppPreferences prefs;
    private TileRepository tileRepository;
    private CoarseLocationProvider locationProvider;
    private CompassSensorManager compassManager;
    private Vibrator vibrator;
    private final QiblaStateController state = new QiblaStateController();

    private QiblaMapView mapView;
    private LinearLayout topHudCard;
    private LinearLayout onboardingCard;
    private LinearLayout bottomBar;
    private LinearLayout zoomControls;

    private TextView txtQiblaAngle;
    private TextView txtHeadingAngle;
    private TextView txtSunAngle;
    private TextView txtDistance;
    private TextView txtNearKaaba;
    private TextView txtAligned;
    private TextView txtStatus;
    private TextView txtAttribution;
    private Button btnGrantPermission;
    private Button btnZoomIn;
    private Button btnZoomOut;
    private Button btnRecenter;
    private Button btnLayer;
    private Button btnSensor;
    private Button btnRotationMode;
    private Button btnResetNorth;
    private Button btnDismissOnboarding;

    private int activeDialogType;
    private boolean wasAligned;
    private long lastVibrateMs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        tileRepository = new TileRepository(this);
        locationProvider = new CoarseLocationProvider(this);
        compassManager = new CompassSensorManager(this);
        compassManager.setMode(prefs.getSensorMode());
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        state.currentLayer = prefs.getMapLayer();
        state.compassFollowMode = prefs.isCompassFollowMode();
        GeoPoint saved = prefs.getSavedPositionOrNull();
        state.setInitialSavedPoint(saved, prefs.isManualPin());

        GeoPoint mapCenter = saved != null ? saved : AppPreferences.NEUTRAL_MAP_CENTER;
        FrameLayout root = buildUi(mapCenter, saved != null, prefs.getZoomFloat());
        setContentView(root);
        WindowCompat.applySystemBarInsets(root, this);

        refreshAllUi();

        if (!PermissionCompat.hasLocationPermission(this)) {
            PermissionCompat.requestLocation(this);
        }
    }

    @Override
    public void onSystemBarInsets(int left, int top, int right, int bottom) {
        int pad = dp(12);
        FrameLayout.LayoutParams topLp = (FrameLayout.LayoutParams) topHudCard.getLayoutParams();
        topLp.setMargins(left + pad, top + pad, right + pad, 0);
        topHudCard.setLayoutParams(topLp);

        FrameLayout.LayoutParams bottomLp = (FrameLayout.LayoutParams) bottomBar.getLayoutParams();
        bottomLp.setMargins(left + pad, 0, right + pad, bottom + pad);
        bottomBar.setLayoutParams(bottomLp);

        FrameLayout.LayoutParams zoomLp = (FrameLayout.LayoutParams) zoomControls.getLayoutParams();
        zoomLp.setMargins(0, 0, right + pad, bottom + dp(104));
        zoomControls.setLayoutParams(zoomLp);
    }

    @Override
    protected void onResume() {
        super.onResume();
        tileRepository.clearMemoryFailures();
        state.offlineMapWarning = !NetworkCompat.isOnline(this) || NetworkCompat.isLegacyTlsUnsupported();

        if (PermissionCompat.hasLocationPermission(this)) {
            btnGrantPermission.setVisibility(View.GONE);
            locationProvider.start(this);
        } else {
            btnGrantPermission.setVisibility(View.VISIBLE);
        }

        if (compassManager.isCompassAvailable()) {
            compassManager.start(this);
        } else {
            state.hasHeading = false;
        }
        refreshAllUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        locationProvider.stop();
        compassManager.stop();
        if (state.activePoint != null) {
            prefs.savePosition(state.activePoint, state.manualPinActive);
        }
        prefs.saveZoomFloat(mapView.getZoom());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        tileRepository.shutdown();
    }

    @Override
    public void onLocationFix(GeoPoint point, float accuracyMeters) {
        boolean hadPosition = state.activePoint != null;
        state.onLocationFix(point, accuracyMeters);
        if (!state.manualPinActive) {
            prefs.savePosition(point, false);
            if (!hadPosition && mapView.getZoom() < 12f) {
                mapView.setZoom(AppPreferences.DEFAULT_ZOOM_WITH_POS);
                prefs.saveZoomFloat(AppPreferences.DEFAULT_ZOOM_WITH_POS);
            }
            mapView.setCenter(point, true);
            mapView.setAccuracyMeters(accuracyMeters);
            compassManager.updateDeclination(point);
        }
        refreshAllUi();
    }

    @Override
    public void onHeadingChanged(float trueNorthHeadingDeg) {
        state.hasHeading = true;
        state.headingDeg = trueNorthHeadingDeg;
        if (state.compassFollowMode) {
            state.mapRotationDeg = ((-trueNorthHeadingDeg % 360f) + 360f) % 360f;
            mapView.setMapRotationDeg(state.mapRotationDeg);
            btnResetNorth.setVisibility(state.mapRotationDeg != 0f ? View.VISIBLE : View.GONE);
        }
        refreshCompassAndOverlays();
    }

    @Override
    public void onCalibrationWarning(boolean needsCalibration) {
        state.calibrationWarning = needsCalibration;
        updateStatusBanner();
    }

    @Override
    public void onCenterChanged(GeoPoint newCenter, boolean fromUserDrag) {
        if (fromUserDrag) {
            state.onManualPinMoved(newCenter);
            mapView.setAccuracyMeters(-1f);
            compassManager.updateDeclination(newCenter);
            refreshAllUi();
        }
    }

    @Override
    public void onCenterDragFinished(GeoPoint finalCenter) {
        prefs.savePosition(finalCenter, true);
    }

    @Override
    public void onZoomChanged(float newZoom) {
        prefs.saveZoomFloat(newZoom);
    }

    @Override
    public void onUserRotatedMap(float rotationDeg) {
        if (state.compassFollowMode) {
            state.compassFollowMode = false;
            prefs.saveCompassFollowMode(false);
            mapView.setCompassFollowMode(false);
            updateRotationButtonUi();
        }
        state.mapRotationDeg = rotationDeg;
        btnResetNorth.setVisibility(rotationDeg != 0f ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onTileError(boolean offlineOrTlsError) {
        state.offlineMapWarning = offlineOrTlsError;
        updateStatusBanner();
    }

    @Override
    public void onClick(View v) {
        if (v == btnZoomIn) {
            float z = TileMath.clampZoom(mapView.getZoom() + 1.0f);
            mapView.setZoom(z);
            prefs.saveZoomFloat(z);
        } else if (v == btnZoomOut) {
            float z = TileMath.clampZoom(mapView.getZoom() - 1.0f);
            mapView.setZoom(z);
            prefs.saveZoomFloat(z);
        } else if (v == btnRecenter) {
            if (state.recenterToCoarse(locationProvider.getLastKnownPoint(), locationProvider.getLastKnownAccuracy())) {
                prefs.savePosition(state.activePoint, false);
                if (mapView.getZoom() < 12f) {
                    mapView.setZoom(AppPreferences.DEFAULT_ZOOM_WITH_POS);
                }
                mapView.setCenter(state.activePoint, true);
                mapView.setAccuracyMeters(state.accuracyMeters);
                compassManager.updateDeclination(state.activePoint);
            }
            tileRepository.clearMemoryFailures();
            state.offlineMapWarning = !NetworkCompat.isOnline(this) || NetworkCompat.isLegacyTlsUnsupported();
            refreshAllUi();
        } else if (v == btnLayer) {
            showLayerPickerDialog();
        } else if (v == btnSensor) {
            showSensorPickerDialog();
        } else if (v == btnRotationMode) {
            state.compassFollowMode = !state.compassFollowMode;
            prefs.saveCompassFollowMode(state.compassFollowMode);
            mapView.setCompassFollowMode(state.compassFollowMode);
            if (state.compassFollowMode && state.hasHeading) {
                state.mapRotationDeg = ((-state.headingDeg % 360f) + 360f) % 360f;
                mapView.setMapRotationDeg(state.mapRotationDeg);
                btnResetNorth.setVisibility(state.mapRotationDeg != 0f ? View.VISIBLE : View.GONE);
            }
            updateRotationButtonUi();
            refreshCompassAndOverlays();
        } else if (v == btnResetNorth) {
            state.compassFollowMode = false;
            prefs.saveCompassFollowMode(false);
            mapView.setCompassFollowMode(false);
            state.mapRotationDeg = 0f;
            mapView.setMapRotationDeg(0f);
            btnResetNorth.setVisibility(View.GONE);
            updateRotationButtonUi();
        } else if (v == btnGrantPermission) {
            PermissionCompat.requestLocation(this);
        } else if (v == btnDismissOnboarding) {
            prefs.setOnboardingDismissed();
            onboardingCard.setVisibility(View.GONE);
        } else if (v == txtAttribution) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse(state.currentLayer.attributionUrl)));
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onClick(DialogInterface dialog, int which) {
        if (activeDialogType == DIALOG_LAYER) {
            if (which >= 0 && which < MapLayer.ALL.length) {
                state.currentLayer = MapLayer.ALL[which];
                prefs.saveMapLayer(state.currentLayer);
                mapView.setMapLayer(state.currentLayer);
                tileRepository.clearMemoryFailures();
                txtAttribution.setText(state.currentLayer.attributionText);
            }
        } else if (activeDialogType == DIALOG_SENSOR) {
            if (which >= 0 && which <= 2) {
                prefs.saveSensorMode(which);
                compassManager.setMode(which);
                state.hasHeading = false;
                compassManager.start(this);
                refreshCompassAndOverlays();
            }
        }
        dialog.dismiss();
    }

    private void showLayerPickerDialog() {
        activeDialogType = DIALOG_LAYER;
        String[] items = new String[]{
                getString(R.string.layer_osm),
                getString(R.string.layer_osm_dark),
                getString(R.string.layer_satellite),
                getString(R.string.layer_esri_street),
                getString(R.string.layer_esri_topo),
                getString(R.string.layer_open_topo),
                getString(R.string.layer_esri_light),
                getString(R.string.layer_esri_dark)
        };
        int checked = 0;
        for (int i = 0; i < MapLayer.ALL.length; i++) {
            if (MapLayer.ALL[i] == state.currentLayer) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_choose_layer)
                .setSingleChoiceItems(items, checked, this)
                .show();
    }

    private void showSensorPickerDialog() {
        activeDialogType = DIALOG_SENSOR;
        String[] items = new String[]{
                getString(R.string.sensor_auto),
                getString(R.string.sensor_rotation),
                getString(R.string.sensor_accel_mag)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_choose_sensor)
                .setSingleChoiceItems(items, compassManager.getMode(), this)
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PermissionCompat.REQUEST_LOCATION) {
            boolean granted = false;
            if (grantResults != null) {
                for (int i = 0; i < grantResults.length; i++) {
                    if (grantResults[i] == PackageManager.PERMISSION_GRANTED) {
                        granted = true;
                        break;
                    }
                }
            }
            btnGrantPermission.setVisibility(granted ? View.GONE : View.VISIBLE);
            if (granted) {
                onResume();
            } else {
                updateStatusBanner();
            }
        }
    }

    private FrameLayout buildUi(GeoPoint initialCenter, boolean hasPos, float initialZoom) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        mapView = new QiblaMapView(this, tileRepository);
        mapView.setMapLayer(state.currentLayer);
        mapView.setCompassFollowMode(state.compassFollowMode);
        mapView.setCenter(initialCenter, hasPos);
        mapView.setZoom(initialZoom);
        mapView.setMapInteractionListener(this);
        root.addView(mapView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Top HUD card
        topHudCard = new LinearLayout(this);
        topHudCard.setOrientation(LinearLayout.VERTICAL);
        topHudCard.setPadding(dp(14), dp(10), dp(14), dp(10));
        topHudCard.setBackgroundDrawable(makeCardBackground(Color.argb(225, 11, 36, 25), Color.rgb(212, 175, 55)));

        TextView txtTitle = new TextView(this);
        txtTitle.setText(R.string.app_name);
        txtTitle.setTextColor(Color.rgb(212, 175, 55));
        txtTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        txtTitle.setTypeface(Typeface.DEFAULT_BOLD);
        topHudCard.addView(txtTitle);

        LinearLayout metricsRow = new LinearLayout(this);
        metricsRow.setOrientation(LinearLayout.HORIZONTAL);
        metricsRow.setPadding(0, dp(4), 0, 0);

        txtQiblaAngle = createMetricText(Color.WHITE, 14f);
        txtHeadingAngle = createMetricText(Color.rgb(170, 220, 200), 14f);
        txtSunAngle = createMetricText(Color.rgb(255, 213, 79), 13f);
        txtDistance = createMetricText(Color.rgb(210, 210, 210), 13f);

        metricsRow.addView(txtQiblaAngle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metricsRow.addView(txtHeadingAngle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topHudCard.addView(metricsRow);

        LinearLayout subMetricsRow = new LinearLayout(this);
        subMetricsRow.setOrientation(LinearLayout.HORIZONTAL);
        subMetricsRow.addView(txtDistance, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        subMetricsRow.addView(txtSunAngle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topHudCard.addView(subMetricsRow);

        txtAligned = createMetricText(Color.rgb(46, 204, 113), 13f);
        txtAligned.setTypeface(Typeface.DEFAULT_BOLD);
        txtAligned.setText(R.string.status_aligned);
        txtAligned.setVisibility(View.GONE);
        topHudCard.addView(txtAligned);

        txtNearKaaba = createMetricText(Color.rgb(255, 224, 130), 13f);
        txtNearKaaba.setPadding(0, dp(4), 0, 0);
        txtNearKaaba.setVisibility(View.GONE);
        topHudCard.addView(txtNearKaaba);

        onboardingCard = new LinearLayout(this);
        onboardingCard.setOrientation(LinearLayout.VERTICAL);
        onboardingCard.setPadding(0, dp(8), 0, 0);
        onboardingCard.setVisibility(prefs.isOnboardingDismissed() ? View.GONE : View.VISIBLE);

        TextView txtHint = createMetricText(Color.rgb(220, 240, 230), 12f);
        txtHint.setText(R.string.onboarding_hint);
        onboardingCard.addView(txtHint);

        btnDismissOnboarding = createActionButton(getString(R.string.btn_dismiss), 12f);
        btnDismissOnboarding.setOnClickListener(this);
        LinearLayout.LayoutParams dismissLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dismissLp.setMargins(0, dp(4), 0, 0);
        onboardingCard.addView(btnDismissOnboarding, dismissLp);
        topHudCard.addView(onboardingCard);

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP);
        topLp.setMargins(dp(12), dp(12), dp(12), 0);
        root.addView(topHudCard, topLp);

        // Right-side controls
        zoomControls = new LinearLayout(this);
        zoomControls.setOrientation(LinearLayout.VERTICAL);

        btnZoomIn = createActionButton(getString(R.string.btn_zoom_in), 18f);
        btnZoomIn.setOnClickListener(this);

        btnZoomOut = createActionButton(getString(R.string.btn_zoom_out), 18f);
        btnZoomOut.setOnClickListener(this);

        btnRecenter = createActionButton(getString(R.string.btn_recenter), 12f);
        btnRecenter.setOnClickListener(this);

        btnLayer = createActionButton(getString(R.string.btn_layer), 12f);
        btnLayer.setOnClickListener(this);

        btnSensor = createActionButton(getString(R.string.btn_sensor), 12f);
        btnSensor.setOnClickListener(this);

        btnRotationMode = createActionButton(getString(R.string.btn_mode_compass_follow), 12f);
        btnRotationMode.setOnClickListener(this);
        updateRotationButtonUi();

        btnResetNorth = createActionButton(getString(R.string.btn_reset_north), 12f);
        btnResetNorth.setVisibility(View.GONE);
        btnResetNorth.setOnClickListener(this);

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.setMargins(0, 0, 0, dp(7));
        zoomControls.addView(btnZoomIn, btnLp);
        zoomControls.addView(btnZoomOut, btnLp);
        zoomControls.addView(btnRecenter, btnLp);
        zoomControls.addView(btnLayer, btnLp);
        zoomControls.addView(btnSensor, btnLp);
        zoomControls.addView(btnRotationMode, btnLp);
        zoomControls.addView(btnResetNorth);

        FrameLayout.LayoutParams zoomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.RIGHT);
        zoomLp.setMargins(0, 0, dp(12), dp(104));
        root.addView(zoomControls, zoomLp);

        // Bottom status bar
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        bottomBar.setBackgroundDrawable(makeCardBackground(Color.argb(220, 14, 22, 19), Color.rgb(46, 90, 70)));

        txtStatus = createMetricText(Color.rgb(225, 235, 230), 12f);
        bottomBar.addView(txtStatus);

        btnGrantPermission = createActionButton(getString(R.string.btn_grant_permission), 13f);
        btnGrantPermission.setVisibility(View.GONE);
        btnGrantPermission.setOnClickListener(this);
        LinearLayout.LayoutParams permLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        permLp.setMargins(0, dp(6), 0, 0);
        bottomBar.addView(btnGrantPermission, permLp);

        txtAttribution = createMetricText(Color.rgb(160, 200, 180), 11f);
        txtAttribution.setText(state.currentLayer.attributionText);
        txtAttribution.setPadding(0, dp(4), 0, 0);
        txtAttribution.setOnClickListener(this);
        bottomBar.addView(txtAttribution);

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        bottomLp.setMargins(dp(12), 0, dp(12), dp(12));
        root.addView(bottomBar, bottomLp);

        return root;
    }

    private void updateRotationButtonUi() {
        btnRotationMode.setText(state.compassFollowMode
                ? R.string.btn_mode_compass_follow
                : R.string.btn_mode_free);
        btnRotationMode.setBackgroundDrawable(makeCardBackground(
                state.compassFollowMode ? Color.argb(240, 180, 130, 20) : Color.argb(230, 15, 81, 50),
                Color.rgb(212, 175, 55)));
    }

    private void refreshAllUi() {
        if (state.qiblaResult == null) {
            txtQiblaAngle.setText(R.string.qibla_angle_unknown);
            txtDistance.setText(R.string.distance_unknown);
            txtNearKaaba.setVisibility(View.GONE);
            txtSunAngle.setVisibility(View.INVISIBLE);
        } else {
            int roundedQibla = (int) Math.round(state.qiblaResult.bearingDegrees) % 360;
            txtQiblaAngle.setText(getString(R.string.qibla_angle_label, roundedQibla));

            if (state.qiblaResult.distanceMeters < 1000.0) {
                txtDistance.setText(getString(R.string.distance_m, Math.round(state.qiblaResult.distanceMeters)));
            } else {
                txtDistance.setText(getString(R.string.distance_km, state.qiblaResult.distanceMeters / 1000.0));
            }

            txtNearKaaba.setText(R.string.status_near_kaaba);
            txtNearKaaba.setVisibility(state.qiblaResult.nearKaaba ? View.VISIBLE : View.GONE);

            if (state.solarPosition != null && state.solarPosition.isDaylight()) {
                int sunDeg = (int) Math.round(state.solarPosition.azimuthDegrees) % 360;
                txtSunAngle.setText(getString(R.string.sun_angle_label, sunDeg));
                txtSunAngle.setVisibility(View.VISIBLE);
            } else {
                txtSunAngle.setVisibility(View.INVISIBLE);
            }
        }
        refreshCompassAndOverlays();
        updateStatusBanner();
    }

    private void refreshCompassAndOverlays() {
        if (!compassManager.isCompassAvailable()) {
            txtHeadingAngle.setText(R.string.heading_unavailable);
            txtHeadingAngle.setTextColor(Color.rgb(255, 140, 140));
        } else if (state.hasHeading) {
            int roundedHeading = (int) Math.round(state.headingDeg) % 360;
            txtHeadingAngle.setText(getString(R.string.heading_angle_label, roundedHeading));
            txtHeadingAngle.setTextColor(Color.rgb(170, 220, 200));
        } else {
            txtHeadingAngle.setText(R.string.heading_waiting);
            txtHeadingAngle.setTextColor(Color.rgb(255, 224, 130));
        }
        txtHeadingAngle.setVisibility(View.VISIBLE);

        boolean aligned = state.isAligned();
        txtAligned.setVisibility(aligned ? View.VISIBLE : View.GONE);
        if (aligned && !wasAligned) {
            long now = System.currentTimeMillis();
            if (vibrator != null && (now - lastVibrateMs) > ALIGNMENT_VIBRATION_COOLDOWN_MS) {
                lastVibrateMs = now;
                try {
                    vibrator.vibrate(40L);
                } catch (SecurityException ignored) {
                }
            }
        }
        wasAligned = aligned;

        double bearing = state.qiblaResult != null ? state.qiblaResult.bearingDegrees : 0.0;
        boolean hasSun = state.solarPosition != null && state.solarPosition.isDaylight();
        double sunAz = hasSun ? state.solarPosition.azimuthDegrees : 0.0;

        mapView.updateOverlays(
                state.activePoint != null,
                bearing,
                state.headingDeg,
                state.hasHeading,
                sunAz,
                hasSun
        );
    }

    private void updateStatusBanner() {
        if (state.offlineMapWarning) {
            txtStatus.setText(R.string.status_offline_map);
        } else if (state.calibrationWarning) {
            txtStatus.setText(R.string.status_compass_uncalibrated);
        } else if (!compassManager.isCompassAvailable()) {
            txtStatus.setText(R.string.status_no_compass);
        } else if (state.locationMovedFar) {
            txtStatus.setText(R.string.status_location_moved);
        } else if (state.manualPinActive) {
            txtStatus.setText(R.string.status_manual_pin);
        } else if (state.activePoint == null && !PermissionCompat.hasLocationPermission(this)) {
            txtStatus.setText(R.string.status_permission_needed);
        } else if (state.activePoint == null) {
            txtStatus.setText(R.string.status_waiting_location);
        } else {
            txtStatus.setText(R.string.status_coarse_location);
        }
    }

    private TextView createMetricText(int color, float sp) {
        TextView tv = new TextView(this);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return tv;
    }

    private Button createActionButton(String label, float sp) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        btn.setPadding(dp(10), dp(6), dp(10), dp(6));
        btn.setBackgroundDrawable(makeCardBackground(Color.argb(230, 15, 81, 50), Color.rgb(212, 175, 55)));
        return btn;
    }

    private GradientDrawable makeCardBackground(int fillColor, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setStroke(dp(1), strokeColor);
        gd.setCornerRadius(dp(10));
        return gd;
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}
