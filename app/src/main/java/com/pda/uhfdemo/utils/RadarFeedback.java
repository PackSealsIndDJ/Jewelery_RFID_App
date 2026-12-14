package com.pda.uhfdemo.utils;

import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;

import com.pda.uhfdemo.ScanBeep;

public final class RadarFeedback {
    private final Vibrator vibrator;
    private long lastPulseAt;
    private boolean targetFoundAnnounced;

    public RadarFeedback(Context context) {
        vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
    }

    public void reset() {
        lastPulseAt = 0L;
        targetFoundAnnounced = false;
    }

    public void update(int rssi, boolean scanning) {
        if (!scanning) return;
        boolean found = rssi >= -50;
        if (found) {
            if (!targetFoundAnnounced) {
                targetFoundAnnounced = true;
                ScanBeep.play();
                vibrate(90, 220);
            }
            return;
        }

        long interval = Math.round(1200f - clamp((rssi + 80f) / 30f, 0f, 1f) * 900f);
        long now = SystemClock.elapsedRealtime();
        if (now - lastPulseAt < interval) return;
        lastPulseAt = now;
        ScanBeep.play();
        int amplitude = Math.round(80f + clamp((rssi + 80f) / 30f, 0f, 1f) * 175f);
        int duration = Math.round(35f + clamp((rssi + 80f) / 30f, 0f, 1f) * 55f);
        vibrate(duration, amplitude);
    }

    private void vibrate(int durationMillis, int amplitude) {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(durationMillis,
                    Math.min(amplitude, 255)));
        } else {
            vibrator.vibrate(durationMillis);
        }
    }

    private float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
