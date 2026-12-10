package com.vezir.kible.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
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
import com.vezir.kible.domain.compass.CompassHealth;
import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.domain.model.MapLayer;
import com.vezir.kible.platform.NetworkCompat;
import com.vezir.kible.platform.PermissionCompat;
import com.vezir.kible.platform.WindowCompat;

/**
 * Main Activity implementing PLAN.md:
 * - Default "Don't trust compass" mode + Trust Onboarding & 10s test
 * - Bottom-centered single "Araçlar" button + 4x2 ToolDockView
 * - Geographic pin lock (pin follows GPS without auto-centering map)
 * - Off-screen pin edge arrow tap-to-recenter
 * - Unified CompassPanel & SettingsActivity
 */
public final class MainActivity extends Activity implements
        View.OnClickListener,
        DialogInterface.OnClickListener,
        WindowCompat.InsetsConsumer,
        QiblaMapView.MapInteractionListener,
        CoarseLocationProvider.Listener,
        CompassSensorManager.Listener,
        ToolDockView.Listener,
        CompassPanel.Callback,
        TrustOnboardingDialog.Callback {

    private static final long ALIGNMENT_VIBRATION_COOLDOWN_MS = 4000L;

    private AppPreferences prefs;
    private TileRepository tileRepository;
    private CoarseLocationProvider locationProvider;
    private CompassSensorManager compassManager;
    private Vibrator vibrator;
    private final QiblaStateController state = new QiblaStateController();

    private QiblaMapView mapView;
    private LinearLayout topHudCard;
    private LinearLayout bottomContainer;
    private LinearLayout bottomBar;
    private ToolDockView toolDock;

    private TextView txtQiblaAngle;
    private TextView txtHeadingChip;
    private TextView txtSunAngle;
    private TextView txtDistance;
    private TextView txtNearKaaba;
    private TextView txtAligned;
    private TextView txtHealthBanner;
    private TextView txtStatus;
    private TextView txtAttribution;
    private Button btnGrantPermission;

    private boolean hasCenteredInitialFix;
    private boolean wasAligned;
    private long lastVibrateMs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        tileRepository = new TileRepository(this);
        locationProvider = new CoarseLocationProvider(this);
        compassManager = new CompassSensorManager(this);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        loadPrefsIntoState();
        GeoPoint saved = prefs.getSavedPositionOrNull();
        state.setInitialSavedPoint(saved, prefs.isPinLocked());
        hasCenteredInitialFix = (saved != null);

        GeoPoint mapCenter = saved != null ? saved : AppPreferences.NEUTRAL_MAP_CENTER;
        FrameLayout root = buildUi(mapCenter, saved != null, prefs.getZoomFloat());
        setContentView(root);
        WindowCompat.applySystemBarInsets(root, this);

        refreshAllUi();

        if (!PermissionCompat.hasLocationPermission(this)) {
            PermissionCompat.requestLocation(this);
        }
        if (!prefs.isTrustOnboardingDone()) {
            new TrustOnboardingDialog(this, compassManager, this).showWelcome();
        }
    }

    private void loadPrefsIntoState() {
        state.compassTrusted = prefs.isCompassTrusted();
        state.mapFollow = prefs.isMapFollow();
        state.currentLayer = prefs.getMapLayer();
        state.buttonStyle = prefs.getButtonStyle();
        state.buttonSize = prefs.getButtonSize();
        state.compactHud = prefs.isCompactHud();

        compassManager.setMode(prefs.getCompassMode());
        compassManager.setSensitivity(prefs.getCompassSensitivity());
    }

    @Override
    public void onSystemBarInsets(int left, int top, int right, int bottom) {
        int pad = dp(12);
        FrameLayout.LayoutParams topLp = (FrameLayout.LayoutParams) topHudCard.getLayoutParams();
        topLp.setMargins(left + pad, top + pad, right + pad, 0);
        topHudCard.setLayoutParams(topLp);

        FrameLayout.LayoutParams bottomLp = (FrameLayout.LayoutParams) bottomContainer.getLayoutParams();
        bottomLp.setMargins(left + pad, 0, right + pad, bottom + pad);
        bottomContainer.setLayoutParams(bottomLp);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        toolDock.rebuildGrid();
        refreshDockState();
    }

    @Override
    public void onBackPressed() {
        if (toolDock.isOpen()) {
            toolDock.setOpen(false);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadPrefsIntoState();
        mapView.setMapLayer(state.currentLayer);
        mapView.setCompassFollowMode(state.compassTrusted && state.mapFollow);
        txtAttribution.setText(state.currentLayer.attributionText);

        tileRepository.clearMemoryFailures();
        state.offlineMapWarning = !NetworkCompat.isOnline(this) || NetworkCompat.isLegacyTlsUnsupported();

        if (PermissionCompat.hasLocationPermission(this)) {
            btnGrantPermission.setVisibility(View.GONE);
            locationProvider.start(this);
        } else {
            btnGrantPermission.setVisibility(View.VISIBLE);
        }

        if (state.compassTrusted && compassManager.isCompassAvailable()) {
            compassManager.start(this);
        } else {
            compassManager.stop();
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
            prefs.savePosition(state.activePoint, !state.pinLocked);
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
        state.onLocationFix(point, accuracyMeters);
        if (state.pinLocked) {
            prefs.savePosition(point, false);
            if (!hasCenteredInitialFix) {
                hasCenteredInitialFix = true;
                if (mapView.getZoom() < 12f) {
                    mapView.setZoom(AppPreferences.DEFAULT_ZOOM_WITH_POS);
                    prefs.saveZoomFloat(AppPreferences.DEFAULT_ZOOM_WITH_POS);
                }
                mapView.setCameraAndPin(point, point, true);
            } else {
                // PLAN.md: do NOT auto-center map on subsequent GPS fixes when locked
                mapView.setPinPoint(point, true);
            }
            mapView.setAccuracyMeters(accuracyMeters);
            compassManager.updateDeclination(point);
        }
        refreshAllUi();
    }

    @Override
    public void onHeadingChanged(float trueNorthHeadingDeg) {
        if (!state.compassTrusted) return;
        state.hasHeading = true;
        state.headingDeg = trueNorthHeadingDeg;
        if (state.mapFollow) {
            state.mapRotationDeg = ((-trueNorthHeadingDeg % 360f) + 360f) % 360f;
            mapView.setMapRotationDeg(state.mapRotationDeg);
        }
        refreshCompassAndOverlays();
        refreshDockState();
    }

    @Override
    public void onCompassHealth(int healthState) {
        state.compassHealth = healthState;
        refreshHealthBanner();
    }

    @Override
    public void onPinMoved(GeoPoint newPinPoint) {
        state.onManualPinMoved(newPinPoint);
        mapView.setAccuracyMeters(-1f);
        compassManager.updateDeclination(newPinPoint);
        refreshAllUi();
    }

    @Override
    public void onPinMoveFinished(GeoPoint finalPinPoint) {
        prefs.savePosition(finalPinPoint, !state.pinLocked);
    }

    @Override
    public void onZoomChanged(float newZoom) {
        prefs.saveZoomFloat(newZoom);
    }

    @Override
    public void onUserRotatedMap(float rotationDeg) {
        if (state.mapFollow) {
            state.mapFollow = false;
            prefs.saveMapFollow(false);
            mapView.setCompassFollowMode(false);
        }
        state.mapRotationDeg = rotationDeg;
        refreshDockState();
    }

    @Override
    public void onTileError(boolean offlineOrTlsError) {
        state.offlineMapWarning = offlineOrTlsError;
        updateStatusBanner();
    }

    @Override
    public void onMapSingleTapped() {
        if (toolDock.isOpen()) {
            toolDock.setOpen(false);
        }
    }

    @Override
    public void onOffscreenPinTapped() {
        mapView.recenterCameraOnPin();
    }

    // ToolDockView.Listener
    @Override
    public void onDockRecenter() {
        if (!state.pinLocked) {
            // PLAN.md: in manual mode, recenter = GPS + lock + center
            if (state.recenterToLive(locationProvider.getLastKnownPoint(), locationProvider.getLastKnownAccuracy())) {
                prefs.savePinLocked(true);
                prefs.savePosition(state.activePoint, false);
                mapView.setPinLocked(true);
                if (mapView.getZoom() < 12f) {
                    mapView.setZoom(AppPreferences.DEFAULT_ZOOM_WITH_POS);
                }
                mapView.setCameraAndPin(state.activePoint, state.activePoint, true);
                mapView.setAccuracyMeters(state.accuracyMeters);
                compassManager.updateDeclination(state.activePoint);
            } else {
                mapView.recenterCameraOnPin();
            }
        } else {
            // PLAN.md: in locked mode, recenter = only center camera on pin
            mapView.recenterCameraOnPin();
        }
        tileRepository.clearMemoryFailures();
        state.offlineMapWarning = !NetworkCompat.isOnline(this) || NetworkCompat.isLegacyTlsUnsupported();
        refreshAllUi();
    }

    @Override
    public void onDockTogglePinLock() {
        if (state.pinLocked) {
            state.pinLocked = false;
            prefs.savePinLocked(false);
            mapView.setPinLocked(false);
        } else {
            state.pinLocked = true;
            prefs.savePinLocked(true);
            mapView.setPinLocked(true);
            if (state.recenterToLive(locationProvider.getLastKnownPoint(), locationProvider.getLastKnownAccuracy())) {
                prefs.savePosition(state.activePoint, false);
                mapView.setCameraAndPin(state.activePoint, state.activePoint, true);
                mapView.setAccuracyMeters(state.accuracyMeters);
                compassManager.updateDeclination(state.activePoint);
            }
        }
        refreshAllUi();
    }

    @Override
    public void onDockToggleMapFollow() {
        if (!state.compassTrusted) {
            toolDock.setOpen(false);
            onDockOpenCompass();
            return;
        }
        state.mapFollow = !state.mapFollow;
        prefs.saveMapFollow(state.mapFollow);
        mapView.setCompassFollowMode(state.mapFollow);
        if (state.mapFollow && state.hasHeading) {
            state.mapRotationDeg = ((-state.headingDeg % 360f) + 360f) % 360f;
            mapView.setMapRotationDeg(state.mapRotationDeg);
        }
        refreshCompassAndOverlays();
        refreshDockState();
    }

    @Override
    public void onDockOpenLayer() {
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

    @Override
    public void onDockOpenCompass() {
        new CompassPanel(this, this).show(
                state.compassTrusted,
                compassManager.getMode(),
                compassManager.getSensitivity(),
                state.compassHealth,
                compassManager.isCompassAvailable()
        );
    }

    @Override
    public void onDockZoomIn() {
        float z = TileMath.clampZoom(mapView.getZoom() + 1.0f);
        mapView.setZoom(z);
        prefs.saveZoomFloat(z);
    }

    @Override
    public void onDockZoomOut() {
        float z = TileMath.clampZoom(mapView.getZoom() - 1.0f);
        mapView.setZoom(z);
        prefs.saveZoomFloat(z);
    }

    @Override
    public void onDockResetNorth() {
        state.mapFollow = false;
        prefs.saveMapFollow(false);
        mapView.setCompassFollowMode(false);
        state.mapRotationDeg = 0f;
        mapView.setMapRotationDeg(0f);
        refreshDockState();
    }

    @Override
    public void onDockOpenSettings() {
        Intent intent = new Intent(this, SettingsActivity.class);
        intent.putExtra("active_sensor", compassManager.getActiveSensorName());
        intent.putExtra("field_ut", compassManager.getLastFieldUt());
        intent.putExtra("accuracy", compassManager.getLastAccuracy());
        intent.putExtra("rate_hz", compassManager.getSampleRateHz());
        intent.putExtra("declination", compassManager.getDeclinationDeg());
        startActivity(intent);
    }

    // CompassPanel.Callback
    @Override
    public void onCompassTrustChanged(boolean trusted) {
        state.compassTrusted = trusted;
        prefs.saveCompassTrusted(trusted);
        state.hasHeading = false;
        state.healthWarningDismissed = false;
        if (trusted) {
            state.mapFollow = true;
            prefs.saveMapFollow(true);
            mapView.setCompassFollowMode(true);
            if (compassManager.isCompassAvailable()) {
                compassManager.start(this);
            } else {
                state.compassHealth = CompassHealth.UNAVAILABLE;
            }
        } else {
            state.mapFollow = false;
            prefs.saveMapFollow(false);
            mapView.setCompassFollowMode(false);
            compassManager.stop();
        }
        refreshAllUi();
    }

    @Override
    public void onCompassModeSelected(int mode) {
        prefs.saveCompassMode(mode);
        compassManager.setMode(mode);
        state.hasHeading = false;
        if (state.compassTrusted && compassManager.isCompassAvailable()) {
            compassManager.start(this);
        }
        refreshAllUi();
    }

    @Override
    public void onCompassSensitivitySelected(int level) {
        prefs.saveCompassSensitivity(level);
        compassManager.setSensitivity(level);
    }

    @Override
    public void onStartCompassTest() {
        new TrustOnboardingDialog(this, compassManager, this).showCompassTest();
    }

    @Override
    public void onRetryCompass() {
        state.healthWarningDismissed = false;
        if (state.compassTrusted && compassManager.isCompassAvailable()) {
            compassManager.start(this);
        }
        refreshHealthBanner();
    }

    @Override
    public void onOnboardingCompleted(boolean trustCompass, float testDeltaDeg) {
        prefs.setTrustOnboardingDone();
        if (testDeltaDeg >= 0f) {
            prefs.saveLastTestDelta(testDeltaDeg);
        }
        onCompassTrustChanged(trustCompass);
    }

    @Override
    public void onClick(DialogInterface dialog, int which) {
        if (which >= 0 && which < MapLayer.ALL.length) {
            state.currentLayer = MapLayer.ALL[which];
            prefs.saveMapLayer(state.currentLayer);
            mapView.setMapLayer(state.currentLayer);
            tileRepository.clearMemoryFailures();
            txtAttribution.setText(state.currentLayer.attributionText);
        }
        dialog.dismiss();
    }

    @Override
    public void onClick(View v) {
        if (v == btnGrantPermission) {
            PermissionCompat.requestLocation(this);
        } else if (v == txtAttribution) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse(state.currentLayer.attributionUrl)));
            } catch (Exception ignored) {
            }
        } else if (v == txtHealthBanner) {
            onDockOpenCompass();
        }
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
        mapView.setCompassFollowMode(state.compassTrusted && state.mapFollow);
        mapView.setPinLocked(state.pinLocked);
        mapView.setCameraAndPin(initialCenter, initialCenter, hasPos);
        mapView.setZoom(initialZoom);
        mapView.setMapInteractionListener(this);
        root.addView(mapView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Top HUD card
        topHudCard = new LinearLayout(this);
        topHudCard.setOrientation(LinearLayout.VERTICAL);
        topHudCard.setPadding(dp(14), dp(10), dp(14), dp(10));
        topHudCard.setBackgroundDrawable(makeCardBg(Color.argb(225, 11, 36, 25), Color.rgb(212, 175, 55)));

        TextView txtTitle = new TextView(this);
        txtTitle.setText(R.string.app_name);
        txtTitle.setTextColor(Color.rgb(212, 175, 55));
        txtTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        txtTitle.setTypeface(Typeface.DEFAULT_BOLD);
        topHudCard.addView(txtTitle);

        LinearLayout metricsRow = new LinearLayout(this);
        metricsRow.setOrientation(LinearLayout.HORIZONTAL);
        metricsRow.setPadding(0, dp(3), 0, 0);

        txtQiblaAngle = createMetricText(Color.WHITE, 14f);
        txtDistance = createMetricText(Color.rgb(210, 210, 210), 13f);
        metricsRow.addView(txtQiblaAngle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metricsRow.addView(txtDistance, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topHudCard.addView(metricsRow);

        LinearLayout subMetricsRow = new LinearLayout(this);
        subMetricsRow.setOrientation(LinearLayout.HORIZONTAL);
        txtHeadingChip = createMetricText(Color.rgb(170, 220, 200), 13f);
        txtSunAngle = createMetricText(Color.rgb(255, 213, 79), 13f);
        subMetricsRow.addView(txtHeadingChip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        subMetricsRow.addView(txtSunAngle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topHudCard.addView(subMetricsRow);

        txtHealthBanner = createMetricText(Color.rgb(255, 224, 130), 12f);
        txtHealthBanner.setPadding(0, dp(3), 0, 0);
        txtHealthBanner.setVisibility(View.GONE);
        txtHealthBanner.setOnClickListener(this);
        topHudCard.addView(txtHealthBanner);

        txtAligned = createMetricText(Color.rgb(46, 204, 113), 13f);
        txtAligned.setTypeface(Typeface.DEFAULT_BOLD);
        txtAligned.setText(R.string.status_aligned);
        txtAligned.setVisibility(View.GONE);
        topHudCard.addView(txtAligned);

        txtNearKaaba = createMetricText(Color.rgb(255, 224, 130), 12f);
        txtNearKaaba.setPadding(0, dp(3), 0, 0);
        txtNearKaaba.setVisibility(View.GONE);
        topHudCard.addView(txtNearKaaba);

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP);
        topLp.setMargins(dp(12), dp(12), dp(12), 0);
        root.addView(topHudCard, topLp);

        // Bottom container: status bar + centered ToolDockView
        bottomContainer = new LinearLayout(this);
        bottomContainer.setOrientation(LinearLayout.VERTICAL);

        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(dp(12), dp(7), dp(12), dp(7));
        bottomBar.setBackgroundDrawable(makeCardBg(Color.argb(215, 14, 22, 19), Color.rgb(46, 90, 70)));

        txtStatus = createMetricText(Color.rgb(225, 235, 230), 12f);
        bottomBar.addView(txtStatus);

        btnGrantPermission = new Button(this);
        btnGrantPermission.setText(R.string.btn_grant_permission);
        btnGrantPermission.setTextColor(Color.WHITE);
        btnGrantPermission.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btnGrantPermission.setMinimumHeight(dp(48));
        btnGrantPermission.setBackgroundDrawable(makeCardBg(Color.argb(230, 15, 81, 50), Color.rgb(212, 175, 55)));
        btnGrantPermission.setVisibility(View.GONE);
        btnGrantPermission.setOnClickListener(this);
        LinearLayout.LayoutParams permLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        permLp.setMargins(0, dp(4), 0, 0);
        bottomBar.addView(btnGrantPermission, permLp);

        txtAttribution = createMetricText(Color.rgb(160, 200, 180), 11f);
        txtAttribution.setText(state.currentLayer.attributionText);
        txtAttribution.setPadding(0, dp(2), 0, 0);
        txtAttribution.setOnClickListener(this);
        bottomBar.addView(txtAttribution);

        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.setMargins(0, 0, 0, dp(8));
        bottomContainer.addView(bottomBar, barLp);

        toolDock = new ToolDockView(this, this);
        bottomContainer.addView(toolDock, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        bottomLp.setMargins(dp(12), 0, dp(12), dp(12));
        root.addView(bottomContainer, bottomLp);

        return root;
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
            txtNearKaaba.setVisibility(!state.compactHud && state.qiblaResult.nearKaaba ? View.VISIBLE : View.GONE);

            if (!state.compactHud && state.solarPosition != null && state.solarPosition.isDaylight()) {
                int sunDeg = (int) Math.round(state.solarPosition.azimuthDegrees) % 360;
                txtSunAngle.setText(getString(R.string.sun_angle_label, sunDeg));
                txtSunAngle.setVisibility(View.VISIBLE);
            } else {
                txtSunAngle.setVisibility(View.INVISIBLE);
            }
        }
        refreshHealthBanner();
        refreshCompassAndOverlays();
        refreshDockState();
        updateStatusBanner();
    }

    private void refreshDockState() {
        toolDock.updateState(
                state.buttonStyle,
                state.buttonSize,
                state.pinLocked,
                state.compassTrusted,
                state.mapFollow,
                state.mapRotationDeg != 0f
        );
    }

    private void refreshHealthBanner() {
        if (!state.compassTrusted || !prefs.areHealthWarningsEnabled()
                || state.compassHealth == CompassHealth.GOOD) {
            txtHealthBanner.setVisibility(View.GONE);
            return;
        }
        txtHealthBanner.setVisibility(View.VISIBLE);
        if (state.compassHealth == CompassHealth.UNAVAILABLE) {
            txtHealthBanner.setText(R.string.health_unavailable);
        } else if (state.compassHealth == CompassHealth.UNRESPONSIVE) {
            txtHealthBanner.setText(R.string.health_unresponsive);
        } else if (state.compassHealth == CompassHealth.INTERFERENCE) {
            txtHealthBanner.setText(R.string.health_interference);
        } else {
            txtHealthBanner.setText(R.string.health_unstable);
        }
    }

    private void refreshCompassAndOverlays() {
        if (!state.compassTrusted) {
            txtHeadingChip.setText(R.string.compass_off_chip);
            txtHeadingChip.setTextColor(Color.rgb(180, 195, 188));
        } else if (!compassManager.isCompassAvailable()) {
            txtHeadingChip.setText(R.string.heading_unavailable);
            txtHeadingChip.setTextColor(Color.rgb(255, 140, 140));
        } else if (state.hasHeading) {
            int roundedHeading = (int) Math.round(state.headingDeg) % 360;
            txtHeadingChip.setText(getString(R.string.heading_angle_label, roundedHeading));
            txtHeadingChip.setTextColor(Color.rgb(170, 220, 200));
        } else {
            txtHeadingChip.setText(R.string.heading_waiting);
            txtHeadingChip.setTextColor(Color.rgb(255, 224, 130));
        }
        txtHeadingChip.setVisibility(View.VISIBLE);

        boolean aligned = state.isAligned();
        txtAligned.setVisibility(aligned ? View.VISIBLE : View.GONE);
        if (aligned && !wasAligned && prefs.isVibrationEnabled()) {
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
                state.compassTrusted,
                state.headingDeg,
                state.hasHeading,
                sunAz,
                hasSun
        );
    }

    private void updateStatusBanner() {
        if (state.offlineMapWarning) {
            txtStatus.setText(R.string.status_offline_map);
        } else if (state.locationMovedFar) {
            txtStatus.setText(R.string.status_location_moved);
        } else if (state.activePoint == null && !PermissionCompat.hasLocationPermission(this)) {
            txtStatus.setText(R.string.status_permission_needed);
        } else if (state.activePoint == null) {
            txtStatus.setText(R.string.status_waiting_location);
        } else if (!state.pinLocked) {
            txtStatus.setText(R.string.status_pin_unlocked);
        } else if (!state.compassTrusted) {
            txtStatus.setText(R.string.status_compass_off);
        } else {
            txtStatus.setText(R.string.status_pin_locked);
        }
    }

    private TextView createMetricText(int color, float sp) {
        TextView tv = new TextView(this);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return tv;
    }

    private GradientDrawable makeCardBg(int fillColor, int strokeColor) {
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
