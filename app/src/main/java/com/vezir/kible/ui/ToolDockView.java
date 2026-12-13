package com.vezir.kible.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

import com.vezir.kible.R;

/**
 * Bottom-right expandable ToolDockView:
 * - Collapsed: single textless bottom-right arrow button (>= 48dp)
 * - Expanded: unified info slot + non-scrolling 2-row 4x2 grid with
 *   Reset North in Row 2 and the toggle button in the bottom-right cell.
 */
public final class ToolDockView extends LinearLayout implements View.OnClickListener {

    public interface Listener {
        void onDockRecenter();
        void onDockTogglePinLock();
        void onDockToggleMapFollow();
        void onDockOpenLayer();
        void onDockOpenCompass();
        void onDockResetNorth();
        void onDockOpenSettings();
    }

    public static final int STYLE_BOTH = 0;
    public static final int STYLE_ICON = 1;
    public static final int STYLE_TEXT = 2;

    private final Listener listener;
    private final LinearLayout panelContainer;
    private final LinearLayout infoSlot;
    private final View infoDivider;
    private final LinearLayout row1;
    private final LinearLayout row2;
    private final Button btnToggle;

    private final Button btnRecenter;
    private final Button btnPinLock;
    private final Button btnMapFollow;
    private final Button btnLayer;
    private final Button btnCompass;
    private final Button btnResetNorth;
    private final Button btnSettings;

    private boolean open;
    private int buttonStyle = STYLE_BOTH;
    private int buttonSize = 1;

    public ToolDockView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setOrientation(VERTICAL);
        setGravity(Gravity.RIGHT | Gravity.BOTTOM);

        panelContainer = new LinearLayout(context);
        panelContainer.setOrientation(VERTICAL);
        panelContainer.setPadding(dp(8), dp(8), dp(8), dp(8));
        panelContainer.setBackgroundDrawable(makeBg(Color.argb(242, 11, 30, 22), Color.rgb(212, 175, 55)));

        infoSlot = new LinearLayout(context);
        infoSlot.setOrientation(VERTICAL);
        panelContainer.addView(infoSlot, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        infoDivider = new View(context);
        infoDivider.setBackgroundColor(Color.argb(90, 212, 175, 55));
        infoDivider.setVisibility(GONE);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        divLp.setMargins(0, dp(6), 0, dp(8));
        panelContainer.addView(infoDivider, divLp);

        btnRecenter = createDockBtn();
        btnPinLock = createDockBtn();
        btnMapFollow = createDockBtn();
        btnLayer = createDockBtn();
        btnCompass = createDockBtn();
        btnResetNorth = createDockBtn();
        btnSettings = createDockBtn();

        btnToggle = new Button(context);
        btnToggle.setText("");
        btnToggle.setTextColor(Color.WHITE);
        btnToggle.setMinimumHeight(dp(48));
        btnToggle.setMinimumWidth(dp(48));
        btnToggle.setPadding(dp(10), dp(10), dp(10), dp(10));
        btnToggle.setBackgroundDrawable(makeBg(Color.argb(238, 15, 81, 50), Color.rgb(212, 175, 55)));
        btnToggle.setOnClickListener(this);

        row1 = new LinearLayout(context);
        row1.setOrientation(HORIZONTAL);
        addWeightedCell(row1, btnRecenter, true);
        addWeightedCell(row1, btnPinLock, true);
        addWeightedCell(row1, btnMapFollow, true);
        addWeightedCell(row1, btnLayer, false);
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1Lp.setMargins(0, 0, 0, dp(8));
        panelContainer.addView(row1, r1Lp);

        row2 = new LinearLayout(context);
        row2.setOrientation(HORIZONTAL);
        addWeightedCell(row2, btnCompass, true);
        addWeightedCell(row2, btnResetNorth, true);
        addWeightedCell(row2, btnSettings, true);
        panelContainer.addView(row2, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addView(panelContainer, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panelContainer.setVisibility(GONE);

        LayoutParams collapsedLp = new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        collapsedLp.gravity = Gravity.RIGHT;
        addView(btnToggle, collapsedLp);

        updateToggleVisual();
    }

    public void setInfoContent(View infoView) {
        infoSlot.removeAllViews();
        if (infoView != null) {
            detachFromParent(infoView);
            infoSlot.addView(infoView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            infoDivider.setVisibility(VISIBLE);
        } else {
            infoDivider.setVisibility(GONE);
        }
    }

    public void rebuildGrid() {
        requestLayout();
    }

    private void addWeightedCell(LinearLayout row, View child, boolean rightMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (rightMargin) lp.setMargins(0, 0, dp(6), 0);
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
        if (this.open == open) return;
        this.open = open;
        detachFromParent(btnToggle);
        if (open) {
            addWeightedCell(row2, btnToggle, false);
            panelContainer.setVisibility(VISIBLE);
        } else {
            panelContainer.setVisibility(GONE);
            LayoutParams collapsedLp = new LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            collapsedLp.gravity = Gravity.RIGHT;
            addView(btnToggle, collapsedLp);
        }
        updateToggleVisual();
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

        btnToggle.setMinimumHeight(open ? minH : dp(48));

        btnMapFollow.setBackgroundDrawable(makeBg(
                (compassTrusted && mapFollow) ? Color.argb(235, 15, 81, 50) : Color.argb(220, 45, 58, 52),
                Color.rgb(212, 175, 55)));
        btnPinLock.setBackgroundDrawable(makeBg(
                pinLocked ? Color.argb(235, 15, 81, 50) : Color.argb(235, 150, 95, 20),
                Color.rgb(212, 175, 55)));
        btnResetNorth.setVisibility(VISIBLE);
        btnResetNorth.setEnabled(hasRotation);
        btnResetNorth.setBackgroundDrawable(makeBg(
                hasRotation ? Color.argb(230, 15, 81, 50) : Color.argb(140, 40, 52, 46),
                hasRotation ? Color.rgb(212, 175, 55) : Color.argb(120, 140, 150, 145)));

        updateToggleVisual();
    }

    private void updateToggleVisual() {
        btnToggle.setText("");
        String desc = getContext().getString(open ? R.string.tool_close : R.string.tool_dock);
        btnToggle.setContentDescription(desc);
        int iconSize = dp(22);
        btnToggle.setCompoundDrawablesWithIntrinsicBounds(
                null,
                ToolIcons.create(ToolIcons.ARROW_COLLAPSE, iconSize, Color.rgb(212, 175, 55)),
                null,
                null);
        btnToggle.setCompoundDrawablePadding(0);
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
