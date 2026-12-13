package com.vezir.kible.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.vezir.kible.R;
import com.vezir.kible.data.prefs.AppPreferences;
import com.vezir.kible.domain.model.MapLayer;
import com.vezir.kible.platform.WindowCompat;

/**
 * PLAN.md Settings screen covering View, Compass, Location, Map, and About (5-tap Diagnostics).
 */
public final class SettingsActivity extends Activity implements
        View.OnClickListener,
        DialogInterface.OnClickListener,
        WindowCompat.InsetsConsumer {

    private static final String PRIVACY_POLICY_URL = "https://devezir.github.io/vezir-kible/privacy-policy.html";
    private static final int DIALOG_STYLE = 1;
    private static final int DIALOG_SIZE = 2;
    private static final int DIALOG_LAYER = 3;

    private AppPreferences prefs;
    private int activeDialog;
    private int versionTapCount;

    private TextView rowButtonStyle;
    private TextView rowButtonSize;
    private TextView rowCompactHud;
    private TextView rowCompassTrust;
    private TextView rowMapFollow;
    private TextView rowHealthWarn;
    private TextView rowVibration;
    private TextView rowPinLock;
    private TextView rowDefaultLayer;
    private TextView rowVersion;
    private TextView rowPrivacyPolicy;
    private LinearLayout rootLayout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new AppPreferences(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(14, 22, 19));

        LinearLayout root = new LinearLayout(this);
        rootLayout = root;
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        root.addView(sectionHeader(R.string.settings_section_view));
        rowButtonStyle = settingRow();
        rowButtonSize = settingRow();
        rowCompactHud = settingRow();
        root.addView(rowButtonStyle);
        root.addView(rowButtonSize);
        root.addView(rowCompactHud);

        root.addView(sectionHeader(R.string.settings_section_compass));
        rowCompassTrust = settingRow();
        rowMapFollow = settingRow();
        rowHealthWarn = settingRow();
        rowVibration = settingRow();
        root.addView(rowCompassTrust);
        root.addView(rowMapFollow);
        root.addView(rowHealthWarn);
        root.addView(rowVibration);

        root.addView(sectionHeader(R.string.settings_section_location));
        rowPinLock = settingRow();
        root.addView(rowPinLock);

        root.addView(sectionHeader(R.string.settings_section_map));
        rowDefaultLayer = settingRow();
        root.addView(rowDefaultLayer);

        root.addView(sectionHeader(R.string.settings_section_about));
        rowVersion = settingRow();
        rowPrivacyPolicy = settingRow();
        rowPrivacyPolicy.setText(R.string.settings_privacy_policy);
        TextView rowLicense = settingRow();
        rowLicense.setText(R.string.settings_license);
        rowLicense.setOnClickListener(null);
        root.addView(rowVersion);
        root.addView(rowPrivacyPolicy);
        root.addView(rowLicense);

        scroll.addView(root);
        setContentView(scroll);
        WindowCompat.applySystemBarInsets(scroll, this);
        refreshRows();
    }

    @Override
    public void onSystemBarInsets(int left, int top, int right, int bottom) {
        if (rootLayout != null) {
            int pad = dp(16);
            rootLayout.setPadding(pad + left, pad + top, pad + right, pad + bottom);
        }
    }

    private void refreshRows() {
        int style = prefs.getButtonStyle();
        String styleVal = getString(style == 1 ? R.string.style_icon : (style == 2 ? R.string.style_text : R.string.style_both));
        rowButtonStyle.setText(getString(R.string.btn_button_style) + ": " + styleVal);

        int size = prefs.getButtonSize();
        String sizeVal = getString(size == 0 ? R.string.settings_small : (size == 2 ? R.string.settings_large : R.string.settings_normal));
        rowButtonSize.setText(getString(R.string.settings_size) + ": " + sizeVal);

        rowCompactHud.setText(getString(R.string.settings_compact_hud) + ": " + boolLabel(prefs.isCompactHud()));
        rowCompassTrust.setText(getString(R.string.compass_panel_title) + ": "
                + getString(prefs.isCompassTrusted() ? R.string.compass_trust_on : R.string.compass_trust_off));
        rowMapFollow.setText(getString(prefs.isMapFollow() ? R.string.btn_mode_compass_follow : R.string.btn_mode_free));
        rowHealthWarn.setText(getString(R.string.settings_health_warnings) + ": " + boolLabel(prefs.areHealthWarningsEnabled()));
        rowVibration.setText(getString(R.string.settings_vibration) + ": " + boolLabel(prefs.isVibrationEnabled()));
        rowPinLock.setText(getString(R.string.settings_default_lock) + ": "
                + getString(prefs.isPinLocked() ? R.string.btn_lock_pin : R.string.btn_unlock_pin));
        rowDefaultLayer.setText(getString(R.string.settings_default_layer) + ": " + getLayerDisplayName(prefs.getMapLayer()));
        rowVersion.setText(getString(R.string.settings_version, getVersionName()));
    }

    private String getLayerDisplayName(MapLayer layer) {
        if (layer == MapLayer.OSM_DARK) return getString(R.string.layer_osm_dark);
        if (layer == MapLayer.ESRI_SATELLITE) return getString(R.string.layer_satellite);
        if (layer == MapLayer.ESRI_STREET) return getString(R.string.layer_esri_street);
        if (layer == MapLayer.ESRI_TOPO) return getString(R.string.layer_esri_topo);
        if (layer == MapLayer.OPEN_TOPO) return getString(R.string.layer_open_topo);
        if (layer == MapLayer.ESRI_LIGHT_GRAY) return getString(R.string.layer_esri_light);
        if (layer == MapLayer.ESRI_DARK_GRAY) return getString(R.string.layer_esri_dark);
        return getString(R.string.layer_osm);
    }

    private String boolLabel(boolean v) {
        return v ? "✓" : "✕";
    }

    private String getVersionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName;
        } catch (Exception e) {
            return "1.0.0";
        }
    }

    @Override
    public void onClick(View v) {
        if (v == rowButtonStyle) {
            activeDialog = DIALOG_STYLE;
            new AlertDialog.Builder(this)
                    .setTitle(R.string.dialog_button_style)
                    .setSingleChoiceItems(new String[]{
                            getString(R.string.style_both),
                            getString(R.string.style_icon),
                            getString(R.string.style_text)
                    }, prefs.getButtonStyle(), this)
                    .show();
        } else if (v == rowButtonSize) {
            activeDialog = DIALOG_SIZE;
            new AlertDialog.Builder(this)
                    .setTitle(R.string.settings_size)
                    .setSingleChoiceItems(new String[]{
                            getString(R.string.settings_small),
                            getString(R.string.settings_normal),
                            getString(R.string.settings_large)
                    }, prefs.getButtonSize(), this)
                    .show();
        } else if (v == rowDefaultLayer) {
            activeDialog = DIALOG_LAYER;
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
            MapLayer cur = prefs.getMapLayer();
            for (int i = 0; i < MapLayer.ALL.length; i++) {
                if (MapLayer.ALL[i] == cur) {
                    checked = i;
                    break;
                }
            }
            new AlertDialog.Builder(this)
                    .setTitle(R.string.dialog_choose_layer)
                    .setSingleChoiceItems(items, checked, this)
                    .show();
        } else if (v == rowCompactHud) {
            prefs.saveCompactHud(!prefs.isCompactHud());
            refreshRows();
        } else if (v == rowCompassTrust) {
            prefs.saveCompassTrusted(!prefs.isCompassTrusted());
            refreshRows();
        } else if (v == rowMapFollow) {
            prefs.saveMapFollow(!prefs.isMapFollow());
            refreshRows();
        } else if (v == rowHealthWarn) {
            prefs.saveHealthWarningsEnabled(!prefs.areHealthWarningsEnabled());
            refreshRows();
        } else if (v == rowVibration) {
            prefs.saveVibrationEnabled(!prefs.isVibrationEnabled());
            refreshRows();
        } else if (v == rowPinLock) {
            prefs.savePinLocked(!prefs.isPinLocked());
            refreshRows();
        } else if (v == rowPrivacyPolicy) {
            try {
                Intent browser = new Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL));
                startActivity(browser);
            } catch (Exception ignored) {
            }
        } else if (v == rowVersion) {
            versionTapCount++;
            if (versionTapCount >= 5) {
                versionTapCount = 0;
                Intent diag = new Intent(this, DiagnosticsActivity.class);
                diag.putExtras(getIntent());
                startActivity(diag);
            }
        }
    }

    @Override
    public void onClick(DialogInterface dialog, int which) {
        if (activeDialog == DIALOG_STYLE && which >= 0 && which <= 2) {
            prefs.saveButtonStyle(which);
        } else if (activeDialog == DIALOG_SIZE && which >= 0 && which <= 2) {
            prefs.saveButtonSize(which);
        } else if (activeDialog == DIALOG_LAYER && which >= 0 && which < MapLayer.ALL.length) {
            prefs.saveMapLayer(MapLayer.ALL[which]);
        }
        dialog.dismiss();
        refreshRows();
    }

    private TextView sectionHeader(int titleRes) {
        TextView tv = new TextView(this);
        tv.setText(titleRes);
        tv.setTextColor(Color.rgb(212, 175, 55));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, dp(14), 0, dp(4));
        return tv;
    }

    private TextView settingRow() {
        TextView tv = new TextView(this);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setMinimumHeight(dp(48));
        tv.setPadding(dp(4), dp(10), dp(4), dp(10));
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tv.setOnClickListener(this);
        return tv;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
