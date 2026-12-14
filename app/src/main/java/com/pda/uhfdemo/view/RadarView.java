package com.pda.uhfdemo.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.pda.uhfdemo.R;

public class RadarView extends View {
    private static final int FRAME_DELAY_MS = 32;
    private static final long SWEEP_DURATION_MS = 3600L;
    private static final int[] ZONE_LABELS = {
            R.string.radar_zone_very_far,
            R.string.radar_zone_far,
            R.string.radar_zone_medium,
            R.string.radar_zone_near,
            R.string.radar_zone_very_near
    };
    private static final int[] ZONE_COLORS = {
            Color.rgb(229, 57, 53),
            Color.rgb(251, 140, 0),
            Color.rgb(253, 216, 53),
            Color.rgb(156, 204, 101),
            Color.rgb(67, 160, 71)
    };
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix sweepRotation = new Matrix();
    private int rssi;
    private int previousRssi;
    private boolean hasReading;
    private boolean hasPreviousReading;
    private boolean scanning;
    private int sweepShaderColor;
    private SweepGradient sweepShader;
    private float sweepCenterX = -1f;
    private float sweepCenterY = -1f;
    private float filteredRssi;
    private float markerRadius = 0.9f;

    public RadarView(Context context) {
        super(context);
        init();
    }

    public RadarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public RadarView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setContentDescription(getContext().getString(R.string.radar_accessibility));
    }

    public void reset() {
        hasReading = false;
        hasPreviousReading = false;
        invalidate();
    }

    public void setScanning(boolean scanning) {
        this.scanning = scanning;
        invalidate();
    }

    public void setRssi(int value) {
        if (!hasReading) {
            filteredRssi = value;
        } else {
            previousRssi = rssi;
            hasPreviousReading = true;
            filteredRssi += (value - filteredRssi) * 0.28f;
        }
        rssi = Math.round(filteredRssi);
        hasReading = true;
        markerRadius = 0.88f - proximityProgress() * 0.68f;
        invalidate();
    }

    public String getDistanceLabel() {
        if (!hasReading || rssi >= 0) {
            return getContext().getString(R.string.radar_distance_unknown);
        }
        double meters = Math.pow(10d, (-50d - rssi) / 20d);
        meters = Math.max(0.1d, Math.min(30d, meters));
        if (meters >= 10d) {
            return getContext().getString(R.string.radar_distance_meters_rounded, meters);
        }
        return getContext().getString(R.string.radar_distance_meters, meters);
    }

    public String getZoneLabel() {
        if (!hasReading) {
            return getContext().getString(R.string.radar_waiting);
        }
        int zone = proximityZone();
        return getContext().getString(ZONE_LABELS[zone]);
    }

    public int getProgressPercent() {
        return Math.round(proximityProgress() * 100f);
    }

    public int getCurrentRssi() {
        return rssi;
    }

    public String getSignalLabel() {
        return hasReading
                ? getContext().getString(R.string.radar_signal_strength, rssi)
                : getContext().getString(R.string.radar_signal_unknown);
    }

    public boolean isTargetFound() {
        return hasReading && rssi >= -50;
    }

    public String getTrendLabel() {
        if (!hasReading) {
            return getContext().getString(R.string.radar_waiting);
        }
        if (!hasPreviousReading || Math.abs(rssi - previousRssi) < 2) {
            return getContext().getString(R.string.radar_steady);
        }
        return getContext().getString(rssi > previousRssi
                ? R.string.radar_closer : R.string.radar_farther);
    }

    private float proximityProgress() {
        return clamp((rssi + 80f) / 30f, 0f, 1f);
    }

    private int proximityZone() {
        if (rssi < -75) return 0;
        if (rssi < -68) return 1;
        if (rssi < -60) return 2;
        if (rssi < -50) return 3;
        return 4;
    }

    private int zoneColor() {
        return ZONE_COLORS[hasReading ? proximityZone() : 4];
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = Math.max(0f, Math.min(getWidth(), getHeight()) * 0.45f);
        if (radius == 0f) return;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(13, 30, 37));
        canvas.drawCircle(cx, cy, radius, paint);

        if (scanning) {
            float angle = (SystemClock.uptimeMillis() % SWEEP_DURATION_MS)
                    * 360f / SWEEP_DURATION_MS;
            int color = zoneColor();
            if (sweepShader == null || color != sweepShaderColor
                    || cx != sweepCenterX || cy != sweepCenterY) {
                sweepShaderColor = color;
                sweepCenterX = cx;
                sweepCenterY = cy;
                sweepShader = new SweepGradient(cx, cy,
                        new int[]{Color.TRANSPARENT, Color.TRANSPARENT,
                                withAlpha(color, 100), Color.TRANSPARENT},
                        new float[]{0f, 0.68f, 0.94f, 1f});
            }
            sweepRotation.setRotate(angle, cx, cy);
            sweepShader.setLocalMatrix(sweepRotation);
            paint.setShader(sweepShader);
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setShader(null);
        }

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setColor(withAlpha(zoneColor(), 150));
        for (int ring = 1; ring <= 3; ring++) {
            canvas.drawCircle(cx, cy, radius * ring / 3f, paint);
        }
        paint.setStrokeWidth(1f);
        paint.setColor(withAlpha(zoneColor(), 85));
        canvas.drawLine(cx - radius, cy, cx + radius, cy, paint);
        canvas.drawLine(cx, cy - radius, cx, cy + radius, paint);

        if (scanning) {
            float elapsed = (SystemClock.uptimeMillis() % 1800L) / 1800f;
            for (int ring = 0; ring < 3; ring++) {
                float phase = (elapsed + ring / 3f) % 1f;
                paint.setColor(withAlpha(zoneColor(), Math.round((1f - phase) * 80f)));
                canvas.drawCircle(cx, cy, radius * phase, paint);
            }
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(zoneColor());
        canvas.drawCircle(cx, cy, 5f, paint);
        if (hasReading) {
            float pulsePhase = (SystemClock.uptimeMillis()
                    % (1400L - getProgressPercent() * 10L))
                    / (float) (1400L - getProgressPercent() * 10L);
            float markerY = cy - radius * markerRadius;
            float markerSize = 9f + pulsePhase * 5f;
            paint.setColor(withAlpha(zoneColor(), Math.round((1f - pulsePhase) * 120f)));
            canvas.drawCircle(cx, markerY, markerSize * 1.8f, paint);
            paint.setColor(zoneColor());
            canvas.drawCircle(cx, markerY, markerSize, paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx, markerY, 3.5f, paint);
        }

        if (isAttachedToWindow() && (scanning || hasReading)) {
            postInvalidateDelayed(FRAME_DELAY_MS);
        }
    }

    private int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
