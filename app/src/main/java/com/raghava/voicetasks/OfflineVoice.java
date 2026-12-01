package com.raghava.voicetasks;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;

import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;

/**
 * On-device speech recognition with sherpa-onnx. Records from the microphone,
 * stops by itself after a pause, then turns the audio into text. Nothing leaves the phone.
 */
public class OfflineVoice {

    public interface Listener {
        void onListening();
        void onLevel(float level);          // 0..1, for the mic button
        void onProcessing();
        void onResult(String text);         // may be empty
        void onError(String message);
    }

    private static final int RATE = 16000;
    private static final float START_RMS = 0.02f;   // speech has started
    private static final float SILENCE_RMS = 0.012f;
    private static final int SILENCE_MS = 1600;     // stop after this much quiet
    private static final int NO_SPEECH_MS = 7000;   // give up if nothing is said
    private static final int MAX_MS = 30000;

    private final Context app;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private OfflineRecognizer recognizer;
    private String loadedLang = null;
    private volatile boolean recording = false;
    private volatile boolean stopRequested = false;

    public OfflineVoice(Context c) {
        app = c.getApplicationContext();
    }

    public boolean isRecording() { return recording; }

    /** Ask an ongoing recording to finish now and transcribe what was said. */
    public void stop() { stopRequested = true; }

    @SuppressLint("MissingPermission") // caller checks RECORD_AUDIO
    public void listen(final String lang, final Listener l) {
        if (recording) return;
        recording = true;
        stopRequested = false;
        new Thread(() -> {
            AudioRecord rec = null;
            try {
                int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT);
                rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                        Math.max(min, RATE));
                if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
                    throw new Exception("Microphone is busy or not available");
                }
                rec.startRecording();
                ui.post(l::onListening);

                short[] chunk = new short[RATE / 10]; // 100 ms
                float[] audio = new float[RATE * 32];
                int len = 0, msTotal = 0, msQuiet = 0;
                boolean heard = false;
                while (!stopRequested && msTotal < MAX_MS) {
                    int n = rec.read(chunk, 0, chunk.length);
                    if (n <= 0) continue;
                    double sum = 0;
                    for (int i = 0; i < n; i++) {
                        float f = chunk[i] / 32768f;
                        if (len < audio.length) audio[len++] = f;
                        sum += f * f;
                    }
                    float rms = (float) Math.sqrt(sum / n);
                    final float level = Math.min(1f, rms * 12f);
                    ui.post(() -> l.onLevel(level));
                    int ms = n * 1000 / RATE;
                    msTotal += ms;
                    if (rms > START_RMS) heard = true;
                    if (heard) {
                        msQuiet = rms < SILENCE_RMS ? msQuiet + ms : 0;
                        if (msQuiet >= SILENCE_MS) break;
                    } else if (msTotal >= NO_SPEECH_MS) {
                        break;
                    }
                }
                rec.stop();
                rec.release();
                rec = null;
                recording = false;

                if (!heard && !stopRequested) {
                    ui.post(() -> l.onResult(""));
                    return;
                }
                ui.post(l::onProcessing);
                float[] samples = new float[len];
                System.arraycopy(audio, 0, samples, 0, len);
                String text = transcribe(lang, samples);
                ui.post(() -> l.onResult(text));
            } catch (Throwable t) {
                final String msg = t.getMessage() == null ? t.toString() : t.getMessage();
                ui.post(() -> l.onError(msg));
            } finally {
                if (rec != null) {
                    try { rec.stop(); } catch (Throwable ignored) { }
                    rec.release();
                }
                recording = false;
            }
        }, "offline-voice").start();
    }

    /** Load the model in the background so the first voice task is quick. */
    public void preload(final String lang) {
        if (!ModelManager.isReady(app, ModelManager.forLang(lang))) return;
        new Thread(() -> {
            try { ensureLoaded(lang); } catch (Throwable ignored) { }
        }, "voice-preload").start();
    }

    private synchronized void ensureLoaded(String lang) throws Exception {
        ModelManager.Model m = ModelManager.forLang(lang);
        if (recognizer == null || !m.lang.equals(loadedLang)) {
            if (recognizer != null) { recognizer.release(); recognizer = null; }
            OfflineNemoEncDecCtcModelConfig nemo = new OfflineNemoEncDecCtcModelConfig();
            nemo.setModel(ModelManager.modelFile(app, m).getAbsolutePath());
            OfflineModelConfig mc = new OfflineModelConfig();
            mc.setNemo(nemo);
            mc.setTokens(ModelManager.tokensFile(app, m).getAbsolutePath());
            mc.setNumThreads(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)));
            OfflineRecognizerConfig rc = new OfflineRecognizerConfig();
            rc.setModelConfig(mc);
            rc.setDecodingMethod("greedy_search");
            recognizer = new OfflineRecognizer(null, rc);
            loadedLang = m.lang;
        }
    }

    private synchronized String transcribe(String lang, float[] samples) throws Exception {
        ensureLoaded(lang);
        OfflineStream s = recognizer.createStream();
        try {
            s.acceptWaveform(samples, RATE);
            recognizer.decode(s);
            String t = recognizer.getResult(s).getText();
            return t == null ? "" : t.trim();
        } finally {
            s.release();
        }
    }

    /** Free the model's memory (e.g. after deleting it). */
    public synchronized void unload() {
        if (recognizer != null) { recognizer.release(); recognizer = null; loadedLang = null; }
    }
}
