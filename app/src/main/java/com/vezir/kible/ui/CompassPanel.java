package com.vezir.kible.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.vezir.kible.R;
import com.vezir.kible.data.sensor.CompassSensorManager;
import com.vezir.kible.domain.LowPassFilter;
import com.vezir.kible.domain.compass.CompassHealth;

/**
 * PLAN.md single unified Compass Panel modal:
 * - Trust toggle ("Güvenmiyorum" / "Güveniyorum")
 * - Sensor mode list with descriptions & "Hangisi?" footer
 * - Sensitivity chips (Hızlı / Dengeli / Sarsıntısız)
 * - Non-technical health status + actions (Pusula testi / Tekrar dene / Pusulayı kapat)
 */
public final class CompassPanel implements View.OnClickListener {

    public interface Callback {
        void onCompassTrustChanged(boolean trusted);
        void onCompassModeSelected(int mode);
        void onCompassSensitivitySelected(int level);
        void onStartCompassTest();
        void onRetryCompass();
    }

    private final Context context;
    private final Callback callback;
    private AlertDialog dialog;

    private boolean trusted;
    private int mode;
    private int sensitivity;
    private int health;
    private boolean available;

    private Button btnTrustOff;
    private Button btnTrustOn;
    private LinearLayout offSection;
    private LinearLayout onSection;
    private Button btnOpenCompass;

    private LinearLayout rowAuto;
    private LinearLayout rowRotation;
    private LinearLayout rowAccelMag;
    private Button btnSensFast;
    private Button btnSensBalanced;
    private Button btnSensSmooth;
    private TextView txtHealthStatus;
    private Button btnTest;
    private Button btnRetry;
    private Button btnDisable;

    public CompassPanel(Context context, Callback callback) {
        this.context = context;
        this.callback = callback;
    }

    public void show(boolean trusted, int mode, int sensitivity, int health, boolean available) {
        this.trusted = trusted;
        this.mode = mode;
        this.sensitivity = sensitivity;
        this.health = health;
        this.available = available;

        ScrollView scroll = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        btnTrustOff = makeChoiceBtn(context.getString(R.string.compass_trust_off));
        btnTrustOn = makeChoiceBtn(context.getString(R.string.compass_trust_on));
        root.addView(btnTrustOff, marginBottomLp(8));
        root.addView(btnTrustOn, marginBottomLp(12));

        offSection = new LinearLayout(context);
        offSection.setOrientation(LinearLayout.VERTICAL);
        TextView offNote = makeText(context.getString(R.string.compass_off_note), 13f, Color.rgb(210, 225, 218));
        offSection.addView(offNote, marginBottomLp(10));
        btnOpenCompass = makeActionBtn(context.getString(R.string.btn_open_compass));
        offSection.addView(btnOpenCompass);
        root.addView(offSection);

        onSection = new LinearLayout(context);
        onSection.setOrientation(LinearLayout.VERTICAL);

        rowAuto = makeSensorRow(R.string.compass_mode_auto, R.string.compass_mode_auto_desc);
        rowRotation = makeSensorRow(R.string.compass_mode_rotation, R.string.compass_mode_rotation_desc);
        rowAccelMag = makeSensorRow(R.string.compass_mode_accel_mag, R.string.compass_mode_accel_mag_desc);
        onSection.addView(rowAuto, marginBottomLp(6));
        onSection.addView(rowRotation, marginBottomLp(6));
        onSection.addView(rowAccelMag, marginBottomLp(8));

        TextView footer = makeText(context.getString(R.string.sensor_footer), 12f, Color.rgb(190, 210, 200));
        onSection.addView(footer, marginBottomLp(12));

        TextView sensTitle = makeText(context.getString(R.string.sensitivity_title), 14f, Color.rgb(212, 175, 55));
        sensTitle.setTypeface(Typeface.DEFAULT_BOLD);
        onSection.addView(sensTitle, marginBottomLp(6));

        LinearLayout sensRow = new LinearLayout(context);
        sensRow.setOrientation(LinearLayout.HORIZONTAL);
        btnSensFast = makeChoiceBtn(context.getString(R.string.sensitivity_fast));
        btnSensBalanced = makeChoiceBtn(context.getString(R.string.sensitivity_balanced));
        btnSensSmooth = makeChoiceBtn(context.getString(R.string.sensitivity_smooth));
        LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cellLp.setMargins(0, 0, dp(4), 0);
        sensRow.addView(btnSensFast, cellLp);
        sensRow.addView(btnSensBalanced, cellLp);
        sensRow.addView(btnSensSmooth, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        onSection.addView(sensRow, marginBottomLp(4));

        TextView sensHint = makeText(context.getString(R.string.sensitivity_hint), 11f, Color.rgb(180, 195, 188));
        onSection.addView(sensHint, marginBottomLp(12));

        txtHealthStatus = makeText("", 13f, Color.WHITE);
        onSection.addView(txtHealthStatus, marginBottomLp(8));

        LinearLayout actionRow = new LinearLayout(context);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        btnTest = makeActionBtn(context.getString(R.string.btn_compass_test));
        btnRetry = makeActionBtn(context.getString(R.string.action_retry));
        btnDisable = makeActionBtn(context.getString(R.string.action_disable_compass));
        actionRow.addView(btnTest, cellLp);
        actionRow.addView(btnRetry, cellLp);
        actionRow.addView(btnDisable, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        onSection.addView(actionRow);

        root.addView(onSection);
        scroll.addView(root);

        refreshPanelUi();

        dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.compass_panel_title)
                .setView(scroll)
                .setNegativeButton(R.string.tool_close, null)
                .show();
    }

    private void refreshPanelUi() {
        styleToggle(btnTrustOff, !trusted);
        styleToggle(btnTrustOn, trusted);
        offSection.setVisibility(trusted ? View.GONE : View.VISIBLE);
        onSection.setVisibility(trusted ? View.VISIBLE : View.GONE);

        styleRow(rowAuto, mode == CompassSensorManager.MODE_AUTO);
        styleRow(rowRotation, mode == CompassSensorManager.MODE_ROTATION_VECTOR);
        styleRow(rowAccelMag, mode == CompassSensorManager.MODE_ACCEL_MAG);

        styleToggle(btnSensFast, sensitivity == LowPassFilter.SENSITIVITY_FAST);
        styleToggle(btnSensBalanced, sensitivity == LowPassFilter.SENSITIVITY_BALANCED);
        styleToggle(btnSensSmooth, sensitivity == LowPassFilter.SENSITIVITY_SMOOTH);

        if (!available || health == CompassHealth.UNAVAILABLE) {
            txtHealthStatus.setText(R.string.health_unavailable);
            txtHealthStatus.setTextColor(Color.rgb(255, 140, 140));
        } else if (health == CompassHealth.UNRESPONSIVE) {
            txtHealthStatus.setText(R.string.health_unresponsive);
            txtHealthStatus.setTextColor(Color.rgb(255, 140, 140));
        } else if (health == CompassHealth.INTERFERENCE) {
            txtHealthStatus.setText(R.string.health_interference);
            txtHealthStatus.setTextColor(Color.rgb(255, 138, 128));
        } else if (health == CompassHealth.DOUBT) {
            txtHealthStatus.setText(R.string.health_unstable);
            txtHealthStatus.setTextColor(Color.rgb(255, 224, 130));
        } else {
            txtHealthStatus.setText(R.string.health_good);
            txtHealthStatus.setTextColor(Color.rgb(160, 230, 180));
        }
    }

    @Override
    public void onClick(View v) {
        if (v == btnTrustOff || v == btnDisable) {
            trusted = false;
            callback.onCompassTrustChanged(false);
            refreshPanelUi();
        } else if (v == btnTrustOn || v == btnOpenCompass) {
            trusted = true;
            callback.onCompassTrustChanged(true);
            refreshPanelUi();
        } else if (v == rowAuto) {
            mode = CompassSensorManager.MODE_AUTO;
            callback.onCompassModeSelected(mode);
            refreshPanelUi();
        } else if (v == rowRotation) {
            mode = CompassSensorManager.MODE_ROTATION_VECTOR;
            callback.onCompassModeSelected(mode);
            refreshPanelUi();
        } else if (v == rowAccelMag) {
            mode = CompassSensorManager.MODE_ACCEL_MAG;
            callback.onCompassModeSelected(mode);
            refreshPanelUi();
        } else if (v == btnSensFast) {
            sensitivity = LowPassFilter.SENSITIVITY_FAST;
            callback.onCompassSensitivitySelected(sensitivity);
            refreshPanelUi();
        } else if (v == btnSensBalanced) {
            sensitivity = LowPassFilter.SENSITIVITY_BALANCED;
            callback.onCompassSensitivitySelected(sensitivity);
            refreshPanelUi();
        } else if (v == btnSensSmooth) {
            sensitivity = LowPassFilter.SENSITIVITY_SMOOTH;
            callback.onCompassSensitivitySelected(sensitivity);
            refreshPanelUi();
        } else if (v == btnTest) {
            if (dialog != null) dialog.dismiss();
            callback.onStartCompassTest();
        } else if (v == btnRetry) {
            callback.onRetryCompass();
        }
    }

    private LinearLayout makeSensorRow(int titleRes, int descRes) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        int p = dp(10);
        row.setPadding(p, p, p, p);
        row.setOnClickListener(this);

        TextView t = makeText(context.getString(titleRes), 14f, Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        TextView d = makeText(context.getString(descRes), 12f, Color.rgb(200, 212, 206));
        row.addView(t);
        row.addView(d);
        return row;
    }

    private void styleRow(LinearLayout row, boolean selected) {
        row.setBackgroundDrawable(makeBg(
                selected ? Color.argb(235, 15, 81, 50) : Color.argb(200, 25, 38, 32),
                selected ? Color.rgb(212, 175, 55) : Color.rgb(60, 80, 70)));
    }

    private void styleToggle(Button btn, boolean selected) {
        btn.setBackgroundDrawable(makeBg(
                selected ? Color.argb(240, 15, 81, 50) : Color.argb(200, 35, 48, 42),
                selected ? Color.rgb(212, 175, 55) : Color.rgb(70, 90, 80)));
    }

    private Button makeChoiceBtn(String text) {
        Button b = new Button(context);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        b.setMinimumHeight(dp(48));
        b.setOnClickListener(this);
        return b;
    }

    private Button makeActionBtn(String text) {
        Button b = new Button(context);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        b.setMinimumHeight(dp(48));
        b.setBackgroundDrawable(makeBg(Color.argb(230, 15, 81, 50), Color.rgb(212, 175, 55)));
        b.setOnClickListener(this);
        return b;
    }

    private TextView makeText(String text, float sp, int color) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        return tv;
    }

    private LinearLayout.LayoutParams marginBottomLp(int dpVal) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(dpVal));
        return lp;
    }

    private GradientDrawable makeBg(int fill, int stroke) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setStroke(dp(1), stroke);
        gd.setCornerRadius(dp(8));
        return gd;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, context.getResources().getDisplayMetrics()));
    }
}
