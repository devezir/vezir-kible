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
import android.widget.BaseAdapter;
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
 * Thin Activity host for Vezir Kible with expandable bottom menu,
 * compass trust/sensor mode selector, non-technical health indicator, and pin lock.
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
    private static final int DIALOG_BUTTON_STYLE = 3;

    private static final int STYLE_BOTH = 0;
    private static final int STYLE_ICON = 1;
    private static final int STYLE_TEXT = 2;

    private AppPreferences prefs;
    private TileRepository tileRepository;
    private CoarseLocationProvider locationProvider;
    private CompassSensorManager compassManager;
    private Vibrator vibrator;
    private final QiblaStateController state = new QiblaStateController();

    private QiblaMapView mapView;
    private LinearLayout topHudCard;
    private LinearLayout onboardingCard;
    private LinearLayout bottomContainer;
    private LinearLayout menuPanel;
    private LinearLayout bottomBar;

    private TextView txtQiblaAngle;
    private TextView txtHeadingAngle;
    private TextView txtCompassHealth;
    private TextView txtSunAngle;
    private TextView txtDistance;
    private TextView txtNearKaaba;
    private TextView txtAligned;
    private TextView txtStatus;
    private TextView txtAttribution;

    private Button btnGrantPermission;
    private Button btnDismissOnboarding;
    private Button btnMenu;
    private Button btnRecenter;
    private Button btnPinLock;
    private Button btnLayer;
    private Button btnSensor;
    private Button btnRotationMode;
    private Button btnResetNorth;
    private Button btnButtonStyle;
    private Button btnZoomIn;
    private Button btnZoomOut;

    private boolean menuOpen;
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
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        int savedSensorMode = prefs.getSensorMode();
        compassManager.setMode(savedSensorMode);
        state.compassEnabled = (savedSensorMode != CompassSensorManager.MODE_OFF);
        state.currentLayer = prefs.getMapLayer();
        state.compassFollowMode = prefs.isCompassFollowMode();
        state.buttonStyle = prefs.getButtonStyle();

        GeoPoint saved = prefs.getSavedPositionOrNull();
        state.setInitialSavedPoint(saved, prefs.isPinLocked());

        GeoPoint mapCenter = saved != null ? saved : AppPreferences.NEUTRAL_MAP_CENTER;
        FrameLayout root = buildUi(mapCenter, saved != null, prefs.getZoomFloat());
        setContentView(root);
        WindowCompat.applySystemBarInsets(root, this);

        refreshAllUi();
        applyButtonStyles();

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

        FrameLayout.LayoutParams bottomLp = (FrameLayout.LayoutParams) bottomContainer.getLayoutParams();
        bottomLp.setMargins(left + pad, 0, right + pad, bottom + pad);
        bottomContainer.setLayoutParams(bottomLp);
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

        if (state.compassEnabled && compassManager.isCompassAvailable()) {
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
            prefs.savePosition(state.activePoint, state.pinLocked);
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
        if (state.pinLocked) {
            prefs.savePosition(point, true);
            if (!hadPosition && mapView.getZoom() < 12f) {
                mapView.setZoom(AppPreferences.DEFAULT_ZOOM_WITH_POS);
                prefs.saveZoomFloat(AppPreferences.DEFAULT_ZOOM_WITH_POS);
                mapView.setCameraAndPin(point, point, true);
            } else {
                mapView.setPinPoint(point, true);
                if (!hadPosition) {
                    mapView.recenterCameraOnPin();
                }
            }
            mapView.setAccuracyMeters(accuracyMeters);
            compassManager.updateDeclination(point);
        }
        refreshAllUi();
    }

    @Override
    public void onHeadingChanged(float trueNorthHeadingDeg) {
        if (!state.compassEnabled) return;
        state.hasHeading = true;
        state.headingDeg = trueNorthHeadingDeg;
        if (state.compassFollowMode) {
            state.mapRotationDeg = ((-trueNorthHeadingDeg % 360f) + 360f) % 360f;
            mapView.setMapRotationDeg(state.mapRotationDeg);
            updateResetNorthVisibility();
        }
        refreshCompassAndOverlays();
    }

    @Override
    public void onHealthChanged(int healthState) {
        state.compassHealth = healthState;
        refreshCompassHealthUi();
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
        prefs.savePosition(finalPinPoint, state.pinLocked);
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
            applyButtonStyles();
        }
        state.mapRotationDeg = rotationDeg;
        updateResetNorthVisibility();
    }

    @Override
    public void onTileError(boolean offlineOrTlsError) {
        state.offlineMapWarning = offlineOrTlsError;
        updateStatusBanner();
    }

    @Override
    public void onMapSingleTapped() {
        if (menuOpen) {
            setMenuOpen(false);
        }
    }

    @Override
    public void onClick(View v) {
        if (v == btnMenu) {
            setMenuOpen(!menuOpen);
            return;
        }

        if (v == btnGrantPermission) {
            PermissionCompat.requestLocation(this);
            return;
        }
        if (v == btnDismissOnboarding) {
            prefs.setOnboardingDismissed();
            onboardingCard.setVisibility(View.GONE);
            return;
        }
        if (v == txtAttribution) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse(state.currentLayer.attributionUrl)));
            } catch (Exception ignored) {
            }
            return;
        }

        // Actions inside the expandable menu close the menu after click
        if (v == btnZoomIn) {
            float z = TileMath.clampZoom(mapView.getZoom() + 1.0f);
            mapView.setZoom(z);
            prefs.saveZoomFloat(z);
        } else if (v == btnZoomOut) {
            float z = TileMath.clampZoom(mapView.getZoom() - 1.0f);
            mapView.setZoom(z);
            prefs.saveZoomFloat(z);
        } else if (v == btnRecenter) {
            if (state.recenterToLive(locationProvider.getLastKnownPoint(), locationProvider.getLastKnownAccuracy())) {
                prefs.savePosition(state.activePoint, state.pinLocked);
                if (mapView.getZoom() < 12f) {
                    mapView.setZoom(AppPreferences.DEFAULT_ZOOM_WITH_POS);
                }
                mapView.setCameraAndPin(state.activePoint, state.activePoint, true);
                mapView.setAccuracyMeters(state.accuracyMeters);
                compassManager.updateDeclination(state.activePoint);
            } else {
                mapView.recenterCameraOnPin();
            }
            tileRepository.clearMemoryFailures();
            state.offlineMapWarning = !NetworkCompat.isOnline(this) || NetworkCompat.isLegacyTlsUnsupported();
            refreshAllUi();
        } else if (v == btnPinLock) {
            state.pinLocked = !state.pinLocked;
            prefs.savePinLocked(state.pinLocked);
            mapView.setPinLocked(state.pinLocked);
            if (state.pinLocked) {
                GeoPoint live = locationProvider.getLastKnownPoint();
                float acc = locationProvider.getLastKnownAccuracy();
                if (state.recenterToLive(live, acc)) {
                    prefs.savePosition(state.activePoint, true);
                    mapView.setPinPoint(state.activePoint, true);
                    mapView.setAccuracyMeters(state.accuracyMeters);
                    compassManager.updateDeclination(state.activePoint);
                }
            }
            applyButtonStyles();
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
                updateResetNorthVisibility();
            }
            applyButtonStyles();
            refreshCompassAndOverlays();
        } else if (v == btnResetNorth) {
            state.compassFollowMode = false;
            prefs.saveCompassFollowMode(false);
            mapView.setCompassFollowMode(false);
            state.mapRotationDeg = 0f;
            mapView.setMapRotationDeg(0f);
            updateResetNorthVisibility();
            applyButtonStyles();
        } else if (v == btnButtonStyle) {
            showButtonStyleDialog();
        }

        setMenuOpen(false);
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
            int mode = indexToSensorMode(which);
            prefs.saveSensorMode(mode);
            compassManager.setMode(mode);
            state.compassEnabled = (mode != CompassSensorManager.MODE_OFF);
            state.hasHeading = false;
            state.compassHealth = CompassSensorManager.HEALTH_GOOD;
            if (state.compassEnabled && compassManager.isCompassAvailable()) {
                compassManager.start(this);
            } else {
                compassManager.stop();
            }
            refreshAllUi();
            applyButtonStyles();
        } else if (activeDialogType == DIALOG_BUTTON_STYLE) {
            if (which >= 0 && which <= 2) {
                state.buttonStyle = which;
                prefs.saveButtonStyle(which);
                applyButtonStyles();
            }
        }
        dialog.dismiss();
    }

    private void setMenuOpen(boolean open) {
        menuOpen = open;
        menuPanel.setVisibility(open ? View.VISIBLE : View.GONE);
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
        String[] titles = new String[]{
                getString(R.string.compass_mode_off),
                getString(R.string.compass_mode_auto),
                getString(R.string.compass_mode_rotation),
                getString(R.string.compass_mode_accel_mag)
        };
        String[] descs = new String[]{
                getString(R.string.compass_mode_off_desc),
                getString(R.string.compass_mode_auto_desc),
                getString(R.string.compass_mode_rotation_desc),
                getString(R.string.compass_mode_accel_mag_desc)
        };
        int checked = sensorModeToIndex(compassManager.getMode());
        SensorModeAdapter adapter = new SensorModeAdapter(this, titles, descs, checked);
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_choose_sensor)
                .setAdapter(adapter, this)
                .show();
    }

    private void showButtonStyleDialog() {
        activeDialogType = DIALOG_BUTTON_STYLE;
        String[] items = new String[]{
                getString(R.string.style_both),
                getString(R.string.style_icon),
                getString(R.string.style_text)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_button_style)
                .setSingleChoiceItems(items, state.buttonStyle, this)
                .show();
    }

    private static int sensorModeToIndex(int mode) {
        if (mode == CompassSensorManager.MODE_AUTO) return 1;
        if (mode == CompassSensorManager.MODE_ROTATION_VECTOR) return 2;
        if (mode == CompassSensorManager.MODE_ACCEL_MAG) return 3;
        return 0; // MODE_OFF
    }

    private static int indexToSensorMode(int index) {
        if (index == 1) return CompassSensorManager.MODE_AUTO;
        if (index == 2) return CompassSensorManager.MODE_ROTATION_VECTOR;
        if (index == 3) return CompassSensorManager.MODE_ACCEL_MAG;
        return CompassSensorManager.MODE_OFF;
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

        txtCompassHealth = createMetricText(Color.rgb(160, 230, 180), 12f);
        txtCompassHealth.setPadding(0, dp(3), 0, 0);
        txtCompassHealth.setVisibility(View.GONE);
        topHudCard.addView(txtCompassHealth);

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

        // Bottom container: expandable menu panel + status bar + single Menu button
        bottomContainer = new LinearLayout(this);
        bottomContainer.setOrientation(LinearLayout.VERTICAL);

        menuPanel = new LinearLayout(this);
        menuPanel.setOrientation(LinearLayout.VERTICAL);
        menuPanel.setPadding(dp(10), dp(10), dp(10), dp(10));
        menuPanel.setBackgroundDrawable(makeCardBackground(Color.argb(240, 11, 30, 22), Color.rgb(212, 175, 55)));
        menuPanel.setVisibility(View.GONE);

        btnRecenter = createMenuButton();
        btnPinLock = createMenuButton();
        btnLayer = createMenuButton();
        btnSensor = createMenuButton();
        btnRotationMode = createMenuButton();
        btnResetNorth = createMenuButton();
        btnButtonStyle = createMenuButton();
        btnZoomIn = createMenuButton();
        btnZoomOut = createMenuButton();

        LinearLayout row1 = makeMenuRow();
        row1.addView(btnRecenter, makeRowCellLp(true));
        row1.addView(btnPinLock, makeRowCellLp(false));
        menuPanel.addView(row1, makeRowLp());

        LinearLayout row2 = makeMenuRow();
        row2.addView(btnLayer, makeRowCellLp(true));
        row2.addView(btnSensor, makeRowCellLp(false));
        menuPanel.addView(row2, makeRowLp());

        LinearLayout row3 = makeMenuRow();
        row3.addView(btnRotationMode, makeRowCellLp(true));
        row3.addView(btnResetNorth, makeRowCellLp(false));
        menuPanel.addView(row3, makeRowLp());

        LinearLayout row4 = makeMenuRow();
        row4.addView(btnButtonStyle, makeRowCellLp(true));
        row4.addView(btnZoomIn, makeRowCellLp(true));
        row4.addView(btnZoomOut, makeRowCellLp(false));
        menuPanel.addView(row4);

        LinearLayout.LayoutParams menuPanelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        menuPanelLp.setMargins(0, 0, 0, dp(8));
        bottomContainer.addView(menuPanel, menuPanelLp);

        // Bottom row: Status bar on left + single Menu FAB on right
        LinearLayout bottomActionRow = new LinearLayout(this);
        bottomActionRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomActionRow.setGravity(Gravity.BOTTOM);

        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        bottomBar.setBackgroundDrawable(makeCardBackground(Color.argb(220, 14, 22, 19), Color.rgb(46, 90, 70)));

        txtStatus = createMetricText(Color.rgb(225, 235, 230), 12f);
        bottomBar.addView(txtStatus);

        btnGrantPermission = createActionButton(getString(R.string.btn_grant_permission), 12f);
        btnGrantPermission.setVisibility(View.GONE);
        btnGrantPermission.setOnClickListener(this);
        LinearLayout.LayoutParams permLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        permLp.setMargins(0, dp(6), 0, 0);
        bottomBar.addView(btnGrantPermission, permLp);

        txtAttribution = createMetricText(Color.rgb(160, 200, 180), 11f);
        txtAttribution.setText(state.currentLayer.attributionText);
        txtAttribution.setPadding(0, dp(3), 0, 0);
        txtAttribution.setOnClickListener(this);
        bottomBar.addView(txtAttribution);

        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        statusLp.setMargins(0, 0, dp(8), 0);
        bottomActionRow.addView(bottomBar, statusLp);

        btnMenu = createActionButton("", 14f);
        btnMenu.setOnClickListener(this);
        bottomActionRow.addView(btnMenu, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        bottomContainer.addView(bottomActionRow);

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        bottomLp.setMargins(dp(12), 0, dp(12), dp(12));
        root.addView(bottomContainer, bottomLp);

        return root;
    }

    private LinearLayout makeMenuRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private LinearLayout.LayoutParams makeRowLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(6));
        return lp;
    }

    private LinearLayout.LayoutParams makeRowCellLp(boolean rightMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (rightMargin) {
            lp.setMargins(0, 0, dp(6), 0);
        }
        return lp;
    }

    private Button createMenuButton() {
        Button btn = createActionButton("", 12f);
        btn.setOnClickListener(this);
        return btn;
    }

    private void applyButtonStyles() {
        btnMenu.setText(formatButtonLabel("☰", getString(R.string.btn_menu)));
        btnRecenter.setText(formatButtonLabel("⌖", getString(R.string.btn_recenter)));
        btnPinLock.setText(formatButtonLabel(
                state.pinLocked ? "🔒" : "🔓",
                getString(state.pinLocked ? R.string.btn_unlock_pin : R.string.btn_lock_pin)));
        btnLayer.setText(formatButtonLabel("🗺", getString(R.string.btn_layer)));
        btnSensor.setText(formatButtonLabel("🧭", getString(R.string.btn_sensor)));
        btnRotationMode.setText(formatButtonLabel(
                "↻",
                getString(state.compassFollowMode ? R.string.btn_mode_compass_follow : R.string.btn_mode_free)));
        btnResetNorth.setText(formatButtonLabel("⬆", getString(R.string.btn_reset_north)));
        btnButtonStyle.setText(formatButtonLabel("⚙", getString(R.string.btn_button_style)));
        btnZoomIn.setText("+");
        btnZoomOut.setText("−");

        btnRotationMode.setVisibility(state.compassEnabled ? View.VISIBLE : View.GONE);
        updateResetNorthVisibility();

        btnPinLock.setBackgroundDrawable(makeCardBackground(
                state.pinLocked ? Color.argb(235, 15, 81, 50) : Color.argb(235, 150, 95, 20),
                Color.rgb(212, 175, 55)));
        btnRotationMode.setBackgroundDrawable(makeCardBackground(
                state.compassFollowMode ? Color.argb(235, 15, 81, 50) : Color.argb(235, 60, 75, 68),
                Color.rgb(212, 175, 55)));
    }

    private String formatButtonLabel(String icon, String text) {
        if (state.buttonStyle == STYLE_ICON) return icon;
        if (state.buttonStyle == STYLE_TEXT) return text;
        return icon + " " + text;
    }

    private void updateResetNorthVisibility() {
        btnResetNorth.setVisibility(state.mapRotationDeg != 0f ? View.VISIBLE : View.GONE);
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
        refreshCompassHealthUi();
        refreshCompassAndOverlays();
        updateStatusBanner();
    }

    private void refreshCompassHealthUi() {
        if (!state.compassEnabled || !compassManager.isCompassAvailable()) {
            txtCompassHealth.setVisibility(View.GONE);
            return;
        }
        txtCompassHealth.setVisibility(View.VISIBLE);
        if (state.compassHealth == CompassSensorManager.HEALTH_INTERFERENCE) {
            txtCompassHealth.setText(R.string.health_interference);
            txtCompassHealth.setTextColor(Color.rgb(255, 138, 128));
        } else if (state.compassHealth == CompassSensorManager.HEALTH_UNSTABLE) {
            txtCompassHealth.setText(R.string.health_unstable);
            txtCompassHealth.setTextColor(Color.rgb(255, 224, 130));
        } else {
            txtCompassHealth.setText(R.string.health_good);
            txtCompassHealth.setTextColor(Color.rgb(160, 230, 180));
        }
    }

    private void refreshCompassAndOverlays() {
        if (!state.compassEnabled) {
            txtHeadingAngle.setVisibility(View.GONE);
        } else if (!compassManager.isCompassAvailable()) {
            txtHeadingAngle.setText(R.string.heading_unavailable);
            txtHeadingAngle.setTextColor(Color.rgb(255, 140, 140));
            txtHeadingAngle.setVisibility(View.VISIBLE);
        } else if (state.hasHeading) {
            int roundedHeading = (int) Math.round(state.headingDeg) % 360;
            txtHeadingAngle.setText(getString(R.string.heading_angle_label, roundedHeading));
            txtHeadingAngle.setTextColor(Color.rgb(170, 220, 200));
            txtHeadingAngle.setVisibility(View.VISIBLE);
        } else {
            txtHeadingAngle.setText(R.string.heading_waiting);
            txtHeadingAngle.setTextColor(Color.rgb(255, 224, 130));
            txtHeadingAngle.setVisibility(View.VISIBLE);
        }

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
                state.compassEnabled,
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
        } else if (!state.compassEnabled) {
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

    private Button createActionButton(String label, float sp) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        btn.setPadding(dp(10), dp(7), dp(10), dp(7));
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

    private static final class SensorModeAdapter extends BaseAdapter {
        private final Context context;
        private final String[] titles;
        private final String[] descs;
        private final int selectedIndex;

        SensorModeAdapter(Context context, String[] titles, String[] descs, int selectedIndex) {
            this.context = context;
            this.titles = titles;
            this.descs = descs;
            this.selectedIndex = selectedIndex;
        }

        @Override
        public int getCount() {
            return titles.length;
        }

        @Override
        public Object getItem(int position) {
            return titles[position];
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            int pad = Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 12f, context.getResources().getDisplayMetrics()));
            row.setPadding(pad, pad, pad, pad);

            TextView titleView = new TextView(context);
            String prefix = (position == selectedIndex) ? "● " : "○ ";
            titleView.setText(prefix + titles[position]);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            titleView.setTypeface(Typeface.DEFAULT_BOLD);
            titleView.setTextColor(position == selectedIndex
                    ? Color.rgb(212, 175, 55)
                    : Color.WHITE);
            row.addView(titleView);

            TextView descView = new TextView(context);
            descView.setText(descs[position]);
            descView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            descView.setTextColor(Color.rgb(200, 210, 205));
            descView.setPadding(0, pad / 3, 0, 0);
            row.addView(descView);

            return row;
        }
    }
}
