package com.vezir.kible.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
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
import com.vezir.kible.domain.model.MapLayer;

/**
 * Custom Canvas-based multi-layer slippy map view with:
 * - Separate camera center and geographic pinPoint (supports Lock Pin to Location)
 * - Continuous fractional zoom & over-zoom up to zoom 22
 * - Always-active two-finger twist rotation + Compass Follow mode
 * - Fling inertia & double-tap zoom
 * - 2-level parent-zoom fallback & optional client-side dark filter
 */
public final class QiblaMapView extends View implements
        TileRepository.TileCallback,
        ScaleGestureDetector.OnScaleGestureListener {

    public interface MapInteractionListener {
        void onPinMoved(GeoPoint newPinPoint);
        void onPinMoveFinished(GeoPoint finalPinPoint);
        void onZoomChanged(float newZoom);
        void onUserRotatedMap(float rotationDeg);
        void onTileError(boolean offlineOrTlsError);
        void onMapSingleTapped();
        void onOffscreenPinTapped();
        void onHeadingLabelTapped();
    }

    private final TileRepository tileRepository;
    private final ScaleGestureDetector scaleDetector;
    private final Scroller scroller;
    private final int touchSlop;
    private final int minFlingVelocity;
    private final int maxFlingVelocity;
    private final float tileDisplayScale;

    private MapLayer currentLayer = MapLayer.OSM_STANDARD;
    private GeoPoint center = new GeoPoint(28.0, 35.0);
    private GeoPoint pinPoint = new GeoPoint(28.0, 35.0);
    private boolean hasPosition = false;
    private boolean pinLocked = true;
    private float zoom = 4.0f;
    private double qiblaBearingDeg = 0.0;
    private float headingDeg = 0f;
    private boolean compassEnabled = false;
    private boolean hasHeading = false;
    private boolean isAligned = false;
    private double sunAzimuthDeg = 0.0;
    private boolean hasSun = false;
    private boolean compassFollowMode = false;
    private float mapRotationDeg = 0f;
    private float accuracyMeters = -1f;

    private MapInteractionListener interactionListener;
    private VelocityTracker velocityTracker;

    private float lastTouchX;
    private float lastTouchY;
    private float downX;
    private float downY;
    private long lastTapTimeMs;
    private float lastTapX;
    private float lastTapY;
    private boolean twoFingerRotating;
    private float lastTwoFingerAngleDeg;
    private boolean dragging;
    private boolean scaling;

    private final Paint bgPaint = new Paint();
    private final Paint gridPaint = new Paint();
    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final ColorMatrixColorFilter darkTileFilter = new ColorMatrixColorFilter(new float[]{
            -0.85f, 0f, 0f, 0f, 235f,
            0f, -0.85f, 0f, 0f, 235f,
            0f, 0f, -0.85f, 0f, 235f,
            0f, 0f, 0f, 1f, 0f
    });
    private final Paint qiblaGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint qiblaLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunDiscPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint northTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accuracyFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accuracyStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint kaabaBoxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint kaabaGoldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint offscreenBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint offscreenTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headingLabelBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headingLabelStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headingLabelTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();
    private final RectF headingLabelRect = new RectF();
    private final Path arrowPath = new Path();
    private String headingLabelText = "";
    private boolean headingLabelVisible;
    private boolean offscreenBadgeVisible;
    private float offscreenBadgeX;
    private float offscreenBadgeY;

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
        this.tileDisplayScale = Math.max(1.0f, Math.min(2.2f, density / 1.35f));

        bgPaint.setColor(Color.rgb(16, 26, 22));
        gridPaint.setColor(Color.rgb(28, 44, 37));
        gridPaint.setStrokeWidth(1f);

        qiblaGlowPaint.setColor(Color.argb(95, 212, 175, 55));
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

        northTextPaint.setColor(Color.argb(220, 255, 110, 110));
        northTextPaint.setTextSize(dp(14f));
        northTextPaint.setFakeBoldText(true);
        northTextPaint.setTextAlign(Paint.Align.CENTER);

        pinFillPaint.setColor(Color.rgb(15, 81, 50));
        pinFillPaint.setStyle(Paint.Style.FILL);

        pinStrokePaint.setColor(Color.rgb(212, 175, 55));
        pinStrokePaint.setStyle(Paint.Style.STROKE);
        pinStrokePaint.setStrokeWidth(dp(3f));

        accuracyFillPaint.setColor(Color.argb(38, 76, 175, 80));
        accuracyFillPaint.setStyle(Paint.Style.FILL);

        accuracyStrokePaint.setColor(Color.argb(120, 76, 175, 80));
        accuracyStrokePaint.setStyle(Paint.Style.STROKE);
        accuracyStrokePaint.setStrokeWidth(dp(1.5f));

        kaabaBoxPaint.setColor(Color.rgb(24, 24, 24));
        kaabaBoxPaint.setStyle(Paint.Style.FILL);

        kaabaGoldPaint.setColor(Color.rgb(212, 175, 55));
        kaabaGoldPaint.setStyle(Paint.Style.STROKE);
        kaabaGoldPaint.setStrokeWidth(dp(2f));

        offscreenBgPaint.setColor(Color.argb(230, 15, 81, 50));
        offscreenBgPaint.setStyle(Paint.Style.FILL);

        offscreenTextPaint.setColor(Color.WHITE);
        offscreenTextPaint.setTextSize(dp(11f));
        offscreenTextPaint.setFakeBoldText(true);
        offscreenTextPaint.setTextAlign(Paint.Align.CENTER);

        headingLabelBgPaint.setColor(Color.argb(215, 14, 24, 34));
        headingLabelBgPaint.setStyle(Paint.Style.FILL);

        headingLabelStrokePaint.setColor(Color.argb(200, 120, 200, 255));
        headingLabelStrokePaint.setStyle(Paint.Style.STROKE);
        headingLabelStrokePaint.setStrokeWidth(dp(1.2f));

        headingLabelTextPaint.setColor(Color.rgb(200, 235, 255));
        headingLabelTextPaint.setTextSize(dp(11f));
        headingLabelTextPaint.setFakeBoldText(true);
        headingLabelTextPaint.setTextAlign(Paint.Align.CENTER);

        arrowPaint.setStyle(Paint.Style.FILL);
    }

    public void setHeadingLabelText(String text) {
        this.headingLabelText = text != null ? text : "";
        invalidate();
    }

    public void setMapInteractionListener(MapInteractionListener listener) {
        this.interactionListener = listener;
    }

    public void setMapLayer(MapLayer layer) {
        if (layer == null) return;
        this.currentLayer = layer;
        this.tilePaint.setColorFilter(layer.darkFilter ? darkTileFilter : null);
        invalidate();
    }

    public void setPinLocked(boolean locked) {
        this.pinLocked = locked;
        invalidate();
    }

    public void setCameraAndPin(GeoPoint cameraCenter, GeoPoint pin, boolean hasPosition) {
        if (cameraCenter != null) {
            this.center = new GeoPoint(
                    TileMath.clampLatitude(cameraCenter.latitude),
                    TileMath.wrapLongitude(cameraCenter.longitude));
        }
        if (pin != null) {
            this.pinPoint = new GeoPoint(
                    TileMath.clampLatitude(pin.latitude),
                    TileMath.wrapLongitude(pin.longitude));
        }
        this.hasPosition = hasPosition;
        invalidate();
    }

    public void setPinPoint(GeoPoint pin, boolean hasPosition) {
        if (pin == null) return;
        this.pinPoint = new GeoPoint(
                TileMath.clampLatitude(pin.latitude),
                TileMath.wrapLongitude(pin.longitude));
        this.hasPosition = hasPosition;
        invalidate();
    }

    public void recenterCameraOnPin() {
        if (pinPoint != null) {
            this.center = pinPoint;
            invalidate();
        }
    }

    public void setZoom(float newZoom) {
        this.zoom = TileMath.clampZoom(newZoom);
        invalidate();
    }

    public float getZoom() {
        return zoom;
    }

    public void setCompassFollowMode(boolean enabled) {
        this.compassFollowMode = enabled;
        invalidate();
    }

    public void setMapRotationDeg(float rotationDeg) {
        this.mapRotationDeg = ((rotationDeg % 360f) + 360f) % 360f;
        invalidate();
    }

    public void setAccuracyMeters(float accuracyMeters) {
        this.accuracyMeters = accuracyMeters;
        invalidate();
    }

    public void updateOverlays(
            boolean hasPosition,
            double qiblaBearingDeg,
            boolean compassEnabled,
            float headingDeg,
            boolean hasHeading,
            double sunAzimuthDeg,
            boolean hasSun) {
        this.hasPosition = hasPosition;
        this.qiblaBearingDeg = qiblaBearingDeg;
        this.compassEnabled = compassEnabled;
        this.headingDeg = headingDeg;
        this.hasHeading = hasHeading;
        this.sunAzimuthDeg = sunAzimuthDeg;
        this.hasSun = hasSun;
        this.isAligned = compassEnabled && hasPosition && hasHeading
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
        return true;
    }

    @Override
    public boolean onScale(ScaleGestureDetector detector) {
        float factor = detector.getScaleFactor();
        if (factor > 0.5f && factor < 2.0f) {
            float deltaZoom = (float) (Math.log(factor) / Math.log(2.0));
            zoom = TileMath.clampZoom(zoom + deltaZoom);
            if (interactionListener != null) {
                interactionListener.onZoomChanged(zoom);
            }
            invalidate();
        }
        return true;
    }

    @Override
    public void onScaleEnd(ScaleGestureDetector detector) {
        scaling = false;
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            int currX = scroller.getCurrX();
            int currY = scroller.getCurrY();
            double worldX = currX / (double) tileDisplayScale;
            double worldY = currY / (double) tileDisplayScale;
            center = TileMath.worldToGeo(worldX, worldY, zoom);
            if (!pinLocked) {
                pinPoint = center;
                hasPosition = true;
                if (interactionListener != null) {
                    interactionListener.onPinMoved(pinPoint);
                    if (scroller.isFinished()) {
                        interactionListener.onPinMoveFinished(pinPoint);
                    }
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
                dragging = false;
                twoFingerRotating = false;
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (event.getPointerCount() >= 2) {
                    twoFingerRotating = true;
                    lastTwoFingerAngleDeg = twoFingerAngle(event);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() >= 2) {
                    float currentAngle = twoFingerAngle(event);
                    if (twoFingerRotating) {
                        float delta = currentAngle - lastTwoFingerAngleDeg;
                        if (delta > 180f) delta -= 360f;
                        if (delta < -180f) delta += 360f;
                        if (Math.abs(delta) > 0.25f) {
                            mapRotationDeg = ((mapRotationDeg + delta) % 360f + 360f) % 360f;
                            if (interactionListener != null) {
                                interactionListener.onUserRotatedMap(mapRotationDeg);
                            }
                            invalidate();
                        }
                    }
                    lastTwoFingerAngleDeg = currentAngle;
                    twoFingerRotating = true;
                    return true;
                }

                if (scaling) {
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
                    float dx = x - lastTouchX;
                    float dy = y - lastTouchY;
                    double rad = Math.toRadians(-mapRotationDeg);
                    double rotDx = dx * Math.cos(rad) - dy * Math.sin(rad);
                    double rotDy = dx * Math.sin(rad) + dy * Math.cos(rad);

                    double worldX = TileMath.lonToWorldX(center.longitude, zoom) - rotDx / tileDisplayScale;
                    double worldY = TileMath.latToWorldY(center.latitude, zoom) - rotDy / tileDisplayScale;
                    center = TileMath.worldToGeo(worldX, worldY, zoom);
                    if (!pinLocked) {
                        pinPoint = center;
                        hasPosition = true;
                        if (interactionListener != null) {
                            interactionListener.onPinMoved(pinPoint);
                        }
                    }
                    invalidate();
                }
                lastTouchX = x;
                lastTouchY = y;
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                twoFingerRotating = false;
                if (event.getPointerCount() == 2) {
                    int remainingIndex = event.getActionIndex() == 0 ? 1 : 0;
                    lastTouchX = event.getX(remainingIndex);
                    lastTouchY = event.getY(remainingIndex);
                }
                return true;

            case MotionEvent.ACTION_UP:
                twoFingerRotating = false;
                if (!dragging && !scaling) {
                    long now = System.currentTimeMillis();
                    float tapDx = event.getX() - lastTapX;
                    float tapDy = event.getY() - lastTapY;
                    if (now - lastTapTimeMs < 300L
                            && (tapDx * tapDx + tapDy * tapDy) < (touchSlop * touchSlop * 9)) {
                        zoom = TileMath.clampZoom(zoom + 1.0f);
                        if (interactionListener != null) {
                            interactionListener.onZoomChanged(zoom);
                        }
                        invalidate();
                        lastTapTimeMs = 0L;
                    } else {
                        lastTapTimeMs = now;
                        lastTapX = event.getX();
                        lastTapY = event.getY();
                        if (offscreenBadgeVisible
                                && Math.hypot(lastTapX - offscreenBadgeX, lastTapY - offscreenBadgeY) <= dp(34f)) {
                            if (interactionListener != null) {
                                interactionListener.onOffscreenPinTapped();
                            }
                        } else if (headingLabelVisible
                                && lastTapX >= headingLabelRect.left - dp(10f)
                                && lastTapX <= headingLabelRect.right + dp(10f)
                                && lastTapY >= headingLabelRect.top - dp(10f)
                                && lastTapY <= headingLabelRect.bottom + dp(10f)) {
                            if (interactionListener != null) {
                                interactionListener.onHeadingLabelTapped();
                            }
                        } else if (interactionListener != null) {
                            interactionListener.onMapSingleTapped();
                        }
                    }
                } else if (dragging && !scaling) {
                    velocityTracker.computeCurrentVelocity(1000, maxFlingVelocity);
                    float vx = velocityTracker.getXVelocity();
                    float vy = velocityTracker.getYVelocity();
                    if (Math.hypot(vx, vy) > minFlingVelocity) {
                        double rad = Math.toRadians(-mapRotationDeg);
                        float rotVx = (float) (vx * Math.cos(rad) - vy * Math.sin(rad));
                        float rotVy = (float) (vx * Math.sin(rad) + vy * Math.cos(rad));
                        int startX = (int) Math.round(TileMath.lonToWorldX(center.longitude, zoom) * tileDisplayScale);
                        int startY = (int) Math.round(TileMath.latToWorldY(center.latitude, zoom) * tileDisplayScale);
                        int maxSpan = (int) Math.round(Math.pow(2.0, zoom) * TileMath.TILE_SIZE * tileDisplayScale);
                        scroller.fling(startX, startY, Math.round(-rotVx), Math.round(-rotVy),
                                0, maxSpan, 0, maxSpan);
                        invalidate();
                    } else if (!pinLocked && interactionListener != null) {
                        interactionListener.onPinMoveFinished(pinPoint);
                    }
                }
                dragging = false;
                recycleVelocityTracker();
                return true;

            case MotionEvent.ACTION_CANCEL:
                twoFingerRotating = false;
                dragging = false;
                recycleVelocityTracker();
                return true;
        }
        return super.onTouchEvent(event);
    }

    private static float twoFingerAngle(MotionEvent event) {
        double dx = event.getX(1) - event.getX(0);
        double dy = event.getY(1) - event.getY(0);
        return (float) Math.toDegrees(Math.atan2(dy, dx));
    }

    private void recycleVelocityTracker() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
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

        int tileZoom = Math.min(currentLayer.maxNativeZoom, Math.max(TileMath.MIN_ZOOM, (int) Math.floor(zoom)));
        double overZoomScale = Math.pow(2.0, zoom - tileZoom);
        double scaledTileSize = TileMath.TILE_SIZE * tileDisplayScale * overZoomScale;

        int drawSpan = mapRotationDeg == 0f
                ? Math.max(width, height)
                : (int) Math.ceil(Math.hypot(width, height));

        double centerWorldX = TileMath.lonToWorldX(center.longitude, zoom) * tileDisplayScale;
        double centerWorldY = TileMath.latToWorldY(center.latitude, zoom) * tileDisplayScale;
        double topLeftX = centerWorldX - drawSpan / 2.0;
        double topLeftY = centerWorldY - drawSpan / 2.0;

        int minTileX = (int) Math.floor(topLeftX / scaledTileSize);
        int maxTileX = (int) Math.floor((topLeftX + drawSpan) / scaledTileSize);
        int minTileY = (int) Math.floor(topLeftY / scaledTileSize);
        int maxTileY = (int) Math.floor((topLeftY + drawSpan) / scaledTileSize);
        int maxIndex = (1 << tileZoom) - 1;

        canvas.save();
        if (mapRotationDeg != 0f) {
            canvas.rotate(mapRotationDeg, cx, cy);
        }

        double offsetX = cx - centerWorldX;
        double offsetY = cy - centerWorldY;

        for (int ty = minTileY; ty <= maxTileY; ty++) {
            if (ty < 0 || ty > maxIndex) continue;
            for (int tx = minTileX; tx <= maxTileX; tx++) {
                int wrappedX = TileMath.wrapTileX(tx, tileZoom);
                int screenX = (int) Math.round(tx * scaledTileSize + offsetX);
                int screenY = (int) Math.round(ty * scaledTileSize + offsetY);
                int nextX = (int) Math.round((tx + 1) * scaledTileSize + offsetX);
                int nextY = (int) Math.round((ty + 1) * scaledTileSize + offsetY);
                dstRect.set(screenX, screenY, nextX, nextY);

                Bitmap tile = tileRepository.getTileIfCached(currentLayer, tileZoom, wrappedX, ty, this);
                if (tile != null && !tile.isRecycled()) {
                    srcRect.set(0, 0, tile.getWidth(), tile.getHeight());
                    canvas.drawBitmap(tile, srcRect, dstRect, tilePaint);
                } else if (!drawParentFallback(canvas, currentLayer, tileZoom, wrappedX, ty, dstRect, 1)
                        && !drawParentFallback(canvas, currentLayer, tileZoom, wrappedX, ty, dstRect, 2)) {
                    canvas.drawRect(dstRect, gridPaint);
                    canvas.drawLine(screenX, screenY, nextX, screenY, gridPaint);
                    canvas.drawLine(screenX, screenY, screenX, nextY, gridPaint);
                }
            }
        }

        if (mapRotationDeg != 0f) {
            float nx = cx;
            float ny = cy - Math.min(width, height) * 0.38f;
            canvas.drawText("N", nx, ny, northTextPaint);
        }

        float pinX = (float) (TileMath.lonToWorldX(pinPoint.longitude, zoom) * tileDisplayScale + offsetX);
        float pinY = (float) (TileMath.latToWorldY(pinPoint.latitude, zoom) * tileDisplayScale + offsetY);
        float edgeSpan = (float) Math.hypot(width, height) * 0.65f;

        if (hasPosition && accuracyMeters > 0f) {
            double metersPerPixel = (156543.03392 * Math.cos(Math.toRadians(pinPoint.latitude)))
                    / (Math.pow(2.0, zoom) * tileDisplayScale);
            float radiusPx = (float) (accuracyMeters / Math.max(0.01, metersPerPixel));
            if (radiusPx > dp(12f) && radiusPx < Math.max(width, height) * 0.45f) {
                canvas.drawCircle(pinX, pinY, radiusPx, accuracyFillPaint);
                canvas.drawCircle(pinX, pinY, radiusPx, accuracyStrokePaint);
            }
        }

        if (hasPosition && hasSun) {
            double sRad = Math.toRadians(sunAzimuthDeg);
            float sunDist = Math.min(width, height) * 0.34f;
            float sx = pinX + (float) (Math.sin(sRad) * sunDist);
            float sy = pinY - (float) (Math.cos(sRad) * sunDist);
            canvas.drawLine(pinX, pinY, sx, sy, sunLinePaint);
            canvas.drawCircle(sx, sy, dp(7f), sunDiscPaint);
        }

        if (hasPosition) {
            float kaabaX = (float) (TileMath.lonToWorldX(QiblaCalculator.KAABA.longitude, zoom) * tileDisplayScale + offsetX);
            float kaabaY = (float) (TileMath.latToWorldY(QiblaCalculator.KAABA.latitude, zoom) * tileDisplayScale + offsetY);
            double distToKaabaPx = Math.hypot(kaabaX - pinX, kaabaY - pinY);

            double qRad = Math.toRadians(qiblaBearingDeg);
            float endX;
            float endY;
            float iconX;
            float iconY;
            float kaabaIconX;
            float kaabaIconY;

            if (distToKaabaPx <= edgeSpan) {
                endX = kaabaX;
                endY = kaabaY;
                iconX = kaabaX;
                iconY = kaabaY;
                kaabaIconX = kaabaX;
                kaabaIconY = kaabaY;
            } else {
                endX = pinX + (float) (Math.sin(qRad) * edgeSpan);
                endY = pinY - (float) (Math.cos(qRad) * edgeSpan);
                float iconDist = Math.min(width, height) * 0.36f;
                iconX = pinX + (float) (Math.sin(qRad) * iconDist);
                iconY = pinY - (float) (Math.cos(qRad) * iconDist);
                float kaabaDist = Math.max(dp(26f), iconDist - dp(22f));
                kaabaIconX = pinX + (float) (Math.sin(qRad) * kaabaDist);
                kaabaIconY = pinY - (float) (Math.cos(qRad) * kaabaDist);
            }

            int rayColor = isAligned ? Color.rgb(46, 204, 113) : Color.rgb(212, 175, 55);
            qiblaGlowPaint.setColor(isAligned ? Color.argb(115, 46, 204, 113) : Color.argb(95, 212, 175, 55));
            qiblaLinePaint.setColor(rayColor);

            canvas.drawLine(pinX, pinY, endX, endY, qiblaGlowPaint);
            canvas.drawLine(pinX, pinY, endX, endY, qiblaLinePaint);
            drawArrowHead(canvas, iconX, iconY, qiblaBearingDeg, rayColor);
            drawKaabaIcon(canvas, kaabaIconX, kaabaIconY);
        }

        if (hasPosition) {
            canvas.drawCircle(pinX, pinY, dp(10f), pinFillPaint);
            canvas.drawCircle(pinX, pinY, dp(10f), pinStrokePaint);
        }

        canvas.restore();

        // Phone heading ray in screen space (only when compass is enabled and not in Compass Follow)
        double rotRad = Math.toRadians(mapRotationDeg);
        float dxPin = pinX - cx;
        float dyPin = pinY - cy;
        float screenPinX = cx + (float) (dxPin * Math.cos(rotRad) - dyPin * Math.sin(rotRad));
        float screenPinY = cy + (float) (dxPin * Math.sin(rotRad) + dyPin * Math.cos(rotRad));

        if (compassEnabled && hasPosition && hasHeading && !compassFollowMode) {
            double hRad = Math.toRadians(headingDeg + mapRotationDeg);
            float hLen = Math.min(width, height) * 0.32f;
            float hx = screenPinX + (float) (Math.sin(hRad) * hLen);
            float hy = screenPinY - (float) (Math.cos(hRad) * hLen);
            headingPaint.setColor(isAligned ? Color.argb(230, 46, 204, 113) : Color.argb(180, 120, 200, 255));
            canvas.drawLine(screenPinX, screenPinY, hx, hy, headingPaint);

            if (headingLabelText.length() > 0) {
                float textW = headingLabelTextPaint.measureText(headingLabelText);
                float halfW = textW / 2f + dp(8f);
                float halfH = dp(12f);
                float lx = Math.max(halfW + dp(8f), Math.min(width - halfW - dp(8f), hx));
                float ly = Math.max(halfH + dp(40f), Math.min(height - halfH - dp(84f), hy));
                headingLabelRect.set(lx - halfW, ly - halfH, lx + halfW, ly + halfH);
                headingLabelStrokePaint.setColor(isAligned
                        ? Color.argb(220, 46, 204, 113)
                        : Color.argb(200, 120, 200, 255));
                canvas.drawRoundRect(headingLabelRect, dp(10f), dp(10f), headingLabelBgPaint);
                canvas.drawRoundRect(headingLabelRect, dp(10f), dp(10f), headingLabelStrokePaint);
                canvas.drawText(headingLabelText, lx, ly + dp(4f), headingLabelTextPaint);
                headingLabelVisible = true;
            } else {
                headingLabelVisible = false;
            }
        } else {
            headingLabelVisible = false;
        }

        // Off-screen pin edge arrow + distance badge
        float margin = dp(24f);
        if (hasPosition && (screenPinX < margin || screenPinX > width - margin
                || screenPinY < margin || screenPinY > height - margin)) {
            offscreenBadgeVisible = true;
            double angleToPin = Math.atan2(screenPinX - cx, -(screenPinY - cy));
            float badgeDist = Math.min(width, height) * 0.36f;
            offscreenBadgeX = Math.max(dp(40f), Math.min(width - dp(40f),
                    cx + (float) (Math.sin(angleToPin) * badgeDist)));
            offscreenBadgeY = Math.max(dp(44f), Math.min(height - dp(84f),
                    cy - (float) (Math.cos(angleToPin) * badgeDist)));

            canvas.drawCircle(offscreenBadgeX, offscreenBadgeY, dp(22f), offscreenBgPaint);
            canvas.drawCircle(offscreenBadgeX, offscreenBadgeY, dp(22f), kaabaGoldPaint);
            drawArrowHead(canvas,
                    offscreenBadgeX + (float) (Math.sin(angleToPin) * dp(12f)),
                    offscreenBadgeY - (float) (Math.cos(angleToPin) * dp(12f)),
                    Math.toDegrees(angleToPin),
                    Color.rgb(212, 175, 55));
            double distM = QiblaCalculator.haversineMeters(center, pinPoint);
            String distStr = distM < 1000.0
                    ? Math.round(distM) + " m"
                    : String.format(java.util.Locale.US, "%.1f km", distM / 1000.0);
            canvas.drawText(distStr, offscreenBadgeX, offscreenBadgeY + dp(4f), offscreenTextPaint);
        } else {
            offscreenBadgeVisible = false;
        }
    }

    private boolean drawParentFallback(Canvas canvas, MapLayer layer, int z, int wrappedX, int ty, Rect target, int levelsUp) {
        int pz = z - levelsUp;
        if (pz < TileMath.MIN_ZOOM) return false;
        int px = wrappedX >> levelsUp;
        int py = ty >> levelsUp;
        Bitmap parent = tileRepository.getCachedOnly(layer, pz, px, py);
        if (parent == null || parent.isRecycled()) return false;

        int divisor = 1 << levelsUp;
        int subW = parent.getWidth() / divisor;
        int subH = parent.getHeight() / divisor;
        int mask = divisor - 1;
        int sx = (wrappedX & mask) * subW;
        int sy = (ty & mask) * subH;
        srcRect.set(sx, sy, sx + subW, sy + subH);
        canvas.drawBitmap(parent, srcRect, target, tilePaint);
        return true;
    }

    private void drawKaabaIcon(Canvas canvas, float x, float y) {
        float half = dp(9f);
        canvas.drawRect(x - half, y - half, x + half, y + half, kaabaBoxPaint);
        canvas.drawRect(x - half, y - half, x + half, y + half, kaabaGoldPaint);
        float bandY = y - half * 0.35f;
        canvas.drawLine(x - half, bandY, x + half, bandY, kaabaGoldPaint);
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
