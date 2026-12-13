package com.vezir.kible.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * API 8-safe Canvas/Path vector drawables for toolbar buttons (no Unicode emoji dependency).
 */
public final class ToolIcons {

    public static final int MENU = 0;
    public static final int RECENTER = 1;
    public static final int LOCK = 2;
    public static final int UNLOCK = 3;
    public static final int FOLLOW = 4;
    public static final int LAYER = 5;
    public static final int COMPASS = 6;
    public static final int NORTH = 7;
    public static final int SETTINGS = 8;
    public static final int ZOOM_IN = 9;
    public static final int ZOOM_OUT = 10;
    public static final int ARROW_EXPAND = 11;
    public static final int ARROW_COLLAPSE = 12;
    public static final int CHEVRON_UP = 13;
    public static final int CHEVRON_DOWN = 14;

    private ToolIcons() {
    }

    public static Drawable create(int kind, int sizePx, int color) {
        return new VectorIconDrawable(kind, sizePx, color);
    }

    private static final class VectorIconDrawable extends Drawable {
        private final int kind;
        private final int sizePx;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        VectorIconDrawable(int kind, int sizePx, int color) {
            this.kind = kind;
            this.sizePx = sizePx;
            this.paint.setColor(color);
            this.paint.setStyle(Paint.Style.STROKE);
            this.paint.setStrokeCap(Paint.Cap.ROUND);
            this.paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public int getIntrinsicWidth() {
            return sizePx;
        }

        @Override
        public int getIntrinsicHeight() {
            return sizePx;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float s = Math.min(b.width(), b.height());
            if (s <= 0f) s = sizePx;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float r = s * 0.36f;
            paint.setStrokeWidth(Math.max(2f, s * 0.10f));
            paint.setStyle(Paint.Style.STROKE);

            if (kind == MENU) {
                canvas.drawLine(cx - r, cy - r * 0.55f, cx + r, cy - r * 0.55f, paint);
                canvas.drawLine(cx - r, cy, cx + r, cy, paint);
                canvas.drawLine(cx - r, cy + r * 0.55f, cx + r, cy + r * 0.55f, paint);
            } else if (kind == RECENTER) {
                canvas.drawCircle(cx, cy, r * 0.65f, paint);
                canvas.drawLine(cx, cy - r, cx, cy - r * 0.4f, paint);
                canvas.drawLine(cx, cy + r * 0.4f, cx, cy + r, paint);
                canvas.drawLine(cx - r, cy, cx - r * 0.4f, cy, paint);
                canvas.drawLine(cx + r * 0.4f, cy, cx + r, cy, paint);
            } else if (kind == LOCK || kind == UNLOCK) {
                float bw = r * 0.85f;
                float bh = r * 0.70f;
                canvas.drawRect(cx - bw, cy - bh * 0.1f, cx + bw, cy + bh, paint);
                float shackleOffset = (kind == UNLOCK) ? -r * 0.35f : 0f;
                path.reset();
                path.moveTo(cx - bw * 0.55f + shackleOffset, cy - bh * 0.1f);
                path.lineTo(cx - bw * 0.55f + shackleOffset, cy - r * 0.65f);
                path.lineTo(cx + bw * 0.55f + shackleOffset, cy - r * 0.65f);
                path.lineTo(cx + bw * 0.55f + shackleOffset, cy - bh * 0.1f);
                canvas.drawPath(path, paint);
            } else if (kind == FOLLOW) {
                canvas.drawCircle(cx, cy, r * 0.85f, paint);
                path.reset();
                path.moveTo(cx, cy - r * 0.55f);
                path.lineTo(cx + r * 0.35f, cy + r * 0.35f);
                path.lineTo(cx, cy + r * 0.12f);
                path.lineTo(cx - r * 0.35f, cy + r * 0.35f);
                path.close();
                paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(path, paint);
            } else if (kind == LAYER) {
                path.reset();
                path.moveTo(cx, cy - r * 0.75f);
                path.lineTo(cx + r, cy - r * 0.25f);
                path.lineTo(cx, cy + r * 0.25f);
                path.lineTo(cx - r, cy - r * 0.25f);
                path.close();
                canvas.drawPath(path, paint);
                canvas.drawLine(cx - r * 0.8f, cy + r * 0.35f, cx, cy + r * 0.75f, paint);
                canvas.drawLine(cx, cy + r * 0.75f, cx + r * 0.8f, cy + r * 0.35f, paint);
            } else if (kind == COMPASS) {
                canvas.drawCircle(cx, cy, r * 0.9f, paint);
                path.reset();
                path.moveTo(cx, cy - r * 0.6f);
                path.lineTo(cx + r * 0.28f, cy);
                path.lineTo(cx, cy + r * 0.6f);
                path.lineTo(cx - r * 0.28f, cy);
                path.close();
                canvas.drawPath(path, paint);
            } else if (kind == NORTH) {
                path.reset();
                path.moveTo(cx, cy - r * 0.85f);
                path.lineTo(cx + r * 0.65f, cy + r * 0.35f);
                path.lineTo(cx, cy);
                path.lineTo(cx - r * 0.65f, cy + r * 0.35f);
                path.close();
                paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(path, paint);
            } else if (kind == SETTINGS) {
                canvas.drawCircle(cx, cy, r * 0.48f, paint);
                for (int i = 0; i < 6; i++) {
                    double a = Math.toRadians(i * 60.0);
                    canvas.drawLine(
                            cx + (float) (Math.cos(a) * r * 0.55f),
                            cy + (float) (Math.sin(a) * r * 0.55f),
                            cx + (float) (Math.cos(a) * r * 0.95f),
                            cy + (float) (Math.sin(a) * r * 0.95f),
                            paint);
                }
            } else if (kind == ZOOM_IN) {
                canvas.drawLine(cx - r * 0.7f, cy, cx + r * 0.7f, cy, paint);
                canvas.drawLine(cx, cy - r * 0.7f, cx, cy + r * 0.7f, paint);
            } else if (kind == ZOOM_OUT) {
                canvas.drawLine(cx - r * 0.7f, cy, cx + r * 0.7f, cy, paint);
            } else if (kind == ARROW_EXPAND) {
                // Diagonal arrow pointing top-left + corner bracket
                float d = r * 0.65f;
                canvas.drawLine(cx + d, cy + d, cx - d, cy - d, paint);
                canvas.drawLine(cx - d, cy - d, cx - d * 0.1f, cy - d, paint);
                canvas.drawLine(cx - d, cy - d, cx - d, cy - d * 0.1f, paint);
            } else if (kind == ARROW_COLLAPSE) {
                // Diagonal arrow pointing bottom-right (corner collapse/dock cue)
                float d = r * 0.65f;
                canvas.drawLine(cx - d, cy - d, cx + d, cy + d, paint);
                canvas.drawLine(cx + d, cy + d, cx + d * 0.1f, cy + d, paint);
                canvas.drawLine(cx + d, cy + d, cx + d, cy + d * 0.1f, paint);
            } else if (kind == CHEVRON_UP) {
                path.reset();
                path.moveTo(cx - r * 0.7f, cy + r * 0.25f);
                path.lineTo(cx, cy - r * 0.45f);
                path.lineTo(cx + r * 0.7f, cy + r * 0.25f);
                canvas.drawPath(path, paint);
            } else if (kind == CHEVRON_DOWN) {
                path.reset();
                path.moveTo(cx - r * 0.7f, cy - r * 0.25f);
                path.lineTo(cx, cy + r * 0.45f);
                path.lineTo(cx + r * 0.7f, cy - r * 0.25f);
                canvas.drawPath(path, paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            paint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
