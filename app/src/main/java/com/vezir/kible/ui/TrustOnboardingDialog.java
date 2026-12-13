package com.vezir.kible.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.vezir.kible.R;
import com.vezir.kible.data.sensor.CompassSensorManager;
import com.vezir.kible.domain.compass.CompassDiagnostics;

/**
 * PLAN.md first-launch Trust Onboarding + optional 10-second flat 90° compass test.
 */
public final class TrustOnboardingDialog implements
        DialogInterface.OnClickListener,
        CompassSensorManager.Listener {

    public interface Callback {
        void onOnboardingCompleted(boolean trustCompass, float testDeltaDeg);
    }

    private static final int STEP_WELCOME = 1;
    private static final int STEP_TEST = 2;

    private final Context context;
    private final CompassSensorManager sensorManager;
    private final Callback callback;

    private int step;
    private AlertDialog activeDialog;
    private TextView liveHeadingView;
    private float startAngle = -1f;
    private float maxDeltaDeg = 0f;

    public TrustOnboardingDialog(Context context, CompassSensorManager sensorManager, Callback callback) {
        this.context = context;
        this.sensorManager = sensorManager;
        this.callback = callback;
    }

    public void showWelcome() {
        step = STEP_WELCOME;
        activeDialog = new AlertDialog.Builder(context)
                .setTitle(R.string.trust_title)
                .setMessage(R.string.trust_body)
                .setPositiveButton(R.string.trust_ok, this)
                .setNeutralButton(R.string.trust_try, this)
                .setCancelable(false)
                .show();
    }

    public void showCompassTest() {
        step = STEP_TEST;
        startAngle = -1f;
        maxDeltaDeg = 0f;

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 16f, context.getResources().getDisplayMetrics()));
        box.setPadding(pad, pad, pad, pad);

        TextView body = new TextView(context);
        body.setText(R.string.trust_test_body);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        box.addView(body);

        liveHeadingView = new TextView(context);
        liveHeadingView.setText(R.string.heading_waiting);
        liveHeadingView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        liveHeadingView.setTextColor(Color.rgb(212, 175, 55));
        liveHeadingView.setPadding(0, pad / 2, 0, 0);
        box.addView(liveHeadingView);

        if (sensorManager.isCompassAvailable()) {
            sensorManager.start(this);
        }

        activeDialog = new AlertDialog.Builder(context)
                .setTitle(R.string.trust_test_title)
                .setView(box)
                .setPositiveButton(R.string.trust_test_yes, this)
                .setNegativeButton(R.string.trust_test_no, this)
                .setNeutralButton(R.string.trust_test_later, this)
                .setCancelable(false)
                .show();
    }

    @Override
    public void onClick(DialogInterface dialog, int which) {
        if (step == STEP_WELCOME) {
            dialog.dismiss();
            if (which == DialogInterface.BUTTON_NEUTRAL) {
                showCompassTest();
            } else {
                callback.onOnboardingCompleted(false, -1f);
            }
        } else if (step == STEP_TEST) {
            sensorManager.stop();
            dialog.dismiss();
            if (which == DialogInterface.BUTTON_POSITIVE) {
                new AlertDialog.Builder(context)
                        .setMessage(R.string.trust_result_yes)
                        .setPositiveButton(R.string.trust_ok, null)
                        .show();
                callback.onOnboardingCompleted(true, maxDeltaDeg);
            } else if (which == DialogInterface.BUTTON_NEGATIVE) {
                new AlertDialog.Builder(context)
                        .setMessage(R.string.trust_result_no)
                        .setPositiveButton(R.string.trust_ok, null)
                        .show();
                callback.onOnboardingCompleted(false, maxDeltaDeg);
            } else {
                callback.onOnboardingCompleted(false, maxDeltaDeg);
            }
        }
    }

    @Override
    public void onHeadingChanged(float trueNorthHeadingDeg) {
        if (startAngle < 0f) {
            startAngle = trueNorthHeadingDeg;
        }
        float delta = (float) CompassDiagnostics.yawDeltaAbs(startAngle, trueNorthHeadingDeg);
        if (delta > maxDeltaDeg) {
            maxDeltaDeg = delta;
        }
        if (liveHeadingView != null) {
            int rounded = Math.round(trueNorthHeadingDeg) % 360;
            liveHeadingView.setText(context.getString(R.string.heading_angle_label, rounded));
        }
    }

    @Override
    public void onCompassHealth(int healthState) {
    }
}
