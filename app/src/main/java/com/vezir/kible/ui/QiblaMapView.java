package com.vezir.kible.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.vezir.kible.data.map.TileRepository;
import com.vezir.kible.domain.QiblaCalculator;
import com.vezir.kible.domain.TileMath;
import com.vezir.kible.domain.model.GeoPoint;

/**
 * Custom Canvas-based OSM slippy map view with draggable manual pin,
 * Qibla direction ray over streets, and live phone heading indicator.
 */
public final class QiblaMapView extends View implements TileRepository.TileCallback {

    public interface OnCenterChangedListener {
        void onCenterChanged(GeoPoint newCenter, boolean fromUserDrag);
    }

    private final TileRepository tileRepository;
    private final int touchSlop;

    private GeoPoint center = new GeoPoint(41.0082, 28.9784);
    private int zoom = 15;
    private double qiblaBearingDeg = 151.0;
    private float headingDeg = 0f;
    private boolean hasHeading = false;
    private boolean isAligned = false;

    private OnCenterChangedListener centerChangedListener;

    private float lastTouchX;
    private float lastTouchY;
    private float downX;
    private float downY;
    private boolean dragging;

    private final Paint bgPaint = new Paint();
    private final Paint gridPaint = new Paint();
    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint qiblaGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint qiblaLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();
    private final Path arrowPath = new Path();

    @Override
    public void onTileLoaded() {
        invalidate();
    }

    public QiblaMapView(Context context, TileRepository tileRepository) {
        super(context);
        this.tileRepository = tileRepository;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        bgPaint.setColor(Color.rgb(16, 26, 22));
        gridPaint.setColor(Color.rgb(28, 44, 37));
        gridPaint.setStrokeWidth(1f);

        qiblaGlowPaint.setColor(Color.argb(90, 212, 175, 55));
        qiblaGlowPaint.setStyle(Paint.Style.STROKE);
        qiblaGlowPaint.setStrokeWidth(dp(10f));
        qiblaGlowPaint.setStrokeCap(Paint.Cap.ROUND);

        qiblaLinePaint.setColor(Color.rgb(212, 175, 55));
        qiblaLinePaint.setStyle(Paint.Style.STROKE);
        qiblaLinePaint.setStrokeWidth(dp(4f));
        qiblaLinePaint.setStrokeCap(Paint.Cap.ROUND);

        headingPaint.setColor(Color.argb(180, 76, 175, 80));
        headingPaint.setStyle(Paint.Style.STROKE);
        headingPaint.setStrokeWidth(dp(3f));
        headingPaint.setPathEffect(new DashPathEffect(new float[]{dp(10f), dp(8f)}, 0f));

        pinFillPaint.setColor(Color.rgb(15, 81, 50));
        pinFillPaint.setStyle(Paint.Style.FILL);

        pinStrokePaint.setColor(Color.rgb(212, 175, 55));
        pinStrokePaint.setStyle(Paint.Style.STROKE);
        pinStrokePaint.setStrokeWidth(dp(3f));

        arrowPaint.setStyle(Paint.Style.FILL);
    }

    public void setOnCenterChangedListener(OnCenterChangedListener listener) {
        this.centerChangedListener = listener;
    }

    public void setCenter(GeoPoint point, boolean notify) {
        if (point == null) return;
        this.center = new GeoPoint(
                TileMath.clampLatitude(point.latitude),
                TileMath.wrapLongitude(point.longitude)
        );
        if (notify && centerChangedListener != null) {
            centerChangedListener.onCenterChanged(this.center, false);
        }
        invalidate();
    }

    public GeoPoint getCenter() {
        return center;
    }

    public void setZoom(int newZoom) {
        this.zoom = TileMath.clampZoom(newZoom);
        invalidate();
    }

    public int getZoom() {
        return zoom;
    }

    public void updateQiblaAndHeading(double qiblaBearingDeg, float headingDeg, boolean hasHeading) {
        this.qiblaBearingDeg = qiblaBearingDeg;
        this.headingDeg = headingDeg;
        this.hasHeading = hasHeading;
        this.isAligned = hasHeading && Math.abs(QiblaCalculator.shortestAngleDelta(headingDeg, qiblaBearingDeg)) <= 5.0;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getAction() & MotionEvent.ACTION_MASK;
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                lastTouchX = downX;
                lastTouchY = downY;
                dragging = false;
                return true;

            case MotionEvent.ACTION_MOVE:
                float x = event.getX();
                float y = event.getY();
                float dx = x - lastTouchX;
                float dy = y - lastTouchY;
                if (!dragging) {
                    float totalDx = x - downX;
                    float totalDy = y - downY;
                    if (totalDx * totalDx + totalDy * totalDy > touchSlop * touchSlop) {
                        dragging = true;
                    }
                }
                if (dragging) {
                    double worldX = TileMath.lonToWorldX(center.longitude, zoom) - dx;
                    double worldY = TileMath.latToWorldY(center.latitude, zoom) - dy;
                    center = TileMath.worldToGeo(worldX, worldY, zoom);
                    if (centerChangedListener != null) {
                        centerChangedListener.onCenterChanged(center, true);
                    }
                    invalidate();
                }
                lastTouchX = x;
                lastTouchY = y;
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        canvas.drawRect(0, 0, width, height, bgPaint);

        double centerWorldX = TileMath.lonToWorldX(center.longitude, zoom);
        double centerWorldY = TileMath.latToWorldY(center.latitude, zoom);
        double topLeftWorldX = centerWorldX - width / 2.0;
        double topLeftWorldY = centerWorldY - height / 2.0;

        int minTileX = (int) Math.floor(topLeftWorldX / TileMath.TILE_SIZE);
        int maxTileX = (int) Math.floor((topLeftWorldX + width) / TileMath.TILE_SIZE);
        int minTileY = (int) Math.floor(topLeftWorldY / TileMath.TILE_SIZE);
        int maxTileY = (int) Math.floor((topLeftWorldY + height) / TileMath.TILE_SIZE);
        int maxIndex = (1 << zoom) - 1;

        for (int ty = minTileY; ty <= maxTileY; ty++) {
            if (ty < 0 || ty > maxIndex) continue;
            for (int tx = minTileX; tx <= maxTileX; tx++) {
                int wrappedX = TileMath.wrapTileX(tx, zoom);
                int screenX = (int) Math.round(tx * TileMath.TILE_SIZE - topLeftWorldX);
                int screenY = (int) Math.round(ty * TileMath.TILE_SIZE - topLeftWorldY);
                dstRect.set(screenX, screenY, screenX + TileMath.TILE_SIZE, screenY + TileMath.TILE_SIZE);

                Bitmap tile = tileRepository.getTileIfCached(zoom, wrappedX, ty, this);
                if (tile != null && !tile.isRecycled()) {
                    srcRect.set(0, 0, tile.getWidth(), tile.getHeight());
                    canvas.drawBitmap(tile, srcRect, dstRect, tilePaint);
                } else {
                    canvas.drawRect(dstRect, gridPaint);
                    canvas.drawLine(screenX, screenY, screenX + TileMath.TILE_SIZE, screenY, gridPaint);
                    canvas.drawLine(screenX, screenY, screenX, screenY + TileMath.TILE_SIZE, gridPaint);
                }
            }
        }

        float cx = width / 2f;
        float cy = height / 2f;
        float rayLength = Math.max(width, height) * 0.45f;

        // Draw phone heading dashed line (where device top points relative to True North)
        if (hasHeading) {
            double hRad = Math.toRadians(headingDeg);
            float hx = cx + (float) (Math.sin(hRad) * rayLength * 0.72f);
            float hy = cy - (float) (Math.cos(hRad) * rayLength * 0.72f);
            headingPaint.setColor(isAligned ? Color.argb(230, 46, 204, 113) : Color.argb(180, 120, 200, 255));
            canvas.drawLine(cx, cy, hx, hy, headingPaint);
        }

        // Draw Qibla ray over the street map
        double qRad = Math.toRadians(qiblaBearingDeg);
        float qx = cx + (float) (Math.sin(qRad) * rayLength);
        float qy = cy - (float) (Math.cos(qRad) * rayLength);

        qiblaGlowPaint.setColor(isAligned ? Color.argb(110, 46, 204, 113) : Color.argb(90, 212, 175, 55));
        qiblaLinePaint.setColor(isAligned ? Color.rgb(46, 204, 113) : Color.rgb(212, 175, 55));
        canvas.drawLine(cx, cy, qx, qy, qiblaGlowPaint);
        canvas.drawLine(cx, cy, qx, qy, qiblaLinePaint);

        // Arrowhead at the end of the Qibla ray
        drawArrowHead(canvas, qx, qy, qiblaBearingDeg, isAligned ? Color.rgb(46, 204, 113) : Color.rgb(212, 175, 55));

        // Center pin representing current/manual position
        canvas.drawCircle(cx, cy, dp(10f), pinFillPaint);
        canvas.drawCircle(cx, cy, dp(10f), pinStrokePaint);
    }

    private void drawArrowHead(Canvas canvas, float tipX, float tipY, double bearingDeg, int color) {
        float size = dp(14f);
        double rad = Math.toRadians(bearingDeg);
        double leftRad = rad + Math.toRadians(150);
        double rightRad = rad - Math.toRadians(150);

        arrowPath.reset();
        arrowPath.moveTo(tipX, tipY);
        arrowPath.lineTo(tipX + (float) (Math.sin(leftRad) * size), tipY - (float) (Math.cos(leftRad) * size));
        arrowPath.lineTo(tipX + (float) (Math.sin(rightRad) * size), tipY - (float) (Math.cos(rightRad) * size));
        arrowPath.close();

        arrowPaint.setColor(color);
        canvas.drawPath(arrowPath, arrowPaint);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
