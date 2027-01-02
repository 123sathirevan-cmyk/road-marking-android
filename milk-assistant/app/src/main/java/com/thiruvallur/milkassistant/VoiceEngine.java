package com.thiruvallur.milkassistant;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Tap-to-talk, listen once. Tamil (ta-IN) first; if that hears nothing,
 * one retry in English (en-IN). Waits for the full sentence: a partial
 * result only executes after 2.5s with no new words. No rapid mic cycling.
 */
public class VoiceEngine {
    public interface Listener {
        void onListening();
        void onHeard(String text);
        void onFinal(String text);
        void onError(String tamilMsg);
    }
    final Context ctx; final Listener listener;
    SpeechRecognizer recognizer; TextToSpeech tts; boolean ttsReady = false;
    final Handler handler = new Handler(Looper.getMainLooper());
    String lastPartial = ""; boolean finished = false; boolean triedEnglish = false;
    Runnable silenceTimer;

    public VoiceEngine(Context c, Listener l) {
        ctx = c; listener = l;
        tts = new TextToSpeech(c, new TextToSpeech.OnInitListener() {
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) {
                    int r = tts.setLanguage(new Locale("ta", "IN"));
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED)
                        tts.setLanguage(new Locale("en", "IN"));
                    tts.setPitch(1.1f); tts.setSpeechRate(0.95f);
                    ttsReady = true;
                }
            }
        });
    }

    public void speak(String tamil) {
        if (ttsReady && tamil != null && !tamil.isEmpty())
            tts.speak(tamil, TextToSpeech.QUEUE_FLUSH, null, "milk");
    }
    public void stopSpeaking() { if (tts != null) tts.stop(); }

    public void listen() { triedEnglish = false; startRecognizer("ta-IN"); }

    void startRecognizer(final String lang) {
        finished = false; lastPartial = "";
        if (recognizer != null) { recognizer.destroy(); recognizer = null; }
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            listener.onError("Jack, இந்த phone-ல் voice typing இல்லை. Gboard install பண்ணுங்க.");
            return;
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(ctx);
        recognizer.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle b) { listener.onListening(); }
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float v) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() {}
            public void onError(int error) {
                if (finished) return;
                if (!triedEnglish && lastPartial.isEmpty()) {
                    triedEnglish = true; startRecognizer("en-IN"); return;
                }
                if (!lastPartial.isEmpty()) { finish(lastPartial); return; }
                listener.onError("கேட்கல Jack. Mic பக்கத்துல வச்சு மறுபடி சொல்லுங்க.");
            }
            public void onResults(Bundle b) {
                ArrayList<String> list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (list != null && !list.isEmpty()) finish(list.get(0));
                else if (!lastPartial.isEmpty()) finish(lastPartial);
                else if (!triedEnglish) { triedEnglish = true; startRecognizer("en-IN"); }
                else listener.onError("கேட்கல Jack. மறுபடி சொல்லுங்க.");
            }
            public void onPartialResults(Bundle b) {
                ArrayList<String> list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (list == null || list.isEmpty()) return;
                String text = list.get(0).trim();
                if (text.isEmpty() || text.equals(lastPartial)) return;
                lastPartial = text;
                listener.onHeard(text);
                // full-sentence wait: execute only after 2.5s of no new words
                if (silenceTimer != null) handler.removeCallbacks(silenceTimer);
                silenceTimer = new Runnable() { public void run() {
                    if (!finished && !lastPartial.isEmpty()) {
                        try { recognizer.stopListening(); } catch (Exception ignored) {}
                        finish(lastPartial);
                    }
                }};
                handler.postDelayed(silenceTimer, 2500);
            }
            public void onEvent(int t, Bundle b) {}
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500);
        try { recognizer.startListening(i); }
        catch (Exception e) { listener.onError("Mic start ஆகல Jack. Permission check பண்ணுங்க."); }
    }

    void finish(String text) {
        if (finished) return;
        finished = true;
        if (silenceTimer != null) handler.removeCallbacks(silenceTimer);
        listener.onFinal(text.trim());
    }
    public void cancel() {
        finished = true;
        if (silenceTimer != null) handler.removeCallbacks(silenceTimer);
        if (recognizer != null) { try { recognizer.cancel(); } catch (Exception ignored) {} }
    }
    public void shutdown() {
        cancel();
        if (recognizer != null) recognizer.destroy();
        if (tts != null) { tts.stop(); tts.shutdown(); }
    }
}
