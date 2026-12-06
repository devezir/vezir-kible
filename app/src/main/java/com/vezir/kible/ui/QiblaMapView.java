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
import android.view.ScaleGestureDetector;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Scroller;

import com.vezir.kible.data.map.TileRepository;
import com.vezir.kible.domain.QiblaCalculator;
import com.vezir.kible.domain.TileMath;
import com.vezir.kible.domain.model.GeoPoint;

/**
 * Custom Canvas-based OSM slippy map view with:
 * - Pinch-to-zoom, double-tap zoom, and fling inertia
 * - Density-scaled tiles and parent-zoom fallback (no grey flicker)
 * - Draggable manual pin
 * - Street Alignment Mode (map rotation for sensor-free street matching)
 * - Qibla direction ray, live phone heading ray, and Sun azimuth indicator
 */
public final class QiblaMapView extends View implements
        TileRepository.TileCallback,
        ScaleGestureDetector.OnScaleGestureListener {

    public interface MapInteractionListener {
        void onCenterChanged(GeoPoint newCenter, boolean fromUserDrag);
        void onCenterDragFinished(GeoPoint finalCenter);
        void onZoomChanged(int newZoom);
        void onMapRotationChanged(float rotationDeg);
        void onTileError(boolean offlineOrTlsError);
    }

    private final TileRepository tileRepository;
    private final ScaleGestureDetector scaleDetector;
    private final Scroller scroller;
    private final int touchSlop;
    private final int minFlingVelocity;
    private final int maxFlingVelocity;
    private final float tileDisplayScale;

    private GeoPoint center = new GeoPoint(28.0, 35.0);
    private boolean hasPosition = false;
    private int zoom = 4;
    private double qiblaBearingDeg = 0.0;
    private float headingDeg = 0f;
    private boolean hasHeading = false;
    private boolean isAligned = false;
    private double sunAzimuthDeg = 0.0;
    private boolean hasSun = false;
    private boolean streetAlignMode = false;
    private float mapRotationDeg = 0f;

    private MapInteractionListener interactionListener;
    private VelocityTracker velocityTracker;

    private float lastTouchX;
    private float lastTouchY;
    private float downX;
    private float downY;
    private long lastTapTimeMs;
    private float lastTapX;
    private float lastTapY;
    private float lastRotateAngleDeg;
    private boolean dragging;
    private boolean scaling;
    private float scaleAccumulator = 1.0f;

    private final Paint bgPaint = new Paint();
    private final Paint gridPaint = new Paint();
    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint qiblaGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint qiblaLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunDiscPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint northTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();
    private final Path arrowPath = new Path();

    public QiblaMapView(Context context, TileRepository tileRepository) {
        super(context);
        this.tileRepository = tileRepository;
        this.scaleDetector = new ScaleGestureDetector(context, this);
        this.scroller = new Scroller(context);

        ViewConfiguration vc = ViewConfiguration.get(context);
        this.touchSlop = vc.getScaledTouchSlop();
        this.minFlingVelocity = vc.getScaledMinimumFlingVelocity();
        this.maxFlingVelocity = vc.getScaledMaximumFlingVelocity();

        float density = context.getResources().getDisplayMetrics().density;
        this.tileDisplayScale = Math.max(1.0f, Math.min(2.0f, density / 1.4f));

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

        headingPaint.setColor(Color.argb(180, 120, 200, 255));
        headingPaint.setStyle(Paint.Style.STROKE);
        headingPaint.setStrokeWidth(dp(3f));
        headingPaint.setPathEffect(new DashPathEffect(new float[]{dp(10f), dp(8f)}, 0f));

        sunLinePaint.setColor(Color.argb(180, 255, 193, 7));
        sunLinePaint.setStyle(Paint.Style.STROKE);
        sunLinePaint.setStrokeWidth(dp(2.5f));
        sunLinePaint.setPathEffect(new DashPathEffect(new float[]{dp(6f), dp(6f)}, 0f));

        sunDiscPaint.setColor(Color.rgb(255, 213, 79));
        sunDiscPaint.setStyle(Paint.Style.FILL);

        northTextPaint.setColor(Color.argb(200, 255, 110, 110));
        northTextPaint.setTextSize(dp(13f));
        northTextPaint.setFakeBoldText(true);
        northTextPaint.setTextAlign(Paint.Align.CENTER);

        pinFillPaint.setColor(Color.rgb(15, 81, 50));
        pinFillPaint.setStyle(Paint.Style.FILL);

        pinStrokePaint.setColor(Color.rgb(212, 175, 55));
        pinStrokePaint.setStyle(Paint.Style.STROKE);
        pinStrokePaint.setStrokeWidth(dp(3f));

        arrowPaint.setStyle(Paint.Style.FILL);
    }

    public void setMapInteractionListener(MapInteractionListener listener) {
        this.interactionListener = listener;
    }

    public void setCenter(GeoPoint point, boolean hasPosition) {
        if (point == null) return;
        this.center = new GeoPoint(
                TileMath.clampLatitude(point.latitude),
                TileMath.wrapLongitude(point.longitude)
        );
        this.hasPosition = hasPosition;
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

    public void setStreetAlignMode(boolean enabled) {
        this.streetAlignMode = enabled;
        invalidate();
    }

    public void setMapRotationDeg(float rotationDeg) {
        this.mapRotationDeg = ((rotationDeg % 360f) + 360f) % 360f;
        invalidate();
    }

    public float getMapRotationDeg() {
        return mapRotationDeg;
    }

    public void updateOverlays(
            boolean hasPosition,
            double qiblaBearingDeg,
            float headingDeg,
            boolean hasHeading,
            double sunAzimuthDeg,
            boolean hasSun) {
        this.hasPosition = hasPosition;
        this.qiblaBearingDeg = qiblaBearingDeg;
        this.headingDeg = headingDeg;
        this.hasHeading = hasHeading;
        this.sunAzimuthDeg = sunAzimuthDeg;
        this.hasSun = hasSun;
        this.isAligned = hasPosition && hasHeading
                && Math.abs(QiblaCalculator.shortestAngleDelta(headingDeg, qiblaBearingDeg)) <= 5.0;
        invalidate();
    }

    @Override
    public void onTileLoaded() {
        invalidate();
    }

    @Override
    public void onTileError(boolean offlineOrTlsError) {
        if (interactionListener != null) {
            interactionListener.onTileError(offlineOrTlsError);
        }
    }

    @Override
    public boolean onScaleBegin(ScaleGestureDetector detector) {
        scaling = true;
        scaleAccumulator = 1.0f;
        return true;
    }

    @Override
    public boolean onScale(ScaleGestureDetector detector) {
        scaleAccumulator *= detector.getScaleFactor();
        if (scaleAccumulator >= 1.45f) {
            stepZoom(1);
            scaleAccumulator = 1.0f;
        } else if (scaleAccumulator <= 0.68f) {
            stepZoom(-1);
            scaleAccumulator = 1.0f;
        }
        return true;
    }

    @Override
    public void onScaleEnd(ScaleGestureDetector detector) {
        scaling = false;
        scaleAccumulator = 1.0f;
    }

    private void stepZoom(int delta) {
        int next = TileMath.clampZoom(zoom + delta);
        if (next != zoom) {
            zoom = next;
            if (interactionListener != null) {
                interactionListener.onZoomChanged(zoom);
            }
            invalidate();
        }
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            int currX = scroller.getCurrX();
            int currY = scroller.getCurrY();
            double worldX = currX / (double) tileDisplayScale;
            double worldY = currY / (double) tileDisplayScale;
            center = TileMath.worldToGeo(worldX, worldY, zoom);
            hasPosition = true;
            if (interactionListener != null) {
                interactionListener.onCenterChanged(center, true);
                if (scroller.isFinished()) {
                    interactionListener.onCenterDragFinished(center);
                }
            }
            invalidate();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);

        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain();
        }
        velocityTracker.addMovement(event);

        int action = event.getAction() & MotionEvent.ACTION_MASK;
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                if (!scroller.isFinished()) {
                    scroller.abortAnimation();
                }
                downX = event.getX();
                downY = event.getY();
                lastTouchX = downX;
                lastTouchY = downY;
                lastRotateAngleDeg = angleFromCenter(downX, downY);
                dragging = false;
                return true;

            case MotionEvent.ACTION_MOVE:
                if (scaling || event.getPointerCount() > 1) {
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    return true;
                }
                float x = event.getX();
                float y = event.getY();
                if (!dragging) {
                    float totalDx = x - downX;
                    float totalDy = y - downY;
                    if (totalDx * totalDx + totalDy * totalDy > touchSlop * touchSlop) {
                        dragging = true;
                    }
                }
                if (dragging) {
                    if (streetAlignMode) {
                        float currentAngle = angleFromCenter(x, y);
                        float deltaDeg = currentAngle - lastRotateAngleDeg;
                        if (deltaDeg > 180f) deltaDeg -= 360f;
                        if (deltaDeg < -180f) deltaDeg += 360f;
                        mapRotationDeg = ((mapRotationDeg + deltaDeg) % 360f + 360f) % 360f;
                        lastRotateAngleDeg = currentAngle;
                        if (interactionListener != null) {
                            interactionListener.onMapRotationChanged(mapRotationDeg);
                        }
                        invalidate();
                    } else {
                        float dx = x - lastTouchX;
                        float dy = y - lastTouchY;
                        // Rotate screen pan delta into North-up world delta
                        double rad = Math.toRadians(-mapRotationDeg);
                        double rotDx = dx * Math.cos(rad) - dy * Math.sin(rad);
                        double rotDy = dx * Math.sin(rad) + dy * Math.cos(rad);

                        double worldX = TileMath.lonToWorldX(center.longitude, zoom) - rotDx / tileDisplayScale;
                        double worldY = TileMath.latToWorldY(center.latitude, zoom) - rotDy / tileDisplayScale;
                        center = TileMath.worldToGeo(worldX, worldY, zoom);
                        hasPosition = true;
                        if (interactionListener != null) {
                            interactionListener.onCenterChanged(center, true);
                        }
                        invalidate();
                    }
                }
                lastTouchX = x;
                lastTouchY = y;
                return true;

            case MotionEvent.ACTION_UP:
                if (!dragging && !scaling) {
                    long now = System.currentTimeMillis();
                    float tapDx = event.getX() - lastTapX;
                    float tapDy = event.getY() - lastTapY;
                    if (now - lastTapTimeMs < 300L
                            && (tapDx * tapDx + tapDy * tapDy) < (touchSlop * touchSlop * 9)) {
                        stepZoom(1);
                        lastTapTimeMs = 0L;
                    } else {
                        lastTapTimeMs = now;
                        lastTapX = event.getX();
                        lastTapY = event.getY();
                    }
                } else if (dragging && !streetAlignMode && !scaling) {
                    velocityTracker.computeCurrentVelocity(1000, maxFlingVelocity);
                    float vx = velocityTracker.getXVelocity();
                    float vy = velocityTracker.getYVelocity();
                    if (Math.hypot(vx, vy) > minFlingVelocity) {
                        double rad = Math.toRadians(-mapRotationDeg);
                        float rotVx = (float) (vx * Math.cos(rad) - vy * Math.sin(rad));
                        float rotVy = (float) (vx * Math.sin(rad) + vy * Math.cos(rad));
                        int startX = (int) Math.round(TileMath.lonToWorldX(center.longitude, zoom) * tileDisplayScale);
                        int startY = (int) Math.round(TileMath.latToWorldY(center.latitude, zoom) * tileDisplayScale);
                        int maxSpan = (int) Math.round((1 << zoom) * TileMath.TILE_SIZE * tileDisplayScale);
                        scroller.fling(startX, startY, Math.round(-rotVx), Math.round(-rotVy),
                                0, maxSpan, 0, maxSpan);
                        invalidate();
                    } else if (interactionListener != null) {
                        interactionListener.onCenterDragFinished(center);
                    }
                }
                dragging = false;
                recycleVelocityTracker();
                return true;

            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                recycleVelocityTracker();
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void recycleVelocityTracker() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    private float angleFromCenter(float x, float y) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        return (float) Math.toDegrees(Math.atan2(y - cy, x - cx));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        canvas.drawRect(0, 0, width, height, bgPaint);

        float cx = width / 2f;
        float cy = height / 2f;

        // Expand draw bounds when map is rotated so corners stay covered
        int drawSpan = mapRotationDeg == 0f
                ? Math.max(width, height)
                : (int) Math.ceil(Math.hypot(width, height));
        double scaledTileSize = TileMath.TILE_SIZE * tileDisplayScale;

        double centerWorldX = TileMath.lonToWorldX(center.longitude, zoom) * tileDisplayScale;
        double centerWorldY = TileMath.latToWorldY(center.latitude, zoom) * tileDisplayScale;
        double topLeftX = centerWorldX - drawSpan / 2.0;
        double topLeftY = centerWorldY - drawSpan / 2.0;

        int minTileX = (int) Math.floor(topLeftX / scaledTileSize);
        int maxTileX = (int) Math.floor((topLeftX + drawSpan) / scaledTileSize);
        int minTileY = (int) Math.floor(topLeftY / scaledTileSize);
        int maxTileY = (int) Math.floor((topLeftY + drawSpan) / scaledTileSize);
        int maxIndex = (1 << zoom) - 1;

        canvas.save();
        if (mapRotationDeg != 0f) {
            canvas.rotate(mapRotationDeg, cx, cy);
        }

        double offsetX = cx - centerWorldX;
        double offsetY = cy - centerWorldY;

        for (int ty = minTileY; ty <= maxTileY; ty++) {
            if (ty < 0 || ty > maxIndex) continue;
            for (int tx = minTileX; tx <= maxTileX; tx++) {
                int wrappedX = TileMath.wrapTileX(tx, zoom);
                int screenX = (int) Math.round(tx * scaledTileSize + offsetX);
                int screenY = (int) Math.round(ty * scaledTileSize + offsetY);
                int nextX = (int) Math.round((tx + 1) * scaledTileSize + offsetX);
                int nextY = (int) Math.round((ty + 1) * scaledTileSize + offsetY);
                dstRect.set(screenX, screenY, nextX, nextY);

                Bitmap tile = tileRepository.getTileIfCached(zoom, wrappedX, ty, this);
                if (tile != null && !tile.isRecycled()) {
                    srcRect.set(0, 0, tile.getWidth(), tile.getHeight());
                    canvas.drawBitmap(tile, srcRect, dstRect, tilePaint);
                } else if (!drawParentFallback(canvas, zoom, wrappedX, ty, dstRect)) {
                    canvas.drawRect(dstRect, gridPaint);
                    canvas.drawLine(screenX, screenY, nextX, screenY, gridPaint);
                    canvas.drawLine(screenX, screenY, screenX, nextY, gridPaint);
                }
            }
        }

        float rayLength = Math.max(width, height) * 0.42f;

        // North marker when map is rotated
        if (mapRotationDeg != 0f) {
            float nx = cx;
            float ny = cy - rayLength * 0.88f;
            canvas.drawText("N", nx, ny, northTextPaint);
        }

        // Sun direction indicator (daylight outdoor cross-check)
        if (hasPosition && hasSun) {
            double sRad = Math.toRadians(sunAzimuthDeg);
            float sx = cx + (float) (Math.sin(sRad) * rayLength * 0.78f);
            float sy = cy - (float) (Math.cos(sRad) * rayLength * 0.78f);
            canvas.drawLine(cx, cy, sx, sy, sunLinePaint);
            canvas.drawCircle(sx, sy, dp(7f), sunDiscPaint);
        }

        // Qibla ray over the street map
        if (hasPosition) {
            double qRad = Math.toRadians(qiblaBearingDeg);
            float qx = cx + (float) (Math.sin(qRad) * rayLength);
            float qy = cy - (float) (Math.cos(qRad) * rayLength);

            qiblaGlowPaint.setColor(isAligned ? Color.argb(110, 46, 204, 113) : Color.argb(90, 212, 175, 55));
            qiblaLinePaint.setColor(isAligned ? Color.rgb(46, 204, 113) : Color.rgb(212, 175, 55));
            canvas.drawLine(cx, cy, qx, qy, qiblaGlowPaint);
            canvas.drawLine(cx, cy, qx, qy, qiblaLinePaint);
            drawArrowHead(canvas, qx, qy, qiblaBearingDeg,
                    isAligned ? Color.rgb(46, 204, 113) : Color.rgb(212, 175, 55));
        }

        canvas.restore();

        // Phone heading ray is drawn in screen space (unless streetAlignMode is active without compass)
        if (hasPosition && hasHeading && !streetAlignMode) {
            double hRad = Math.toRadians(headingDeg);
            float hx = cx + (float) (Math.sin(hRad) * rayLength * 0.70f);
            float hy = cy - (float) (Math.cos(hRad) * rayLength * 0.70f);
            headingPaint.setColor(isAligned ? Color.argb(230, 46, 204, 113) : Color.argb(180, 120, 200, 255));
            canvas.drawLine(cx, cy, hx, hy, headingPaint);
        }

        // Center pin representing current/manual position
        canvas.drawCircle(cx, cy, dp(10f), pinFillPaint);
        canvas.drawCircle(cx, cy, dp(10f), pinStrokePaint);
    }

    private boolean drawParentFallback(Canvas canvas, int z, int wrappedX, int ty, Rect target) {
        if (z <= TileMath.MIN_ZOOM) return false;
        int pz = z - 1;
        int px = wrappedX >> 1;
        int py = ty >> 1;
        Bitmap parent = tileRepository.getCachedOnly(pz, px, py);
        if (parent == null || parent.isRecycled()) return false;

        int halfW = parent.getWidth() / 2;
        int halfH = parent.getHeight() / 2;
        int sx = (wrappedX & 1) == 0 ? 0 : halfW;
        int sy = (ty & 1) == 0 ? 0 : halfH;
        srcRect.set(sx, sy, sx + halfW, sy + halfH);
        canvas.drawBitmap(parent, srcRect, target, tilePaint);
        return true;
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
