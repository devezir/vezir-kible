package com.vezir.kible.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.vezir.kible.R;

/**
 * PLAN.md bottom-centered expandable ToolDockView:
 * - Closed: single "Araçlar ▲" button (>= 48dp touch target)
 * - Open: 4x2 panel in portrait (scrollable for 200% font / 320dp), horizontal row in landscape
 * - Supports buttonStyle (0=BOTH, 1=ICON, 2=TEXT) and buttonSize (0=Small, 1=Normal, 2=Large)
 */
public final class ToolDockView extends LinearLayout implements View.OnClickListener {

    public interface Listener {
        void onDockRecenter();
        void onDockTogglePinLock();
        void onDockToggleMapFollow();
        void onDockOpenLayer();
        void onDockOpenCompass();
        void onDockZoomIn();
        void onDockZoomOut();
        void onDockResetNorth();
        void onDockOpenSettings();
    }

    public static final int STYLE_BOTH = 0;
    public static final int STYLE_ICON = 1;
    public static final int STYLE_TEXT = 2;

    private final Listener listener;
    private final LinearLayout panelContainer;
    private final ScrollView panelScroll;
    private final Button btnToggle;

    private final Button btnRecenter;
    private final Button btnPinLock;
    private final Button btnMapFollow;
    private final Button btnLayer;
    private final Button btnCompass;
    private final LinearLayout zoomGroup;
    private final Button btnZoomOut;
    private final Button btnZoomIn;
    private final Button btnResetNorth;
    private final Button btnSettings;

    private boolean open;
    private int buttonStyle = STYLE_BOTH;
    private int buttonSize = 1;

    public ToolDockView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);

        panelScroll = new ScrollView(context);
        panelScroll.setVisibility(GONE);

        panelContainer = new LinearLayout(context);
        panelContainer.setOrientation(VERTICAL);
        panelContainer.setPadding(dp(8), dp(8), dp(8), dp(8));
        panelContainer.setBackgroundDrawable(makeBg(Color.argb(242, 11, 30, 22), Color.rgb(212, 175, 55)));

        btnRecenter = createDockBtn();
        btnPinLock = createDockBtn();
        btnMapFollow = createDockBtn();
        btnLayer = createDockBtn();
        btnCompass = createDockBtn();
        btnResetNorth = createDockBtn();
        btnSettings = createDockBtn();

        zoomGroup = new LinearLayout(context);
        zoomGroup.setOrientation(HORIZONTAL);
        btnZoomOut = createDockBtn();
        btnZoomIn = createDockBtn();
        LinearLayout.LayoutParams zLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        zLp.setMargins(0, 0, dp(4), 0);
        zoomGroup.addView(btnZoomOut, zLp);
        zoomGroup.addView(btnZoomIn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        rebuildGrid();
        panelScroll.addView(panelContainer);

        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollLp.setMargins(0, 0, 0, dp(8));
        addView(panelScroll, scrollLp);

        btnToggle = new Button(context);
        btnToggle.setTextColor(Color.WHITE);
        btnToggle.setMinimumHeight(dp(48));
        btnToggle.setMinimumWidth(dp(120));
        btnToggle.setPadding(dp(16), dp(8), dp(16), dp(8));
        btnToggle.setBackgroundDrawable(makeBg(Color.argb(238, 15, 81, 50), Color.rgb(212, 175, 55)));
        btnToggle.setOnClickListener(this);
        addView(btnToggle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public void rebuildGrid() {
        panelContainer.removeAllViews();
        detachFromParent(btnRecenter);
        detachFromParent(btnPinLock);
        detachFromParent(btnMapFollow);
        detachFromParent(btnLayer);
        detachFromParent(btnCompass);
        detachFromParent(zoomGroup);
        detachFromParent(btnResetNorth);
        detachFromParent(btnSettings);

        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (landscape) {
            HorizontalScrollView hScroll = new HorizontalScrollView(getContext());
            LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(HORIZONTAL);
            addCell(row, btnRecenter, true);
            addCell(row, btnPinLock, true);
            addCell(row, btnMapFollow, true);
            addCell(row, btnLayer, true);
            addCell(row, btnCompass, true);
            addCell(row, zoomGroup, true);
            addCell(row, btnResetNorth, true);
            addCell(row, btnSettings, false);
            hScroll.addView(row);
            panelContainer.addView(hScroll);
        } else {
            LinearLayout row1 = new LinearLayout(getContext());
            row1.setOrientation(HORIZONTAL);
            addWeightedCell(row1, btnRecenter, true);
            addWeightedCell(row1, btnPinLock, true);
            addWeightedCell(row1, btnMapFollow, true);
            addWeightedCell(row1, btnLayer, false);
            LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            r1Lp.setMargins(0, 0, 0, dp(8));
            panelContainer.addView(row1, r1Lp);

            LinearLayout row2 = new LinearLayout(getContext());
            row2.setOrientation(HORIZONTAL);
            addWeightedCell(row2, btnCompass, true);
            addWeightedCell(row2, zoomGroup, true);
            addWeightedCell(row2, btnResetNorth, true);
            addWeightedCell(row2, btnSettings, false);
            panelContainer.addView(row2, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private void addWeightedCell(LinearLayout row, View child, boolean rightMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (rightMargin) lp.setMargins(0, 0, dp(6), 0);
        row.addView(child, lp);
    }

    private void addCell(LinearLayout row, View child, boolean rightMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (rightMargin) lp.setMargins(0, 0, dp(8), 0);
        row.addView(child, lp);
    }

    private static void detachFromParent(View v) {
        if (v.getParent() instanceof ViewGroup) {
            ((ViewGroup) v.getParent()).removeView(v);
        }
    }

    public boolean isOpen() {
        return open;
    }

    public void setOpen(boolean open) {
        this.open = open;
        panelScroll.setVisibility(open ? VISIBLE : GONE);
        updateToggleText();
    }

    public void updateState(
            int buttonStyle,
            int buttonSize,
            boolean pinLocked,
            boolean compassTrusted,
            boolean mapFollow,
            boolean hasRotation) {
        this.buttonStyle = buttonStyle;
        this.buttonSize = buttonSize;

        int minH = dp(buttonSize == 0 ? 48 : (buttonSize == 2 ? 72 : 64));
        float textSp = buttonSize == 0 ? 10f : (buttonSize == 2 ? 13f : 11f);
        int iconPx = dp(buttonSize == 0 ? 18 : (buttonSize == 2 ? 26 : 22));

        applyBtn(btnRecenter, ToolIcons.RECENTER, getContext().getString(R.string.btn_recenter), minH, textSp, iconPx);
        applyBtn(btnPinLock,
                pinLocked ? ToolIcons.LOCK : ToolIcons.UNLOCK,
                getContext().getString(pinLocked ? R.string.btn_unlock_pin : R.string.btn_lock_pin),
                minH, textSp, iconPx);
        applyBtn(btnMapFollow,
                ToolIcons.FOLLOW,
                getContext().getString(mapFollow ? R.string.btn_mode_compass_follow : R.string.btn_mode_free),
                minH, textSp, iconPx);
        applyBtn(btnLayer, ToolIcons.LAYER, getContext().getString(R.string.btn_layer), minH, textSp, iconPx);
        applyBtn(btnCompass, ToolIcons.COMPASS, getContext().getString(R.string.compass_panel_title), minH, textSp, iconPx);
        applyBtn(btnResetNorth, ToolIcons.NORTH, getContext().getString(R.string.btn_reset_north), minH, textSp, iconPx);
        applyBtn(btnSettings, ToolIcons.SETTINGS, getContext().getString(R.string.btn_settings), minH, textSp, iconPx);

        applyZoomBtn(btnZoomOut, ToolIcons.ZOOM_OUT, getContext().getString(R.string.btn_zoom_out), minH, iconPx);
        applyZoomBtn(btnZoomIn, ToolIcons.ZOOM_IN, getContext().getString(R.string.btn_zoom_in), minH, iconPx);

        btnMapFollow.setEnabled(true);
        btnMapFollow.setBackgroundDrawable(makeBg(
                (compassTrusted && mapFollow) ? Color.argb(235, 15, 81, 50) : Color.argb(220, 45, 58, 52),
                Color.rgb(212, 175, 55)));
        btnPinLock.setBackgroundDrawable(makeBg(
                pinLocked ? Color.argb(235, 15, 81, 50) : Color.argb(235, 150, 95, 20),
                Color.rgb(212, 175, 55)));
        btnResetNorth.setVisibility(hasRotation ? VISIBLE : INVISIBLE);
        btnResetNorth.setEnabled(hasRotation);

        updateToggleText();
    }

    private void updateToggleText() {
        String label = getContext().getString(open ? R.string.tool_close : R.string.tool_dock);
        btnToggle.setText(open ? label + " ▼" : label + " ▲");
        btnToggle.setContentDescription(label);
        btnToggle.setCompoundDrawablesWithIntrinsicBounds(
                ToolIcons.create(ToolIcons.MENU, dp(18), Color.rgb(212, 175, 55)),
                null, null, null);
        btnToggle.setCompoundDrawablePadding(dp(8));
    }

    private void applyBtn(Button btn, int iconKind, String label, int minH, float textSp, int iconPx) {
        btn.setMinimumHeight(minH);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        btn.setContentDescription(label);
        if (buttonStyle == STYLE_ICON) {
            btn.setText("");
            btn.setCompoundDrawablesWithIntrinsicBounds(null, ToolIcons.create(iconKind, iconPx, Color.WHITE), null, null);
            btn.setCompoundDrawablePadding(0);
        } else if (buttonStyle == STYLE_TEXT) {
            btn.setText(label);
            btn.setCompoundDrawablesWithIntrinsicBounds(null, null, null, null);
        } else {
            btn.setText(label);
            btn.setCompoundDrawablesWithIntrinsicBounds(null, ToolIcons.create(iconKind, iconPx, Color.WHITE), null, null);
            btn.setCompoundDrawablePadding(dp(3));
        }
    }

    private void applyZoomBtn(Button btn, int iconKind, String desc, int minH, int iconPx) {
        btn.setMinimumHeight(minH);
        btn.setText("");
        btn.setContentDescription(desc);
        btn.setCompoundDrawablesWithIntrinsicBounds(null, ToolIcons.create(iconKind, iconPx, Color.WHITE), null, null);
    }

    private Button createDockBtn() {
        Button btn = new Button(getContext());
        btn.setTextColor(Color.WHITE);
        btn.setPadding(dp(4), dp(6), dp(4), dp(6));
        btn.setBackgroundDrawable(makeBg(Color.argb(230, 15, 81, 50), Color.rgb(212, 175, 55)));
        btn.setOnClickListener(this);
        return btn;
    }

    @Override
    public void onClick(View v) {
        if (v == btnToggle) {
            setOpen(!open);
            return;
        }
        if (v == btnRecenter) {
            setOpen(false);
            listener.onDockRecenter();
        } else if (v == btnPinLock) {
            listener.onDockTogglePinLock();
        } else if (v == btnMapFollow) {
            listener.onDockToggleMapFollow();
        } else if (v == btnLayer) {
            setOpen(false);
            listener.onDockOpenLayer();
        } else if (v == btnCompass) {
            setOpen(false);
            listener.onDockOpenCompass();
        } else if (v == btnZoomIn) {
            listener.onDockZoomIn();
        } else if (v == btnZoomOut) {
            listener.onDockZoomOut();
        } else if (v == btnResetNorth) {
            listener.onDockResetNorth();
        } else if (v == btnSettings) {
            setOpen(false);
            listener.onDockOpenSettings();
        }
    }

    private GradientDrawable makeBg(int fill, int stroke) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setStroke(dp(1), stroke);
        gd.setCornerRadius(dp(10));
        return gd;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
