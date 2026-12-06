package com.vezir.kible.ui;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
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
import com.vezir.kible.domain.QiblaCalculator;
import com.vezir.kible.domain.TileMath;
import com.vezir.kible.domain.model.GeoPoint;
import com.vezir.kible.domain.model.QiblaResult;
import com.vezir.kible.platform.PermissionCompat;
import com.vezir.kible.platform.WindowCompat;

/**
 * Single-screen Qibla finder combining OSM street map underlay,
 * draggable manual pin, coarse location, and compass heading.
 */
public final class MainActivity extends Activity implements
        View.OnClickListener,
        WindowCompat.InsetsConsumer,
        QiblaMapView.OnCenterChangedListener,
        CoarseLocationProvider.Listener,
        CompassSensorManager.Listener {

    private AppPreferences prefs;
    private TileRepository tileRepository;
    private CoarseLocationProvider locationProvider;
    private CompassSensorManager compassManager;

    private QiblaMapView mapView;
    private LinearLayout topHudCard;
    private LinearLayout bottomBar;
    private LinearLayout zoomControls;

    private TextView txtQiblaAngle;
    private TextView txtHeadingAngle;
    private TextView txtDistance;
    private TextView txtNearKaaba;
    private TextView txtAligned;
    private TextView txtStatus;
    private Button btnGrantPermission;
    private Button btnZoomIn;
    private Button btnZoomOut;
    private Button btnRecenter;

    private GeoPoint lastCoarsePoint;
    private boolean manualPinActive;
    private boolean hasHeading;
    private float currentHeadingDeg;
    private QiblaResult currentResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        tileRepository = new TileRepository(this);
        locationProvider = new CoarseLocationProvider(this);
        compassManager = new CompassSensorManager(this);

        manualPinActive = prefs.isManualPin();
        GeoPoint initialPoint = prefs.getPosition();

        FrameLayout root = buildUi(initialPoint, prefs.getZoom());
        setContentView(root);
        WindowCompat.applySystemBarInsets(root, this);

        recalculateForPoint(initialPoint);
        updateStatusBanner();

        if (!PermissionCompat.hasCoarseLocationPermission(this)) {
            PermissionCompat.requestCoarseLocation(this);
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
        zoomLp.setMargins(0, 0, right + pad, bottom + dp(96));
        zoomControls.setLayoutParams(zoomLp);
    }

    @Override
    protected void onResume() {
        super.onResume();
        tileRepository.clearMemoryFailures();
        if (PermissionCompat.hasCoarseLocationPermission(this)) {
            btnGrantPermission.setVisibility(View.GONE);
            locationProvider.start(this);
        } else {
            btnGrantPermission.setVisibility(View.VISIBLE);
        }

        if (compassManager.isCompassAvailable()) {
            compassManager.start(this);
        } else {
            hasHeading = false;
            refreshCompassHud();
        }
        updateStatusBanner();
    }

    @Override
    protected void onPause() {
        super.onPause();
        locationProvider.stop();
        compassManager.stop();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        tileRepository.shutdown();
    }

    @Override
    public void onCoarseLocation(GeoPoint point) {
        lastCoarsePoint = point;
        if (!manualPinActive) {
            prefs.savePosition(point, false);
            mapView.setCenter(point, false);
            recalculateForPoint(point);
        }
        updateStatusBanner();
    }

    @Override
    public void onHeadingChanged(float trueNorthHeadingDeg) {
        hasHeading = true;
        currentHeadingDeg = trueNorthHeadingDeg;
        refreshCompassHud();
    }

    @Override
    public void onCenterChanged(GeoPoint newCenter, boolean fromUserDrag) {
        if (fromUserDrag) {
            manualPinActive = true;
            prefs.savePosition(newCenter, true);
            recalculateForPoint(newCenter);
            updateStatusBanner();
        }
    }

    @Override
    public void onClick(View v) {
        if (v == btnZoomIn) {
            int z = TileMath.clampZoom(mapView.getZoom() + 1);
            mapView.setZoom(z);
            prefs.saveZoom(z);
        } else if (v == btnZoomOut) {
            int z = TileMath.clampZoom(mapView.getZoom() - 1);
            mapView.setZoom(z);
            prefs.saveZoom(z);
        } else if (v == btnRecenter) {
            manualPinActive = false;
            GeoPoint target = lastCoarsePoint != null ? lastCoarsePoint : locationProvider.getLastKnownCoarse();
            if (target != null) {
                prefs.savePosition(target, false);
                mapView.setCenter(target, false);
                recalculateForPoint(target);
            }
            updateStatusBanner();
        } else if (v == btnGrantPermission) {
            PermissionCompat.requestCoarseLocation(this);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PermissionCompat.REQUEST_COARSE_LOCATION) {
            boolean granted = grantResults != null
                    && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            btnGrantPermission.setVisibility(granted ? View.GONE : View.VISIBLE);
            if (granted) {
                onResume();
            } else {
                updateStatusBanner();
            }
        }
    }

    private FrameLayout buildUi(GeoPoint initialPoint, int initialZoom) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        mapView = new QiblaMapView(this, tileRepository);
        mapView.setCenter(initialPoint, false);
        mapView.setZoom(initialZoom);
        mapView.setOnCenterChangedListener(this);
        root.addView(mapView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Top HUD card
        topHudCard = new LinearLayout(this);
        topHudCard.setOrientation(LinearLayout.VERTICAL);
        topHudCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        topHudCard.setBackgroundDrawable(makeCardBackground(Color.argb(225, 11, 36, 25), Color.rgb(212, 175, 55)));

        TextView txtTitle = new TextView(this);
        txtTitle.setText(R.string.app_name);
        txtTitle.setTextColor(Color.rgb(212, 175, 55));
        txtTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        txtTitle.setTypeface(Typeface.DEFAULT_BOLD);
        topHudCard.addView(txtTitle);

        LinearLayout metricsRow = new LinearLayout(this);
        metricsRow.setOrientation(LinearLayout.HORIZONTAL);
        metricsRow.setPadding(0, dp(4), 0, 0);

        txtQiblaAngle = createMetricText(Color.WHITE, 14f);
        txtHeadingAngle = createMetricText(Color.rgb(170, 220, 200), 14f);
        txtDistance = createMetricText(Color.rgb(210, 210, 210), 13f);

        metricsRow.addView(txtQiblaAngle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metricsRow.addView(txtHeadingAngle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topHudCard.addView(metricsRow);
        topHudCard.addView(txtDistance);

        txtAligned = createMetricText(Color.rgb(46, 204, 113), 13f);
        txtAligned.setTypeface(Typeface.DEFAULT_BOLD);
        txtAligned.setText(R.string.status_aligned);
        txtAligned.setVisibility(View.GONE);
        topHudCard.addView(txtAligned);

        txtNearKaaba = createMetricText(Color.rgb(255, 224, 130), 13f);
        txtNearKaaba.setPadding(0, dp(6), 0, 0);
        txtNearKaaba.setVisibility(View.GONE);
        topHudCard.addView(txtNearKaaba);

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP);
        topLp.setMargins(dp(12), dp(12), dp(12), 0);
        root.addView(topHudCard, topLp);

        // Right-side zoom + recenter controls
        zoomControls = new LinearLayout(this);
        zoomControls.setOrientation(LinearLayout.VERTICAL);

        btnZoomIn = createActionButton(getString(R.string.btn_zoom_in));
        btnZoomIn.setOnClickListener(this);

        btnZoomOut = createActionButton(getString(R.string.btn_zoom_out));
        btnZoomOut.setOnClickListener(this);

        btnRecenter = createActionButton(getString(R.string.btn_recenter));
        btnRecenter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btnRecenter.setOnClickListener(this);

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.setMargins(0, 0, 0, dp(8));
        zoomControls.addView(btnZoomIn, btnLp);
        zoomControls.addView(btnZoomOut, btnLp);
        zoomControls.addView(btnRecenter);

        FrameLayout.LayoutParams zoomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.RIGHT);
        zoomLp.setMargins(0, 0, dp(12), dp(96));
        root.addView(zoomControls, zoomLp);

        // Bottom status bar
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        bottomBar.setBackgroundDrawable(makeCardBackground(Color.argb(220, 14, 22, 19), Color.rgb(46, 90, 70)));

        txtStatus = createMetricText(Color.rgb(225, 235, 230), 12f);
        bottomBar.addView(txtStatus);

        btnGrantPermission = createActionButton(getString(R.string.btn_grant_permission));
        btnGrantPermission.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        btnGrantPermission.setVisibility(View.GONE);
        btnGrantPermission.setOnClickListener(this);
        LinearLayout.LayoutParams permLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        permLp.setMargins(0, dp(6), 0, 0);
        bottomBar.addView(btnGrantPermission, permLp);

        TextView txtAttr = createMetricText(Color.rgb(150, 165, 158), 11f);
        txtAttr.setText(R.string.map_attribution);
        txtAttr.setPadding(0, dp(4), 0, 0);
        bottomBar.addView(txtAttr);

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        bottomLp.setMargins(dp(12), 0, dp(12), dp(12));
        root.addView(bottomBar, bottomLp);

        return root;
    }

    private void recalculateForPoint(GeoPoint point) {
        currentResult = QiblaCalculator.calculate(point);
        compassManager.updateDeclination(point);

        int roundedQibla = (int) Math.round(currentResult.bearingDegrees) % 360;
        txtQiblaAngle.setText(getString(R.string.qibla_angle_label, roundedQibla));

        if (currentResult.distanceMeters < 1000.0) {
            txtDistance.setText(getString(R.string.distance_m, Math.round(currentResult.distanceMeters)));
        } else {
            txtDistance.setText(getString(R.string.distance_km, currentResult.distanceMeters / 1000.0));
        }

        if (currentResult.nearKaaba) {
            txtNearKaaba.setText(getString(R.string.status_near_kaaba, Math.round(currentResult.distanceMeters)));
            txtNearKaaba.setVisibility(View.VISIBLE);
        } else {
            txtNearKaaba.setVisibility(View.GONE);
        }

        refreshCompassHud();
    }

    private void refreshCompassHud() {
        if (currentResult == null) return;
        if (hasHeading) {
            int roundedHeading = (int) Math.round(currentHeadingDeg) % 360;
            txtHeadingAngle.setText(getString(R.string.heading_angle_label, roundedHeading));
            txtHeadingAngle.setVisibility(View.VISIBLE);
            boolean aligned = Math.abs(QiblaCalculator.shortestAngleDelta(
                    currentHeadingDeg, currentResult.bearingDegrees)) <= 5.0;
            txtAligned.setVisibility(aligned ? View.VISIBLE : View.GONE);
        } else {
            txtHeadingAngle.setVisibility(View.INVISIBLE);
            txtAligned.setVisibility(View.GONE);
        }
        mapView.updateQiblaAndHeading(currentResult.bearingDegrees, currentHeadingDeg, hasHeading);
    }

    private void updateStatusBanner() {
        if (!compassManager.isCompassAvailable()) {
            txtStatus.setText(R.string.status_no_compass);
        } else if (manualPinActive) {
            txtStatus.setText(R.string.status_manual_pin);
        } else if (!PermissionCompat.hasCoarseLocationPermission(this)) {
            txtStatus.setText(R.string.status_permission_needed);
        } else if (lastCoarsePoint != null) {
            txtStatus.setText(R.string.status_coarse_location);
        } else {
            txtStatus.setText(R.string.status_waiting_location);
        }
    }

    private TextView createMetricText(int color, float sp) {
        TextView tv = new TextView(this);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return tv;
    }

    private Button createActionButton(String label) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        btn.setPadding(dp(12), dp(8), dp(12), dp(8));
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
