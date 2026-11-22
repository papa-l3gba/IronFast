package com.ludwig.pushup;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Loud "rest is over" chime: two rising bell runs on the alarm volume, plus a strong buzz. */
final class Chime {
    private static final int SR = 44100;
    private static final double LEN = 2.3;
    private static short[] pcm;

    private static synchronized short[] sound() {
        if (pcm != null) return pcm;
        int n = (int) (SR * LEN);
        double[] buf = new double[n];
        double[] freq = {1046.5, 1318.5, 1568.0, 2093.0};
        for (int run = 0; run < 2; run++) {
            for (int k = 0; k < freq.length; k++) {
                int start = (int) (SR * (run * 0.9 + k * 0.15));
                double f = freq[k];
                for (int i = start; i < n; i++) {
                    double t = (i - start) / (double) SR;
                    double env = Math.exp(-t * 4.5) * Math.min(1, t * 400); // quick attack, bell-like decay
                    buf[i] += env * (Math.sin(2 * Math.PI * f * t) + 0.35 * Math.sin(2 * Math.PI * 2 * f * t)
                            + 0.12 * Math.sin(2 * Math.PI * 3 * f * t));
                }
            }
        }
        double peak = 0;
        for (double v : buf) peak = Math.max(peak, Math.abs(v));
        short[] out = new short[n];
        for (int i = 0; i < n; i++) out[i] = (short) (buf[i] / peak * 0.97 * Short.MAX_VALUE);
        pcm = out;
        return pcm;
    }

    static void play(final Context c) {
        try {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            long[] t = {0, 400, 150, 400, 150, 700};
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(t, new int[]{0, 255, 0, 255, 0, 255}, -1));
            else v.vibrate(t, -1);
        } catch (Exception ignored) { }
        new Thread(new Runnable() {
            public void run() {
                AudioTrack at = null;
                try {
                    short[] s = sound();
                    at = new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ALARM)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(SR).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                            .setBufferSizeInBytes(s.length * 2)
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .build();
                    at.write(s, 0, s.length);
                    at.play();
                    Thread.sleep((long) (LEN * 1000) + 200);
                } catch (Exception ignored) {
                } finally {
                    if (at != null) try { at.release(); } catch (Exception ignored) { }
                }
            }
        }).start();
    }
}
