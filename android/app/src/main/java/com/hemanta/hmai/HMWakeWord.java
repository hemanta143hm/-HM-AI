package com.hemanta.hmai;

import android.content.Context;
import android.util.Log;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;

// HM_OFFLINE_WAKE_V1: reads the raw mic, so videos keep playing while we wait for "hello sir"
final class HMWakeWord implements RecognitionListener {
    interface Callback { void onWake(); void onStopWord(); }

    private final Callback callback;
    private Model model;
    private SpeechService service;
    private boolean released;

    HMWakeWord(Context context, Callback callback) {
        this.callback = callback;
        StorageService.unpack(context, "model-wake", "model",
            loaded -> { if (released) loaded.close(); else model = loaded; },
            error -> Log.e("HMWake", "Wake model load failed", error));
    }

    /** Safe to call repeatedly. false = model not ready or mic unavailable. */
    boolean start() {
        if (service != null) return true;
        if (model == null) return false;
        try {
            service = new SpeechService(
                new Recognizer(model, 16000f, "[\"hello sir\", \"stop\", \"[unk]\"]"), 16000f);
            service.startListening(this);
            return true;
        } catch (Exception e) {
            Log.e("HMWake", "Wake mic failed", e);
            service = null;
            return false;
        }
    }

    void stop() {
        if (service == null) return;
        service.stop();
        service.shutdown();
        service = null;
    }

    void release() {
        released = true;
        stop();
        if (model != null) model.close();
        model = null;
    }

    @Override public void onPartialResult(String json) {
        if (service != null && json.contains("hello sir")) callback.onWake();
    }
    @Override public void onResult(String json) {
        if (service == null) return;
        if (json.contains("hello sir")) callback.onWake();
        else if (json.matches("(?s).*\"text\"\\s*:\\s*\"stop\".*")) callback.onStopWord();
    }
    @Override public void onFinalResult(String json) {}
    @Override public void onError(Exception e) { stop(); }
    @Override public void onTimeout() { stop(); }
}
