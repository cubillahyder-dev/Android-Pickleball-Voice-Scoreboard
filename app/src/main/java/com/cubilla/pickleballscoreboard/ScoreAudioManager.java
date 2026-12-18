package com.cubilla.pickleballscoreboard;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;

import com.cubilla.pickleballscoreboard.PickleballGame.RallyEvent;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Coordinates low-latency procedural pickleball sound effects (via SoundPool)
 * and crisp referee TextToSpeech announcements with rapid-tap overlap prevention.
 */
public class ScoreAudioManager implements TextToSpeech.OnInitListener {

    private static final int SAMPLE_RATE = 44100;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService audioExecutor = Executors.newSingleThreadExecutor();

    private SoundPool soundPool;
    private int soundPointId;
    private int soundSecondServerId;
    private int soundSideOutId;
    private int soundWinId;
    private volatile boolean soundsLoaded;

    private TextToSpeech textToSpeech;
    private boolean ttsReady;
    private boolean muted;
    private String pendingInitialSpeech;
    private Runnable pendingSpeechRunnable;
    private int utteranceCounter;

    public ScoreAudioManager(Context context, boolean muted, String initialSpeechIfFresh) {
        this.muted = muted;
        this.pendingInitialSpeech = initialSpeechIfFresh;

        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        soundPool = new SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(attrs)
                .build();

        initSoundEffectsAsync(context.getApplicationContext());
        textToSpeech = new TextToSpeech(context.getApplicationContext(), this);
    }

    @Override
    public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS || textToSpeech == null) {
            return;
        }
        int langResult = textToSpeech.setLanguage(Locale.US);
        if (langResult == TextToSpeech.LANG_MISSING_DATA
                || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            textToSpeech.setLanguage(Locale.getDefault());
        }
        textToSpeech.setSpeechRate(1.03f);
        textToSpeech.setPitch(1.0f);
        ttsReady = true;

        if (pendingInitialSpeech != null && !muted) {
            String speech = pendingInitialSpeech;
            pendingInitialSpeech = null;
            speakQueuedFlush(speech);
        } else {
            pendingInitialSpeech = null;
        }
    }

    public void setMuted(boolean muted) {
        this.muted = muted;
        if (muted) {
            cancelPendingSpeech();
            if (textToSpeech != null) {
                textToSpeech.stop();
            }
        }
    }

    public boolean isMuted() {
        return muted;
    }

    public void announceEvent(RallyEvent event, String speechText) {
        pendingInitialSpeech = null;
        if (muted) {
            return;
        }
        cancelPendingSpeech();
        if (textToSpeech != null) {
            textToSpeech.stop();
        }

        playEventSfx(event);

        long delayMs = (event == RallyEvent.GAME_WON) ? 260L : 150L;
        pendingSpeechRunnable = () -> speakQueuedFlush(speechText);
        mainHandler.postDelayed(pendingSpeechRunnable, delayMs);
    }

    public void speakImmediate(String speechText) {
        pendingInitialSpeech = null;
        if (muted) {
            return;
        }
        cancelPendingSpeech();
        speakQueuedFlush(speechText);
    }

    private void speakQueuedFlush(String speechText) {
        if (!ttsReady || textToSpeech == null || muted || speechText == null || speechText.isEmpty()) {
            return;
        }
        String utteranceId = "pb_" + (++utteranceCounter);
        textToSpeech.speak(speechText, TextToSpeech.QUEUE_FLUSH, null, utteranceId);
    }

    private void playEventSfx(RallyEvent event) {
        if (!soundsLoaded || soundPool == null || muted) {
            return;
        }
        if (event == RallyEvent.POINT_SCORED && soundPointId != 0) {
            soundPool.play(soundPointId, 0.75f, 0.75f, 1, 0, 1.0f);
        } else if (event == RallyEvent.SECOND_SERVER && soundSecondServerId != 0) {
            soundPool.play(soundSecondServerId, 0.70f, 0.70f, 1, 0, 1.0f);
        } else if (event == RallyEvent.SIDE_OUT && soundSideOutId != 0) {
            soundPool.play(soundSideOutId, 0.80f, 0.80f, 1, 0, 1.0f);
        } else if (event == RallyEvent.SCORES_SWAPPED && soundSideOutId != 0) {
            soundPool.play(soundSideOutId, 0.72f, 0.72f, 1, 0, 1.15f);
        } else if (event == RallyEvent.GAME_WON && soundWinId != 0) {
            soundPool.play(soundWinId, 0.90f, 0.90f, 2, 0, 1.0f);
        } else if (event == RallyEvent.UNDO && soundSecondServerId != 0) {
            soundPool.play(soundSecondServerId, 0.45f, 0.45f, 1, 0, 0.85f);
        }
    }

    private void cancelPendingSpeech() {
        if (pendingSpeechRunnable != null) {
            mainHandler.removeCallbacks(pendingSpeechRunnable);
            pendingSpeechRunnable = null;
        }
    }

    public void release() {
        cancelPendingSpeech();
        audioExecutor.shutdownNow();
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
            textToSpeech = null;
        }
        if (soundPool != null) {
            soundPool.release();
            soundPool = null;
        }
    }

    private void initSoundEffectsAsync(Context appContext) {
        audioExecutor.execute(() -> {
            try {
                File dir = new File(appContext.getCacheDir(), "pb_sfx");
                if (!dir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                }

                File pointFile = new File(dir, "point.wav");
                File secondFile = new File(dir, "second_server.wav");
                File sideOutFile = new File(dir, "side_out.wav");
                File winFile = new File(dir, "win.wav");

                writeWav(pointFile, buildPointSfx());
                writeWav(secondFile, buildSecondServerSfx());
                writeWav(sideOutFile, buildSideOutSfx());
                writeWav(winFile, buildWinFanfareSfx());

                if (soundPool != null) {
                    soundPointId = soundPool.load(pointFile.getAbsolutePath(), 1);
                    soundSecondServerId = soundPool.load(secondFile.getAbsolutePath(), 1);
                    soundSideOutId = soundPool.load(sideOutFile.getAbsolutePath(), 1);
                    soundWinId = soundPool.load(winFile.getAbsolutePath(), 1);
                    soundsLoaded = true;
                }
            } catch (IOException ignored) {
                // Non-fatal: TTS referee calls still work even if SFX cache write fails.
            }
        });
    }

    private short[] buildPointSfx() {
        int totalSamples = (int) (SAMPLE_RATE * 0.22);
        short[] samples = new short[totalSamples];
        // Crisp paddle pop + rising C5 -> G5 sport chime
        addPaddlePop(samples, 0, 0.045, 760.0, 320.0, 0.55);
        addTone(samples, 0.015, 0.11, 523.25, 0.35);
        addTone(samples, 0.085, 0.135, 783.99, 0.40);
        return samples;
    }

    private short[] buildSecondServerSfx() {
        int totalSamples = (int) (SAMPLE_RATE * 0.16);
        short[] samples = new short[totalSamples];
        addPaddlePop(samples, 0, 0.04, 620.0, 290.0, 0.48);
        addTone(samples, 0.015, 0.06, 659.25, 0.26);
        addTone(samples, 0.085, 0.075, 659.25, 0.28);
        return samples;
    }

    private short[] buildSideOutSfx() {
        int totalSamples = (int) (SAMPLE_RATE * 0.24);
        short[] samples = new short[totalSamples];
        // Two-step changeover cadence G5 -> D5
        addPaddlePop(samples, 0, 0.04, 680.0, 280.0, 0.42);
        addTone(samples, 0.01, 0.11, 783.99, 0.38);
        addTone(samples, 0.11, 0.13, 587.33, 0.42);
        return samples;
    }

    private short[] buildWinFanfareSfx() {
        int totalSamples = (int) (SAMPLE_RATE * 0.56);
        short[] samples = new short[totalSamples];
        // Bright 4-note stadium victory arpeggio: C5 - E5 - G5 - C6
        addTone(samples, 0.00, 0.16, 523.25, 0.34);
        addTone(samples, 0.09, 0.18, 659.25, 0.36);
        addTone(samples, 0.18, 0.20, 783.99, 0.38);
        addTone(samples, 0.27, 0.29, 1046.50, 0.45);
        return samples;
    }

    private void addPaddlePop(short[] out, double startSec, double durSec,
                              double startFreq, double endFreq, double amp) {
        int start = (int) (startSec * SAMPLE_RATE);
        int count = (int) (durSec * SAMPLE_RATE);
        double phase = 0.0;
        for (int i = 0; i < count && (start + i) < out.length; i++) {
            double t = (double) i / count;
            double freq = startFreq + (endFreq - startFreq) * t;
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double env = Math.exp(-8.0 * t);
            double val = Math.sin(phase) * env * amp;
            mixSample(out, start + i, val);
        }
    }

    private void addTone(short[] out, double startSec, double durSec, double freq, double amp) {
        int start = (int) (startSec * SAMPLE_RATE);
        int count = (int) (durSec * SAMPLE_RATE);
        int attackSamples = Math.max(1, (int) (0.008 * SAMPLE_RATE));
        for (int i = 0; i < count && (start + i) < out.length; i++) {
            double t = (double) i / SAMPLE_RATE;
            double progress = (double) i / count;
            double attack = (i < attackSamples) ? ((double) i / attackSamples) : 1.0;
            double decay = Math.exp(-4.2 * progress);
            // Fundamental + subtle second harmonic for warm stadium bell timbre
            double wave = Math.sin(2.0 * Math.PI * freq * t)
                    + 0.20 * Math.sin(4.0 * Math.PI * freq * t);
            mixSample(out, start + i, wave * 0.83 * attack * decay * amp);
        }
    }

    private void mixSample(short[] out, int index, double normalized) {
        int mixed = out[index] + (int) (normalized * 32767.0);
        if (mixed > Short.MAX_VALUE) {
            mixed = Short.MAX_VALUE;
        } else if (mixed < Short.MIN_VALUE) {
            mixed = Short.MIN_VALUE;
        }
        out[index] = (short) mixed;
    }

    private void writeWav(File file, short[] pcm) throws IOException {
        int dataSize = pcm.length * 2;
        int totalSize = 36 + dataSize;
        byte[] header = new byte[44];

        header[0] = 'R'; header[1] = 'I'; header[2] = 'F'; header[3] = 'F';
        writeIntLE(header, 4, totalSize);
        header[8] = 'W'; header[9] = 'A'; header[10] = 'V'; header[11] = 'E';
        header[12] = 'f'; header[13] = 'm'; header[14] = 't'; header[15] = ' ';
        writeIntLE(header, 16, 16); // PCM chunk size
        writeShortLE(header, 20, (short) 1); // PCM format
        writeShortLE(header, 22, (short) 1); // Mono
        writeIntLE(header, 24, SAMPLE_RATE);
        writeIntLE(header, 28, SAMPLE_RATE * 2);
        writeShortLE(header, 32, (short) 2);
        writeShortLE(header, 34, (short) 16);
        header[36] = 'd'; header[37] = 'a'; header[38] = 't'; header[39] = 'a';
        writeIntLE(header, 40, dataSize);

        byte[] pcmBytes = new byte[dataSize];
        for (int i = 0; i < pcm.length; i++) {
            pcmBytes[i * 2] = (byte) (pcm[i] & 0xff);
            pcmBytes[i * 2 + 1] = (byte) ((pcm[i] >> 8) & 0xff);
        }

        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(header);
            fos.write(pcmBytes);
        }
    }

    private void writeIntLE(byte[] buf, int offset, int value) {
        buf[offset] = (byte) (value & 0xff);
        buf[offset + 1] = (byte) ((value >> 8) & 0xff);
        buf[offset + 2] = (byte) ((value >> 16) & 0xff);
        buf[offset + 3] = (byte) ((value >> 24) & 0xff);
    }

    private void writeShortLE(byte[] buf, int offset, short value) {
        buf[offset] = (byte) (value & 0xff);
        buf[offset + 1] = (byte) ((value >> 8) & 0xff);
    }
}
