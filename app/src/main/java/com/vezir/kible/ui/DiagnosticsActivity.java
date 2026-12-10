package com.vezir.kible.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.vezir.kible.R;
import com.vezir.kible.data.prefs.AppPreferences;
import com.vezir.kible.data.sensor.CompassSensorManager;

/**
 * Hidden diagnostics screen (opened by 5 taps on version in Settings).
 */
public final class DiagnosticsActivity extends Activity implements View.OnClickListener {

    private String reportText;
    private Button btnCopy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AppPreferences prefs = new AppPreferences(this);
        CompassSensorManager sm = new CompassSensorManager(this);

        StringBuilder sb = new StringBuilder();
        sb.append("Vezir Kible Diagnostics\n");
        sb.append("Android API: ").append(Build.VERSION.SDK_INT).append("\n");
        sb.append("Compass Trusted: ").append(prefs.isCompassTrusted()).append("\n");
        sb.append("Requested Mode: ").append(prefs.getCompassMode()).append("\n");
        sb.append("Sensitivity: ").append(prefs.getCompassSensitivity()).append("\n");
        sb.append("RotationVector Sensor: ").append(sm.hasRotationVector()).append("\n");
        sb.append("Accel+Mag Sensors: ").append(sm.hasAccelMag()).append("\n");
        sb.append("Active Sensor: ").append(getIntent().getStringExtra("active_sensor")).append("\n");
        sb.append("Field (uT): ").append(getIntent().getFloatExtra("field_ut", 0f)).append("\n");
        sb.append("Accuracy Code: ").append(getIntent().getIntExtra("accuracy", -1)).append("\n");
        sb.append("Sample Rate (Hz): ").append(getIntent().getFloatExtra("rate_hz", 0f)).append("\n");
        sb.append("Declination (deg): ").append(getIntent().getFloatExtra("declination", 0f)).append("\n");
        sb.append("Last 90 Test Delta (deg): ").append(prefs.getLastTestDelta()).append("\n");
        reportText = sb.toString();

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(14, 22, 19));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText(R.string.title_diagnostics);
        title.setTextColor(Color.rgb(212, 175, 55));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        root.addView(title);

        TextView body = new TextView(this);
        body.setText(reportText);
        body.setTextColor(Color.WHITE);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        body.setPadding(0, pad, 0, pad);
        root.addView(body);

        btnCopy = new Button(this);
        btnCopy.setText(R.string.settings_copy_diag);
        btnCopy.setMinimumHeight(dp(48));
        btnCopy.setOnClickListener(this);
        root.addView(btnCopy);

        scroll.addView(root);
        setContentView(scroll);
    }

    @Override
    public void onClick(View v) {
        if (v == btnCopy) {
            copyToClipboard(reportText);
            Toast.makeText(this, R.string.diag_copied, Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    private void copyToClipboard(String text) {
        if (Build.VERSION.SDK_INT >= 11) {
            Api11.copy(this, text);
        } else {
            android.text.ClipboardManager cm =
                    (android.text.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setText(text);
        }
    }

    private static final class Api11 {
        static void copy(Context ctx, String text) {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText("VezirKible", text));
            }
        }
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
