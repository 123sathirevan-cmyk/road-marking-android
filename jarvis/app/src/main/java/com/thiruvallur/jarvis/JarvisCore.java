package com.thiruvallur.jarvis;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.IntentFilter;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared Jarvis brain used by MainActivity (continuous command mode) and
 * BubbleService (background wake-word mode: "Jarvis / Milk" -> command).
 */
public class JarvisCore {
    public interface Listener {
        void onStatus(String text);
        void onHeard(String text);
        void onReply(String text);
        void onVoiceChanged(String label, boolean hasTamilVoice);
        void onOrbState(int state);
        void onNeedPermissions();
        void onBubbleOnRequest();
        void onBubbleOffRequest();
    }

    public static final String ASSISTANT_NAME = "Ultron";
    public static final String PREFS = "milk_jarvis";
    public static final String KEY_NOTES = "notes";
    public static final String KEY_VOICE = "voice_name";
    public static final String KEY_CONTINUOUS = "continuous";
    public static final String KEY_WAKE = "wake_word";

    private static final int MODE_IDLE = 0;
    private static final int MODE_WAKE = 1;
    private static final int MODE_COMMAND = 2;

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Listener listener;

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private final List<Voice> voiceCandidates = new ArrayList<>();
    private int voiceIndex = -1;
    private boolean hasTamilVoice = false;
    private int utteranceSeq = 0;

    private SpeechRecognizer recognizer;
    private int mode = MODE_IDLE;
    private boolean wakeActive = false;
    private boolean commandLoopActive = false;   // activity continuous mode
    private boolean activityMode = false;        // true: keep listening; false: wake service
    private int followUpsLeft = 0;
    private boolean isListening = false;
    private boolean isSpeaking = false;
    private boolean greeted = false;
    private int consecutiveErrors = 0;
    private boolean torchOn = false;
    private boolean shutdown = false;
    private boolean suspended = false;
    private int listenSeq = 0;
    private boolean externalAppOpened = false;
    private long externalLaunchAtMs = 0;
    private String lastLaunchError = "";

    private String pendingPrompt = null; // chip prompt awaiting spoken parameter
    private String lastPartialText = "";
    private int partialSeq = 0;
    private long partialKeywordSinceMs = 0;
    private String pendingPartialText = "";
    private String lastRoute = "";
    private List<ContactMatch> pendingMatches = null;
    private String pendingKind = "call";
    private String pendingMessage = "";

    private static class ContactMatch {
        final String name;
        final String number;
        int score;
        ContactMatch(String name, String number) {
            this.name = name;
            this.number = number;
        }
    }

    public JarvisCore(Context context, Listener listener) {
        this.ctx = context.getApplicationContext();
        this.listener = listener;
        initTts();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
        if (listener != null) {
            listener.onVoiceChanged(voiceLabel(), hasTamilVoice);
        }
    }

    public SharedPreferences prefs() {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean continuousEnabled() {
        // v8 simplify back toward v1 (Jack: v1 worked, updates worse):
        // continuous loop OFF by default once; tap mic -> listen once ->
        // execute -> speak -> ready. Jack can toggle ON if he wants.
        if (!prefs().getBoolean("simple_v8_default", false)) {
            prefs().edit().putBoolean(KEY_CONTINUOUS, false)
                    .putBoolean(KEY_WAKE, false)
                    .putBoolean("simple_v8_default", true).apply();
        }
        return prefs().getBoolean(KEY_CONTINUOUS, false);
    }

    public boolean wakeEnabled() {
        if (!prefs().getBoolean("simple_v8_default", false)) {
            prefs().edit().putBoolean(KEY_CONTINUOUS, false)
                    .putBoolean(KEY_WAKE, false)
                    .putBoolean("simple_v8_default", true).apply();
        }
        return prefs().getBoolean(KEY_WAKE, false);
    }

    // ---------- UI callbacks ----------
    private void status(String text) {
        if (listener != null) listener.onStatus(text);
    }

    private void heard(String text) {
        if (listener != null) listener.onHeard(text);
    }

    private void orb(int state) {
        if (listener != null) listener.onOrbState(state);
        BubbleService.setOrbState(state);
    }

    // ---------- TTS / voice ----------
    private void initTts() {
        tts = new TextToSpeech(ctx, status -> {
            if (status == TextToSpeech.SUCCESS && tts != null && !shutdown) {
                tts.setPitch(1.05f);
                tts.setSpeechRate(0.95f);
                collectVoices();
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) {
                        main.post(() -> {
                            isSpeaking = true;
                            orb(OrbView.STATE_SPEAKING);
                            status("\uD83D\uDD0A பேசுறேன்...");
                        });
                    }
                    @Override public void onDone(String id) {
                        main.post(() -> {
                            isSpeaking = false;
                            afterSpeaking();
                        });
                    }
                    @Override public void onError(String id) {
                        main.post(() -> {
                            isSpeaking = false;
                            afterSpeaking();
                        });
                    }
                });
                ttsReady = true;
                if (listener != null) {
                    listener.onVoiceChanged(voiceLabel(), hasTamilVoice);
                }
            }
        });
    }

    private boolean isTamilVoice(Voice v) {
        if (v == null) return false;
        String lang = v.getLocale() == null ? "" : v.getLocale().getLanguage();
        String name = v.getName() == null ? "" : v.getName().toLowerCase(Locale.ROOT);
        return "ta".equals(lang) || name.startsWith("ta-") || name.startsWith("ta_")
                || name.contains("ta-in") || name.contains("tamil");
    }

    private boolean isVoiceInstalled(Voice v) {
        try {
            Set<String> features = v.getFeatures();
            return features == null
                    || !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED);
        } catch (Exception e) {
            return true;
        }
    }

    private void collectVoices() {
        voiceCandidates.clear();
        hasTamilVoice = false;
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                List<Voice> tamil = new ArrayList<>();
                List<Voice> fallback = new ArrayList<>();
                for (Voice v : voices) {
                    if (v == null || v.getLocale() == null) continue;
                    if (!isVoiceInstalled(v)) continue; // listed but not downloaded: setVoice would silently fall back (e.g. Hindi)
                    String lang = v.getLocale().getLanguage();
                    String country = v.getLocale().getCountry();
                    if (isTamilVoice(v)) {
                        tamil.add(v);
                    } else if ("IN".equals(country)
                            || "hi".equals(lang) || "te".equals(lang)
                            || "ml".equals(lang) || "kn".equals(lang)
                            || "en".equals(lang)) {
                        fallback.add(v);
                    }
                }
                Comparator<Voice> byQuality = (a, b) -> {
                    int qa = a.getQuality() - (a.isNetworkConnectionRequired() ? 150 : 0)
                            + (femaleHint(a) ? 60 : 0);
                    int qb = b.getQuality() - (b.isNetworkConnectionRequired() ? 150 : 0)
                            + (femaleHint(b) ? 60 : 0);
                    if (qa != qb) return qb - qa;
                    return a.getLatency() - b.getLatency();
                };
                Collections.sort(tamil, byQuality);
                // Fallback only when NO Tamil voice: prefer en-IN, Hindi last.
                Collections.sort(fallback, (a, b) -> {
                    int ra = fallbackRank(a), rb = fallbackRank(b);
                    if (ra != rb) return ra - rb;
                    return byQuality.compare(a, b);
                });
                if (!tamil.isEmpty()) {
                    // Tamil replies must use a Tamil voice. Never mix in hi-IN etc.
                    hasTamilVoice = true;
                    voiceCandidates.addAll(tamil);
                } else {
                    hasTamilVoice = false;
                    voiceCandidates.addAll(fallback);
                }
            }
        } catch (Exception ignored) {
        }
        if (!voiceCandidates.isEmpty()) {
            String saved = prefs().getString(KEY_VOICE, null);
            voiceIndex = 0;
            boolean savedFound = false;
            if (saved != null) {
                for (int i = 0; i < voiceCandidates.size(); i++) {
                    if (saved.equals(voiceCandidates.get(i).getName())) {
                        voiceIndex = i;
                        savedFound = true;
                        break;
                    }
                }
                if (!savedFound) {
                    // e.g. v2 saved a Hindi voice; forget it so Tamil wins.
                    prefs().edit().remove(KEY_VOICE).apply();
                }
            }
            // Apply, skipping any voice the engine rejects.
            boolean applied = false;
            for (int tries = 0; tries < voiceCandidates.size(); tries++) {
                int idx = (voiceIndex + tries) % voiceCandidates.size();
                if (applyVoice(voiceCandidates.get(idx), false)) {
                    voiceIndex = idx;
                    applied = true;
                    break;
                }
            }
            if (!applied) {
                voiceIndex = 0;
                applyVoice(voiceCandidates.get(0), false);
            }
        } else {
            int result = tts.setLanguage(new Locale("ta", "IN"));
            if (result == TextToSpeech.LANG_MISSING_DATA
                    || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                hasTamilVoice = false;
                tts.setLanguage(new Locale("en", "IN"));
            } else {
                hasTamilVoice = true;
            }
            tts.setPitch(1.05f);
            tts.setSpeechRate(0.95f);
        }
    }

    private int fallbackRank(Voice v) {
        String lang = v.getLocale() == null ? "" : v.getLocale().getLanguage();
        String country = v.getLocale() == null ? "" : v.getLocale().getCountry();
        if ("en".equals(lang) && "IN".equals(country)) return 0;
        if ("en".equals(lang)) return 1;
        if ("hi".equals(lang)) return 9; // Hindi reading Tamil sounds bad: last resort
        return 5;
    }

    private boolean femaleHint(Voice v) {
        String n = v.getName() == null ? "" : v.getName().toLowerCase(Locale.ROOT);
        return n.contains("female") || n.contains("-f-") || n.endsWith("-f")
                || n.contains("woman") || n.contains("girl");
    }

    private boolean applyVoice(Voice v, boolean save) {
        if (tts == null || v == null) return false;
        boolean ok = false;
        try {
            tts.setLanguage(v.getLocale());
            ok = tts.setVoice(v) == TextToSpeech.SUCCESS;
        } catch (Exception ignored) {
        }
        tts.setPitch(1.05f);
        tts.setSpeechRate(0.95f);
        if (save) {
            prefs().edit().putString(KEY_VOICE, v.getName()).apply();
        }
        if (listener != null) {
            listener.onVoiceChanged(voiceLabel(), hasTamilVoice);
        }
        return ok;
    }

    public String voiceLabel() {
        if (voiceCandidates.isEmpty() || voiceIndex < 0
                || voiceIndex >= voiceCandidates.size()) {
            return hasTamilVoice ? "குரல்: Tamil ✓ (phone default)"
                    : "⚠ Tamil குரல் phone-ல இல்ல Jack! கீழ button தட்டி Tamil குரல் download பண்ணுங்க.";
        }
        Voice v = voiceCandidates.get(voiceIndex);
        String tag = v.getLocale().toLanguageTag();
        if (isTamilVoice(v)) {
            return "குரல்: Tamil ✓ " + v.getName() + " (" + tag + ")";
        }
        return "⚠ Tamil குரல் இல்ல Jack! இப்போ " + tag + " குரல் (" + v.getName()
                + "). கீழ button தட்டி Tamil குரல் download பண்ணுங்க.";
    }

    public boolean hasTamilVoice() {
        return hasTamilVoice;
    }

    /** Cycle to next voice (Tamil voices first/only when present) and speak a sample. */
    public void cycleVoice() {
        if (voiceCandidates.isEmpty()) {
            reply("Jack, இந்த phone-ல Tamil குரல் இல்ல. கீழ இருக்குற button தட்டி "
                    + "Text-to-speech settings-ல Tamil voice download பண்ணுங்க.");
            return;
        }
        voiceIndex = (voiceIndex + 1) % voiceCandidates.size();
        Voice v = voiceCandidates.get(voiceIndex);
        applyVoice(v, true);
        if (listener != null) {
            listener.onReply(voiceLabel());
            listener.onVoiceChanged(voiceLabel(), hasTamilVoice);
        }
        if (isTamilVoice(v)) {
            speak("வணக்கம் Jack, இந்த Tamil குரல் நல்லா இருக்கா?");
        } else {
            speak("Jack, Tamil குரல் இல்ல. இது " + v.getLocale().getDisplayLanguage()
                    + " குரல். Tamil குரல் download பண்ணுங்க.");
        }
    }

    public void openTtsSettings() {
        try {
            Intent i = new Intent("com.android.settings.TTS_SETTINGS");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            try {
                Intent i = new Intent(Settings.ACTION_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
            } catch (Exception ignored) {
            }
        }
    }

    private void speak(String text) {
        if (ttsReady && tts != null) {
            isSpeaking = true;
            orb(OrbView.STATE_SPEAKING);
            status("\uD83D\uDD0A பேசுறேன்...");
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null,
                    "jarvis_" + (++utteranceSeq));
        } else {
            main.postDelayed(this::afterSpeaking, 600);
        }
    }

    private void speakQueued(String text) {
        if (ttsReady && tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_ADD, null,
                    "jarvis_" + (++utteranceSeq));
        }
    }

    private void reply(String text) {
        if (listener != null) listener.onReply(text
                + (lastRoute.isEmpty() ? "" : "\nசெய்தது: route=" + lastRoute));
        speak(text);
    }

    private void actionDebug(String text) {
        if (listener != null) listener.onReply(text
                + (lastRoute.isEmpty() || text.contains("route=")
                        ? "" : " (route=" + lastRoute + ")"));
    }

    private void afterSpeaking() {
        if (shutdown || suspended) return;
        if (externalAppOpened) {
            externalAppOpened = false;
            if (wakeActive && !activityMode) {
                mode = MODE_WAKE;
                status("\uD83D\uDC42 Wake word கேக்குறேன்: Ultron சொல்லுங்க");
                orb(OrbView.STATE_IDLE);
                main.postDelayed(this::listen, 600);
            } else if (activityMode && continuousEnabled()) {
                // Keep continuous listening armed; MainActivity.onResume restarts it.
                // Do NOT auto-turn OFF after opening another app.
                mode = MODE_COMMAND;
                commandLoopActive = true;
                status("🔁 தொடர்ந்து கேள் ON Jack. திரும்ப வந்தா கேக்கும்.");
                orb(OrbView.STATE_IDLE);
            } else {
                mode = MODE_IDLE;
                status("Ready Jack. Mic / bubble தட்டி பேசுங்க.");
                orb(OrbView.STATE_IDLE);
            }
            return;
        }
        if (mode == MODE_COMMAND) {
            if (activityMode && commandLoopActive && continuousEnabled()) {
                main.postDelayed(this::listen, 350);
            } else if (pendingPrompt != null) {
                main.postDelayed(this::listen, 350);
            } else if (!activityMode && followUpsLeft > 0) {
                followUpsLeft--;
                main.postDelayed(this::listen, 350);
            } else if (wakeActive) {
                mode = MODE_WAKE;
                status("\uD83D\uDC42 Wake word கேக்குறேன்: Ultron சொல்லுங்க");
                orb(OrbView.STATE_IDLE);
                main.postDelayed(this::listen, 400);
            } else {
                mode = MODE_IDLE;
                status("Ready Jack. Mic / bubble தட்டி பேசுங்க.");
                orb(OrbView.STATE_IDLE);
            }
        } else if (mode == MODE_WAKE) {
            main.postDelayed(this::listen, 400);
        } else {
            orb(OrbView.STATE_IDLE);
        }
    }

    // ---------- Listening modes ----------
    /** Activity: continuous command listening until stop. */
    public void startCommandMode() {
        suspended = false;
        activityMode = true;
        commandLoopActive = true;
        mode = MODE_COMMAND;
        consecutiveErrors = 0;
        if (checkPerm(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (listener != null) listener.onNeedPermissions();
            reply("Mic permission குடுங்க Jack, அப்புறம் பேசலாம்.");
            return;
        }
        if (!greeted) {
            greeted = true;
            if (listener != null) {
                listener.onReply("வணக்கம் Jack, நான் " + ASSISTANT_NAME + ", என்ன செய்யணும்?");
            }
            // v8: no greeting speech blocking first command (v1 flow).
        }
        listen();
    }

    /** Service: background wake-word listening. */
    public void startWakeMode() {
        suspended = false;
        activityMode = false;
        wakeActive = true;
        mode = MODE_WAKE;
        consecutiveErrors = 0;
        status("\uD83D\uDC42 Wake word கேக்குறேன்: Ultron சொல்லுங்க");
        listen();
    }

    public boolean isWakeActive() {
        return wakeActive;
    }

    public boolean isCommandLoopActive() {
        return commandLoopActive && mode == MODE_COMMAND;
    }

    /** Mic/bubble tap toggle for activity. */
    public void toggleCommandMode() {
        if (commandLoopActive || isListening) {
            stopCommandLoop(true);
        } else {
            startCommandMode();
        }
    }

    public void stopCommandLoop(boolean speakMsg) {
        commandLoopActive = false;
        followUpsLeft = 0;
        cancelListening();
        if (wakeActive && !activityMode) {
            mode = MODE_WAKE;
        } else {
            mode = MODE_IDLE;
        }
        status("⏹ நிறுத்திட்டேன் Jack");
        orb(OrbView.STATE_IDLE);
        if (speakMsg) {
            // speak without restarting listening
            int savedMode = mode;
            mode = MODE_IDLE;
            speak("சரி Jack, நிறுத்திட்டேன்.");
            mode = savedMode;
            if (mode == MODE_WAKE) {
                main.postDelayed(this::listen, 1600);
            }
        }
    }

    /** Pause everything (activity went background / service paused). */
    public void pauseListening() {
        suspended = true;
        cancelListening();
        if (tts != null) {
            try { tts.stop(); } catch (Exception ignored) { }
        }
        isSpeaking = false;
    }

    public void resumeListening() {
        suspended = false;
    }

    public void stopWake() {
        wakeActive = false;
        if (mode == MODE_WAKE) {
            mode = MODE_IDLE;
            cancelListening();
        }
    }

    public void shutdown() {
        shutdown = true;
        wakeActive = false;
        commandLoopActive = false;
        mode = MODE_IDLE;
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Exception ignored) { }
            recognizer = null;
        }
        if (tts != null) {
            try { tts.stop(); tts.shutdown(); } catch (Exception ignored) { }
            tts = null;
        }
    }

    private int checkPerm(String perm) {
        return ctx.checkSelfPermission(perm);
    }

    private void cancelListening() {
        listenSeq++; // invalidate watchdog
        isListening = false;
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Exception ignored) { }
        }
    }

    private void listen() {
        if (shutdown || suspended || mode == MODE_IDLE || isSpeaking) return;
        if (checkPerm(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            if (listener != null) listener.onNeedPermissions();
            status("Mic permission தேவை Jack");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            status("Voice service இல்ல Jack. Google app update பண்ணுங்க.");
            if (listener != null) {
                listener.onReply("இந்த phone-ல voice கேக்கும் service இல்ல Jack.");
            }
            return;
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(ctx);
            recognizer.setRecognitionListener(recognitionListener);
        }
        try { recognizer.cancel(); } catch (Exception ignored) { }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ta-IN");
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1600);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500);
        try {
            isListening = true;
            final int seq = ++listenSeq;
            // Watchdog: if recognizer never calls back, restart instead of sticking.
            main.postDelayed(() -> {
                if (seq == listenSeq && isListening && !shutdown && !suspended
                        && mode != MODE_IDLE && !isSpeaking) {
                    status("மறுபடி கேக்குறேன் Jack...");
                    cancelListening();
                    scheduleRestart(500);
                }
            }, 12000);
            recognizer.startListening(intent);
            if (mode == MODE_COMMAND) {
                status("\uD83D\uDFE2 கேக்குறேன் Jack, பேசுங்க...");
                orb(OrbView.STATE_LISTENING);
            }
        } catch (Exception e) {
            isListening = false;
            scheduleRestart(900);
        }
    }

    private void scheduleRestart(long delayMs) {
        if (shutdown || suspended || mode == MODE_IDLE) return;
        main.postDelayed(() -> {
            if (!isSpeaking) listen();
        }, delayMs);
    }

    private boolean isClearPartialCommand(String text) {
        String n = normalizeCommand(text);
        return isWhatsAppCommand(n) || isSmsCommand(n) || matchAppKey(n) != null;
    }

    private void schedulePendingPartialExecute(long delayMs) {
        if (pendingPartialText.isEmpty()
                || !isClearPartialCommand(pendingPartialText)) return;
        final int pseq = ++partialSeq;
        main.postDelayed(() -> {
            if (pseq != partialSeq || shutdown || suspended) return;
            if (mode != MODE_COMMAND || pendingPartialText.isEmpty()) return;
            String pt = pendingPartialText;
            pendingPartialText = "";
            partialKeywordSinceMs = 0;
            partialSeq++;
            cancelListening();
            if (tts != null) { try { tts.stop(); } catch (Exception ignored) { } }
            isSpeaking = false;
            heard("கேட்டது: " + pt + " (partial)");
            executeCommand(pt, true);
        }, delayMs);
    }

    private final RecognitionListener recognitionListener = new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle params) {
            if (mode == MODE_COMMAND) {
                status("\uD83D\uDFE2 கேக்குறேன் Jack, பேசுங்க...");
                orb(OrbView.STATE_LISTENING);
            }
        }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float rmsdB) { }
        @Override public void onBufferReceived(byte[] buffer) { }
        @Override public void onEndOfSpeech() {
            listenSeq++;
            if (mode == MODE_COMMAND) {
                status("புரிஞ்சுக்குறேன்...");
                schedulePendingPartialExecute(900);
            }
        }
        @Override public void onError(int error) {
            listenSeq++;
            isListening = false;
            if (shutdown || mode == MODE_IDLE || isSpeaking) return;
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                if (listener != null) listener.onNeedPermissions();
                status("Mic permission தேவை Jack");
                return;
            }
            if (mode == MODE_COMMAND && !pendingPartialText.isEmpty()
                    && isClearPartialCommand(pendingPartialText)) {
                String pt = pendingPartialText;
                pendingPartialText = "";
                partialKeywordSinceMs = 0;
                partialSeq++;
                consecutiveErrors = 0;
                heard("கேட்டது: " + pt + " (partial)");
                executeCommand(pt, true);
                return;
            }
            consecutiveErrors++;
            if (mode == MODE_WAKE) {
                // quiet background retry with backoff, no beep-spam replies
                long delay = Math.min(5000, 700L * consecutiveErrors);
                scheduleRestart(delay);
                return;
            }
            // command mode
            if (activityMode && commandLoopActive && continuousEnabled()) {
                // Never auto-OFF on errors: only Jack's toggle / stop word stops.
                long delay = consecutiveErrors <= 3 ? 600
                        : Math.min(6000, 900L * consecutiveErrors);
                status("\uD83D\uDFE2 கேக்குறேன் Jack, பேசுங்க...");
                scheduleRestart(delay);
            } else if (wakeActive) {
                // no follow-up command heard -> back to wake listening
                mode = MODE_WAKE;
                followUpsLeft = 0;
                status("\uD83D\uDC42 Wake word கேக்குறேன்: Ultron சொல்லுங்க");
                orb(OrbView.STATE_IDLE);
                scheduleRestart(600);
            } else {
                mode = MODE_IDLE;
                status("Ready Jack. Mic தட்டி பேசுங்க.");
                orb(OrbView.STATE_IDLE);
            }
        }
        @Override public void onResults(Bundle results) {
            listenSeq++;
            partialSeq++; // cancel partial-silence execution, final wins
            pendingPartialText = "";
            partialKeywordSinceMs = 0;
            isListening = false;
            ArrayList<String> matches = results.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION);
            if (mode == MODE_WAKE) {
                String rest = null;
                if (matches != null) {
                    for (String m : matches) {
                        if (m == null) continue;
                        rest = wakeRest(m.trim());
                        if (rest != null) break;
                    }
                }
                if (rest != null) {
                    onWakeDetected(rest);
                } else {
                    consecutiveErrors = 0;
                    scheduleRestart(350);
                }
                return;
            }
            String text = pickBestAlternative(matches);
            if (text.isEmpty()) {
                onError(SpeechRecognizer.ERROR_NO_MATCH);
                return;
            }
            consecutiveErrors = 0;
            // Execute immediately: recognizer/TTS state must not block command.
            cancelListening();
            if (tts != null) { try { tts.stop(); } catch (Exception ignored) { } }
            isSpeaking = false;
            heard("கேட்டது: " + text + alternativesSuffix(matches, text));
            executeCommand(text, true);
        }
        @Override public void onPartialResults(Bundle partialResults) {
            ArrayList<String> matches = partialResults.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION);
            if (matches == null || matches.isEmpty()) return;
            String text = matches.get(0);
            if (text == null || text.trim().isEmpty()) return;
            if (mode == MODE_WAKE) {
                String rest = wakeRest(text.trim());
                if (rest != null && rest.length() >= 3) {
                    // wake word + command already spoken together
                    cancelListening();
                    onWakeDetected(rest);
                }
            } else if (mode == MODE_COMMAND) {
                String best = pickBestAlternative(matches);
                if (best.isEmpty()) best = text.trim();
                heard("கேக்குறேன்: " + best);
                boolean clear = isClearPartialCommand(best);
                if (!clear) {
                    // Not a clear app/message command yet; do not arm timer.
                    lastPartialText = best;
                    return;
                }
                long now = System.currentTimeMillis();
                if (partialKeywordSinceMs == 0) partialKeywordSinceMs = now;
                boolean changed = !best.equals(lastPartialText);
                lastPartialText = best;
                pendingPartialText = best;
                // Repeated identical partials must NOT reset the timer
                // (v7 bug: recognizer kept re-sending partials, 2.2s timer
                // never fired, status stayed "listening" forever).
                // Execute 1.4s after last change, but no later than 3s
                // after the first clear keyword partial.
                long deadline = Math.min(now + (changed ? 1400 : 700),
                        partialKeywordSinceMs + 3000);
                long delay = Math.max(250, deadline - now);
                final int pseq = ++partialSeq;
                main.postDelayed(() -> {
                    if (pseq != partialSeq || shutdown || suspended) return;
                    if (mode != MODE_COMMAND || pendingPartialText.isEmpty()) return;
                    String pt = pendingPartialText;
                    pendingPartialText = "";
                    partialKeywordSinceMs = 0;
                    partialSeq++;
                    cancelListening();
                    if (tts != null) { try { tts.stop(); } catch (Exception ignored) { } }
                    isSpeaking = false;
                    heard("கேட்டது: " + pt + " (partial)");
                    executeCommand(pt, true);
                }, delay);
            }
        }
        @Override public void onEvent(int eventType, Bundle params) { }
    };

    /** Returns text after wake word, "" if only wake word, null if no wake word. */
    private String wakeRest(String text) {
        String lower = text.toLowerCase(Locale.ROOT).trim();
        String[] wakes = {"ultron", "அல்ட்ரான்", "அல்ட்ரோன்", "jarvis", "milk", "friday", "ஜார்விஸ்", "மில்க்", "ஃப்ரைடே", "ஜார்விஸ", "மில்க"};
        for (String w : wakes) {
            int idx = lower.indexOf(w);
            if (idx >= 0 && idx <= 6) {
                String rest = text.substring(Math.min(text.length(), idx + w.length()))
                        .replaceFirst("^[\\s,.:!-]+", "").trim();
                return rest;
            }
        }
        return null;
    }

    private void onWakeDetected(String rest) {
        consecutiveErrors = 0;
        mode = MODE_COMMAND;
        followUpsLeft = 2;
        orb(OrbView.STATE_LISTENING);
        if (rest != null && rest.length() >= 3) {
            heard("கேட்டது: " + rest);
            handleCommand(rest);
        } else {
            status("\uD83D\uDFE2 சொல்லுங்க Jack");
            if (listener != null) listener.onReply("சொல்லுங்க Jack");
            speak("சொல்லுங்க Jack");
            // afterSpeaking() will start command listening (followUpsLeft > 0)
        }
    }

    // ---------- Commands ----------
    private List<Double> numbersIn(String text) {
        List<Double> numbers = new ArrayList<>();
        Matcher m = Pattern.compile("\\d+(?:\\.\\d+)?").matcher(text);
        while (m.find()) {
            try { numbers.add(Double.parseDouble(m.group())); }
            catch (Exception ignored) { }
        }
        return numbers;
    }

    private boolean has(String text, String... keys) {
        for (String k : keys) {
            if (text.contains(k)) return true;
        }
        return false;
    }


    /** Score recognizer alternatives; keyword-bearing alternative wins over
     *  a garbled first result (root cause: only matches.get(0) was used). */
    public static String pickBestAlternative(List<String> matches) {
        if (matches == null) return "";
        String best = "";
        int bestScore = -1;
        for (String m : matches) {
            if (m == null || m.trim().isEmpty()) continue;
            String n = normalizeCommand(m);
            int score = Math.min(n.length(), 40) / 10;
            if (isWhatsAppCommand(n) || isSmsCommand(n)) score += 50;
            if (matchAppKey(n) != null) score += 40;
            if (n.contains("open") || n.contains("message") || n.contains("call")
                    || n.contains("torch") || n.contains("battery")
                    || n.contains("reminder") || n.contains("caption")) score += 10;
            if (score > bestScore) { bestScore = score; best = m.trim(); }
        }
        return best;
    }

    private static String alternativesSuffix(List<String> matches, String chosen) {
        if (matches == null || matches.size() <= 1) return "";
        StringBuilder sb = new StringBuilder("  [மாற்று: ");
        int shown = 0;
        for (String m : matches) {
            if (m == null || m.trim().equals(chosen) || shown >= 2) continue;
            if (shown > 0) sb.append(" | ");
            sb.append(m.trim());
            shown++;
        }
        return shown == 0 ? "" : sb.append("]").toString();
    }

    /** Squashed text for keyword matching: spaces/punctuation removed. */
    public static String squash(String t) {
        return t == null ? "" : t.toLowerCase(Locale.ROOT)
                .replaceAll("[\\s\\p{Punct}]+", "");
    }

    /** THE one execution path: voice, typed and chips all come here. */
    public void executeCommand(String raw) { executeCommand(raw, false); }

    public void executeCommand(String raw, boolean heardAlreadyShown) {
        String text = raw == null ? "" : raw.trim();
        if (pendingPrompt != null && !text.isEmpty()) {
            String prefix = pendingPrompt;
            pendingPrompt = null;
            text = prefix + " " + text;
        }
        handleCommandInternal(text, heardAlreadyShown);
    }

    /** Feature chips EXECUTE directly; never toggle listening. Chips that
     *  need a parameter ask for it and take the next utterance as the
     *  parameter (pendingPrompt), instead of start/stop speaking. */
    public void executeChip(String cmd) {
        heard("கேட்டது: (button) " + cmd);
        switch (cmd) {
            case "whatsapp message": executeCommand("whatsapp open message pannu", true); return;
            case "sms message": executeCommand("sms message pannu", true); return;
            case "torch": setTorch(!torchOn); return;
            case "reminder":
                pendingPrompt = "reminder";
                reply("எத்தனை மணிக்கு, என்ன reminder Jack? பேசுங்க.");
                ensureListeningForPrompt();
                return;
            case "note save":
                pendingPrompt = "note save pannu";
                reply("என்ன note save பண்ணணும் Jack? பேசுங்க.");
                ensureListeningForPrompt();
                return;
            case "google search":
                pendingPrompt = "google search";
                reply("என்ன search பண்ணணும் Jack? பேசுங்க.");
                ensureListeningForPrompt();
                return;
            case "calc":
                pendingPrompt = "";
                reply("கணக்கு சொல்லுங்க Jack. உதாரணம்: 250 plus 350 evlo.");
                ensureListeningForPrompt();
                return;
            default: executeCommand(cmd, true);
        }
    }

    private void ensureListeningForPrompt() {
        activityMode = true;
        commandLoopActive = true;
        mode = MODE_COMMAND;
        // reply() speaks; afterSpeaking restarts listening in continuous
        // mode. If continuous is OFF, start listening after the prompt.
        // afterSpeaking() restarts listening while pendingPrompt is set.
    }

    public void handleTyped(String text) {
        activityMode = true;
        if (continuousEnabled()) {
            commandLoopActive = true;
            mode = MODE_COMMAND;
        }
        executeCommand(text);
    }


    /** Normalize heard text: Tamil transliterations -> canonical English tokens. */
    public static String normalizeCommand(String raw) {
        if (raw == null) return "";
        String t = raw.toLowerCase(Locale.ROOT).trim();
        // Dative suffix first: மில்க்குக்கு -> மில்க் ku, அண்ணாக்கு -> அண்ணா ku
        // only first dative suffix (name); later words like நாளைக்கு stay intact
        if (t.contains("குக்கு")) t = t.replaceFirst("குக்கு", " ku ");
        else t = t.replaceFirst("க்கு", " ku ");
        String[][] map = {
            {"இன்ஸ்டாகிராம்", "instagram"}, {"இன்ஸ்டகிராம்", "instagram"},
            {"இன்ஸ்டாக்ராம்", "instagram"}, {"இன்ஸ்டா", "instagram"},
            {"யூடியூப்", "youtube"}, {"யூட்யூப்", "youtube"}, {"யூ டியூப்", "youtube"},
            {"வாட்ஸ் அப்", "whatsapp"}, {"வாட்ஸ் ஆப்", "whatsapp"}, {"வாட்ஸ்ஆப்", "whatsapp"},
            {"whats app", "whatsapp"}, {"வாட்ஸ் அப் பண்ணி", "whatsapp open"},
            {"வாட்ஸ் அப", "whatsapp"}, {"வாட்ச் அப்", "whatsapp"},
            {"வாட்ஸ்அப்", "whatsapp"}, {"வாட்சப்", "whatsapp"}, {"வாட்ஸாப்", "whatsapp"},
            {"வாட்ஸப்", "whatsapp"}, {"வாட்ஸ் ஆப் பண்ணி", "whatsapp open"}, {"வாட்ஸாப்பு", "whatsapp"}, {"வாட்ஸ்", "whatsapp"},
            {"குரோம்", "chrome"}, {"கேமரா", "camera"},
            {"செட்டிங்ஸ்", "settings"}, {"செட்டிங்", "settings"},
            {"மேப்ஸ்", "maps"}, {"மேப்", "maps"},
            {"ஜிமெயில்", "gmail"}, {"ஜிமெய்ல்", "gmail"},
            {"டிரைவ்", "drive"}, {"பிளே ஸ்டோர்", "play store"},
            {"ப்ளே ஸ்டோர்", "play store"}, {"பிளேஸ்டோர்", "play store"},
            {"கால்குலேட்டர்", "calculator"}, {"கடிகாரம்", "clock"},
            {"டார்ச்", "torch"}, {"செல்ஃபி", "selfie"}, {"செல்பி", "selfie"},
            {"அலாரம்", "alarm"}, {"ஓபன் பண்ணி", "open"}, {"ஓபன்", "open"}, {"திற", "open"},
            {"ஜார்விஸ்", "jarvis"}, {"ஜார்விஸ", "jarvis"},
            {"மில்க்", "milk"}, {"மில்க", "milk"},
            {"அல்ட்ரான்", "ultron"}, {"அல்ட்ரோன்", "ultron"}, {"ஃப்ரைடே", "friday"},
            {"whatsappல", "whatsapp la"}, {"வாட்ஸ்அப்ல", "whatsapp la"},
            {"மெசேஜ்", "message"}, {"மெஸேஜ்", "message"}, {"மெசஜ்", "message"}, {"மெஸ்ஸேஜ்", "message"}, {"மெசேஜ் பண்ணு", "message pannu"},
            {"ஹாய்", "hi"}, {"ஹாய", "hi"}, {"ஹலோ", "hello"},
            {"பண்ணுங்க", "pannu"}, {"பண்ணு", "pannu"}, {"பண்ணி", " "},
            {"அனுப்பு", "anuppu"}, {"அனுப்புங்க", "anuppu"},
            {"ரிமைண்டர்", "reminder"}, {"நோட்", "note"},
            {"பேட்டரி", "battery"}, {"பிரைட்னஸ்", "brightness"},
            {"வைஃபை", "wifi"}, {"வைபை", "wifi"}, {"புளூடூத்", "bluetooth"},
            {"கூகுள்", "google"}, {"தேடு", "search"}, {"பாட்டு", "song"},
            {"கேப்ஷன்", "caption"}, {"எஸ்எம்எஸ்", "sms"},
        };
        t = t.replace("'", "");
        t = t.replaceAll("\\bwhats\\s*(app|up)\\b", "whatsapp")
             .replaceAll("\\bwatsapp\\b", "whatsapp")
             .replaceAll("\\bwhatsap\\b", "whatsapp");
        for (String[] pair : map) t = t.replace(pair[0], pair[1]);
        t = t.replaceAll("\\bwhatsap\\b", "whatsapp").replace("whatsappp", "whatsapp");
        t = t.replaceAll("[.,!?;:]+", " ").replaceAll("\\s+", " ").trim();
        // Strip wake words EXCEPT contact names in message commands:
        // "whatsapp la milk hi message pannu" (no -ku suffix) — Milk is the
        // contact, not a wake word (v7 stripped it, parse returned null).
        // In message commands only a leading wake word is stripped.
        if (t.contains("message")) {
            t = t.replaceFirst("^(hey\\s+)?(ultron|jarvis|friday)(\\s+|$)", " ")
                    .replaceAll("\\s+", " ").trim();
        } else {
            t = t.replaceAll("(^|\\s)(hey\\s+)?(ultron|jarvis|milk|friday)(?!\\s+ku\\b)(?=$|\\s)", " ")
                    .replaceAll("\\s+", " ").trim();
        }
        return t;
    }

    /** App key if an app name appears anywhere in normalized text, else null. */
    public static String matchAppKey(String normalized) {
        String[][] apps = {
            {"instagram", "instagram", "insta", "இன்ஸ்டாகிராம்", "இன்ஸ்டகிராம்"},
            {"youtube", "youtube", "யூடியூப்", "யூட்யூப்"},
            {"whatsapp", "whatsapp", "வாட்ஸ்அப்", "வாட்ஸாப்", "வாட்சப்", "வாட்ஸ்ஆப்"},
            {"playstore", "play store", "playstore", "பிளேஸ்டோர்"},
            {"chrome", "chrome", "browser", "குரோம்"},
            {"gmail", "gmail", "ஜிமெயில்"},
            {"drive", "drive", "டிரைவ்"},
            {"maps", "maps", "மேப்ஸ்"},
            {"calculator", "calculator", "கால்குலேட்டர்"},
            {"settings", "settings", "செட்டிங்ஸ்"},
            {"camera", "camera", "கேமரா"},
        };
        String sq = squash(normalized);
        for (String[] app : apps) {
            for (int i = 1; i < app.length; i++) {
                if (normalized.contains(app[i]) || sq.contains(squash(app[i]))) {
                    return app[0];
                }
            }
        }
        return null;
    }

    private boolean openAppByKey(String key) {
        switch (key) {
            case "instagram": openApp("Instagram", "com.instagram.android", "https://www.instagram.com"); return true;
            case "youtube": openApp("YouTube", "com.google.android.youtube", "https://www.youtube.com"); return true;
            case "whatsapp": openApp("WhatsApp", "com.whatsapp", "https://www.whatsapp.com"); return true;
            case "chrome": openApp("Chrome", "com.android.chrome", "https://www.google.com"); return true;
            case "playstore": openApp("Play Store", "com.android.vending", "https://play.google.com/store"); return true;
            case "maps": openApp("Maps", "com.google.android.apps.maps", "https://maps.google.com"); return true;
            case "gmail": openApp("Gmail", "com.google.android.gm", "https://mail.google.com"); return true;
            case "drive": openApp("Drive", "com.google.android.apps.docs", "https://drive.google.com"); return true;
            case "calculator": openApp("Calculator", "com.google.android.calculator", null); return true;
            case "settings": launchExternal(new Intent(Settings.ACTION_SETTINGS), "Settings"); return true;
            case "camera": launchExternal(new Intent(MediaStore.ACTION_IMAGE_CAPTURE), "Camera"); return true;
            default: return false;
        }
    }

    /** Tappable test buttons in MainActivity. */
    public void testAction(String key) {
        // Same execution path as voice commands.
        if ("torch".equals(key)) { executeChip("torch"); return; }
        heard("கேட்டது: (button) " + key);
        executeCommand(key + " open", true);
    }

    /** v6 routing: WhatsApp/SMS FIRST. Any whatsapp keyword executes WhatsApp
     *  flow (never example text), even if name/message parse fails. */
    public static boolean isWhatsAppCommand(String t) {
        if (t == null) return false;
        String sq = squash(t);
        return t.contains("whatsapp") || sq.contains("whatsapp")
                || sq.contains("வாட்ஸ்அப்") || sq.contains("வாட்ஸாப்")
                || sq.contains("வாட்சப்") || sq.contains("வாட்ஸ்ஆப்");
    }
    public static boolean isSmsCommand(String t) {
        return t != null && (t.contains(" sms") || t.startsWith("sms"));
    }
    public static String routeFor(String raw) {
        String t = normalizeCommand(raw);
        if (isWhatsAppCommand(t)) return "whatsapp";
        if (isSmsCommand(t)) return "sms";
        String app = matchAppKey(t);
        return app != null ? app : "other";
    }
    public boolean suppressResumeRestart() {
        return externalLaunchAtMs > 0
                && System.currentTimeMillis() - externalLaunchAtMs < 5000;
    }

    public void handleCommand(String raw) { executeCommand(raw); }

    private void handleCommandInternal(String raw, boolean heardAlreadyShown) {
        String heardText = raw == null ? "" : raw.trim();
        if (!heardAlreadyShown) heard("கேட்டது: " + heardText);
        String t = normalizeCommand(heardText);
        lastRoute = routeFor(heardText);
        actionDebug("செய்தது: route=" + lastRoute);
        // FIRST: WhatsApp / SMS (before help/example/app-open branches)
        if (isWhatsAppCommand(t)) { handleMessageCommand(t, "whatsapp"); return; }
        if (isSmsCommand(t)) { handleMessageCommand(t, "sms"); return; }

        if (has(t, "bubble off", "bubble close", "பபுள் ஆஃப்", "வட்டம் மூடு")) {
            commandLoopActive = false;
            followUpsLeft = 0;
            if (listener != null) listener.onBubbleOffRequest();
            mode = MODE_IDLE;
            reply("Bubble off பண்ணிட்டேன் Jack.");
            return;
        }
        if (isStopCommand(t)) {
            stopCommandLoop(true);
            return;
        }
        if (pendingMatches != null && tryPendingSelection(t)) {
            return;
        }
        if (has(t, "bubble on", "பபுள் ஆன்")) {
            if (listener != null) listener.onBubbleOnRequest();
            reply("Bubble ON பண்றேன் Jack.");
            return;
        }
        if (handleAdvanced(heardText, t)) {
            return;
        }
        if (has(t, "selfie", "photo edu", "போட்டோ எடு")) {
            doSelfieCountdown();
            return;
        }
        String appKey = matchAppKey(t);
        if (appKey != null && openAppByKey(appKey)) {
            return;
        }
        if (has(t, "youtube")) {
            openApp("YouTube", "com.google.android.youtube", "https://www.youtube.com");
            return;
        }
        if (has(t, "whatsapp", "வாட்ஸ்அப்", "வாட்சப்")) {
            openApp("WhatsApp", "com.whatsapp", "https://www.whatsapp.com");
            return;
        }
        if (has(t, "instagram", "இன்ஸ்டாகிராம்", "insta")) {
            openApp("Instagram", "com.instagram.android", "https://www.instagram.com");
            return;
        }
        if (has(t, "chrome", "browser", "குரோம்")) {
            openApp("Chrome", "com.android.chrome", "https://www.google.com");
            return;
        }
        if (has(t, "selfie", "செல்ஃபி", "செல்பி", "photo edu", "போட்டோ எடு")) {
            doSelfieCountdown();
            return;
        }
        if (has(t, "alarm", "அலாரம்") && !numbersIn(t).isEmpty()) {
            doAlarm(t);
            return;
        }
        if (has(t, "camera", "கேமரா")) {
            try {
                launchExternal(new Intent(MediaStore.ACTION_IMAGE_CAPTURE), "Camera");
            } catch (Exception e) {
                reply("Camera திறக்க முடியல Jack.");
            }
            return;
        }
        if (has(t, "settings", "செட்டிங்ஸ்")) {
            try {
                launchExternal(new Intent(Settings.ACTION_SETTINGS), "Settings");
            } catch (Exception e) {
                reply("Settings திறக்க முடியல Jack.");
            }
            return;
        }
        if (has(t, "play store", "playstore", "பிளே ஸ்டோர்")) {
            openApp("Play Store", "com.android.vending", "https://play.google.com/store");
            return;
        }
        if (has(t, "maps", "map", "மேப்", "வழி")) {
            openApp("Maps", "com.google.android.apps.maps", "https://maps.google.com");
            return;
        }
        if (has(t, "gmail", "mail", "ஜிமெயில்", "மெயில்")) {
            openApp("Gmail", "com.google.android.gm", "https://mail.google.com");
            return;
        }
        if (has(t, "drive", "டிரைவ்")) {
            openApp("Drive", "com.google.android.apps.docs", "https://drive.google.com");
            return;
        }
        if (has(t, "calculator", "கால்குலேட்டர்")) {
            openApp("Calculator", "com.google.android.calculator", null);
            return;
        }
        if (has(t, "clock", "alarm", "அலாரம்", "கடிகாரம்")) {
            try {
                Intent i = new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
                reply("Clock திறந்துட்டேன் Jack.");
            } catch (Exception e) {
                openApp("Clock", "com.google.android.deskclock", null);
            }
            return;
        }
        if (has(t, "torch", "flash", "டார்ச்", "விளக்கு")) {
            boolean turnOn = !has(t, "off", "ஆஃப்", "அணை");
            setTorch(turnOn);
            return;
        }
        if (has(t, "volume", "sound", "சத்தம்", "வால்யூம்")) {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                if (has(t, "full", "max", "முழு", "ஃபுல்")) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC,
                            am.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                            AudioManager.FLAG_SHOW_UI);
                    reply("Volume full பண்ணிட்டேன் Jack.");
                } else if (has(t, "mute", "silent", "அமைதி", "ம்யூட்")) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, 0,
                            AudioManager.FLAG_SHOW_UI);
                    reply("Volume mute பண்ணிட்டேன் Jack.");
                } else {
                    int dir = has(t, "down", "குறை", "கம்மி")
                            ? AudioManager.ADJUST_LOWER : AudioManager.ADJUST_RAISE;
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir,
                            AudioManager.FLAG_SHOW_UI);
                    reply(dir == AudioManager.ADJUST_RAISE
                            ? "சத்தம் கூட்டிட்டேன் Jack."
                            : "சத்தம் குறைச்சுட்டேன் Jack.");
                }
            }
            return;
        }
        if (has(t, "time", "நேரம்", "மணி")) {
            String time = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date());
            reply("இப்போ நேரம் " + time + " Jack.");
            return;
        }
        if (has(t, "date", "today", "தேதி", "இன்னைக்கு")) {
            String date = new SimpleDateFormat("d MMMM yyyy, EEEE", Locale.ENGLISH)
                    .format(new Date());
            reply("இன்னைக்கு " + date + " Jack.");
            return;
        }
        if (has(t, "call", "phone pannu", "கால்", "போன் பண்ணு", "கூப்பிடு")) {
            doCall(heardText, t);
            return;
        }
        if (has(t, "quotation", "quote", "கொட்டேஷன்", "மொத்தம்")) {
            List<Double> nums = numbersIn(t);
            if (nums.size() >= 2) {
                double area = nums.get(0);
                double rate = nums.get(1);
                double total = area * rate;
                reply(String.format(Locale.US,
                        "%.0f m², rate %.0f. மொத்தம் %.0f ரூபாய். "
                                + "Advance பாதி %.0f, balance %.0f Jack.",
                        area, rate, total, total / 2, total / 2));
            } else {
                reply("Quotation-க்கு m²-ம் rate-ம் சொல்லுங்க Jack. "
                        + "உதாரணம்: quotation 100 rate 350.");
            }
            return;
        }
        if (has(t, "bag", "பை", "மெட்டீரியல்", "material", "m2", "m²")) {
            List<Double> nums = numbersIn(t);
            if (!nums.isEmpty()) {
                double area = nums.get(0);
                double kg = area * 5;
                double bags = Math.ceil(kg / 25);
                reply(String.format(Locale.US,
                        "%.0f m²-க்கு %.0f kg வேணும். அது %.0f bag Jack. "
                                + "Wastage-க்கு ஒரு bag extra வச்சுக்கோங்க.",
                        area, kg, bags));
            } else {
                reply("எத்தனை m²-னு சொல்லுங்க Jack. உதாரணம்: 50 m2 bag evlo.");
            }
            return;
        }
        if (has(t, "வணக்கம்", "hello", "hi", "ஹாய்")) {
            reply("வணக்கம் Jack, என்ன செய்யணும்?");
            return;
        }
        reply("மன்னிச்சுக்கோங்க Jack, அது இன்னும் எனக்கு தெரியாது. "
                + "YouTube open pannu, bag கணக்கு, call, time மாதிரி சொல்லி பாருங்க.");
    }

    private boolean isStopCommand(String t) {
        String s = t.trim();
        return s.equals("stop") || s.equals("நிறுத்து") || s.equals("போதும்")
                || has(s, "stop pannu", "நிறுத்து", "பேசாத", "quiet", "silent aagu");
    }

    private void doSelfieCountdown() {
        if (listener != null) listener.onReply("Selfie ready Jack...");
        speak("சரி Jack, selfie ready. மூணு...");
        speakQueued("ரெண்டு...");
        speakQueued("ஒண்ணு...");
        speakQueued("Smile Jack!");
        main.postDelayed(() -> {
            try {
                Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                i.putExtra("android.intent.extras.CAMERA_FACING", 1);
                i.putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
                i.putExtra("android.intent.extras.LENS_FACING_FRONT", 1);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
                if (listener != null) {
                    listener.onReply("Front camera திறந்துட்டேன் Jack, photo button தட்டுங்க.");
                }
            } catch (Exception e) {
                reply("Camera திறக்க முடியல Jack.");
            }
        }, 3200);
    }

    private void doAlarm(String t) {
        List<Double> nums = numbersIn(t);
        int hour = nums.get(0).intValue();
        int minute = nums.size() > 1 ? nums.get(1).intValue() : 0;
        if (has(t, "pm", "மாலை", "இரவு", "night") && hour < 12) hour += 12;
        if (hour > 23 || minute > 59) {
            reply("Alarm நேரம் சரியா சொல்லுங்க Jack. உதாரணம்: alarm 7 mani.");
            return;
        }
        try {
            Intent i = new Intent(android.provider.AlarmClock.ACTION_SET_ALARM);
            i.putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour);
            i.putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute);
            i.putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, ASSISTANT_NAME);
            i.putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            reply(String.format(Locale.US, "Alarm %d:%02d வச்சுட்டேன் Jack.",
                    hour, minute));
        } catch (Exception e) {
            reply("Alarm வைக்க முடியல Jack.");
        }
    }

    /** Launch another app without listening/TTS stealing focus back. */
    private boolean launchExternal(Intent intent, String name) {
        return tryLaunch(intent, name, false);
    }

    private boolean tryLaunch(Intent intent, String name, boolean quietFail) {
        cancelListening();
        if (tts != null) {
            try { tts.stop(); } catch (Exception ignored) { }
        }
        isSpeaking = false;
        followUpsLeft = 0;
        externalAppOpened = true;
        externalLaunchAtMs = System.currentTimeMillis();
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            ctx.startActivity(intent);
            lastLaunchError = "";
            if (listener != null) listener.onReply("செய்தது: " + name + " திறந்துட்டேன் Jack.");
            status("✅ " + name + " திறந்துட்டேன் Jack");
            // No TTS after launch: speaking/restart must not pull Ultron front.
            return true;
        } catch (Exception e) {
            lastLaunchError = e.getClass().getSimpleName() + ": "
                    + (e.getMessage() == null ? "" : e.getMessage());
            if (!quietFail) {
                externalAppOpened = false;
                if (listener != null) listener.onReply("செய்தது: " + name
                        + " திறக்க முடியல Jack. Error: " + lastLaunchError);
                status("❌ " + name + " திறக்க முடியல: " + lastLaunchError);
            }
            return false;
        }
    }

    private void openApp(String name, String pkg, String fallbackUrl) {
        Intent launch = null;
        try {
            launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        } catch (Exception ignored) {
        }
        if (launch != null) {
            launchExternal(launch, name);
            return;
        }
        if (fallbackUrl != null) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl));
            if (launchExternal(i, name)) return;
        }
        if (listener != null) listener.onReply("செய்தது: " + name
                + " திறக்க முடியல Jack. Error: " + lastLaunchError);
        status("❌ " + name + " திறக்க முடியல Jack");
    }

    private void setTorch(boolean on) {
        try {
            CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            if (cm == null || cm.getCameraIdList().length == 0) {
                reply("Torch இல்ல Jack.");
                return;
            }
            cm.setTorchMode(cm.getCameraIdList()[0], on);
            torchOn = on;
            if (listener != null) listener.onReply(on ? "செய்தது: Torch ON Jack." : "செய்தது: Torch OFF Jack.");
            speak(on ? "Torch ON Jack." : "Torch OFF Jack.");
        } catch (CameraAccessException | IllegalArgumentException e) {
            reply("Torch மாத்த முடியல Jack.");
        }
    }


    // ---------- v4 advanced features ----------
    private void dispatchPending(ContactMatch chosen) {
        if ("whatsapp".equals(pendingKind)) {
            openWhatsAppMessage(chosen, pendingMessage);
        } else if ("sms".equals(pendingKind)) {
            openSmsMessage(chosen, pendingMessage);
        } else {
            placeCall(chosen.number, chosen.name);
        }
        pendingKind = "call";
        pendingMessage = "";
    }

    /** Parse WhatsApp/SMS in any order, Tamil script or Tanglish.
     *  e.g. "whatsapp open milk ku hi message pannu" (from
     *  வாட்ஸ் அப் ஓபன் பண்ணி மில்க்குக்கு ஹாய் மெசேஜ் பண்ணு),
     *  "whatsapp la santhanam anna ku naalaikku varen nu message pannu",
     *  "santhanam anna ku whatsapp la hi message pannu" -> [name, msg] or null. */
    public static String[] parseMessageCommand(String t) {
        if (t == null) return null;
        String s = t.replace("whatsapp la", "whatsapp").replace("whatsapp-la", "whatsapp")
                .replace("whatsappla", "whatsapp").replace("-", " ").trim();
        String[] toks = s.split("\\s+");
        java.util.Set<String> filler = new java.util.HashSet<>(java.util.Arrays.asList(
                "whatsapp", "sms", "open", "la", "message", "msg"));
        // find dative marker: "ku"/"kku" token, or name token ending -kku/-ku
        int kuIdx = -1; String attachedName = null;
        for (int i = 0; i < toks.length; i++) {
            if (toks[i].equals("ku") || toks[i].equals("kku")) { kuIdx = i; break; }
            if (toks[i].length() > 4 && (toks[i].endsWith("kku") || toks[i].endsWith("annakku"))) {
                kuIdx = i; attachedName = toks[i].replaceAll("kku$", ""); break;
            }
        }
        String name, msg;
        if (kuIdx >= 0) {
            StringBuilder nb = new StringBuilder();
            for (int i = 0; i < kuIdx; i++) {
                if (!filler.contains(toks[i])) nb.append(toks[i]).append(' ');
            }
            if (attachedName != null) nb.append(attachedName);
            name = nb.toString().trim();
            StringBuilder mb = new StringBuilder();
            for (int i = kuIdx + 1; i < toks.length; i++) {
                String w = toks[i];
                if (filler.contains(w) || w.equals("pannu") || w.equals("pannunga")
                        || w.equals("anuppu") || w.equals("send") || w.equals("nu")
                        || w.equals("னு") || w.equals("என்று")) continue;
                mb.append(w).append(' ');
            }
            msg = mb.toString().trim();
        } else {
            // fallback: strip channel/verbs, first two tokens name, rest message
            StringBuilder rest = new StringBuilder();
            for (String w : toks) {
                if (filler.contains(w) || w.equals("pannu") || w.equals("anuppu")) continue;
                rest.append(w).append(' ');
            }
            String[] rt = rest.toString().trim().split("\\s+");
            if (rt.length < 2) return null;
            if (rt.length == 2) {
                // "whatsapp la milk hi message pannu" -> [milk, hi]
                return new String[]{rt[0], rt[1]};
            }
            name = rt[0] + " " + rt[1];
            StringBuilder mb = new StringBuilder();
            for (int i = 2; i < rt.length; i++) if (!rt[i].equals("nu")) mb.append(rt[i]).append(' ');
            msg = mb.toString().trim();
        }
        if (name.length() < 2 || msg.isEmpty()) return null;
        return new String[]{name, msg};
    }

    /** Arithmetic: returns result or NaN. Handles plus/minus/perukku/vagu + Tamil words. */
    public static double parseArithmetic(String t) {
        List<Double> nums = new ArrayList<>();
        Matcher m = Pattern.compile("\\d+(?:\\.\\d+)?").matcher(t);
        while (m.find()) nums.add(Double.parseDouble(m.group()));
        if (nums.size() < 2) return Double.NaN;
        double a = nums.get(0), b = nums.get(1);
        if (t.contains("plus") || t.contains("koottu") || t.contains("கூட்டு") || t.contains("+")) return a + b;
        if (t.contains("minus") || t.contains("kazhi") || t.contains("கழி") || t.contains("-")) return a - b;
        if (t.contains("perukku") || t.contains("multiply") || t.contains("பெருக்கு") || t.contains("x") || t.contains("*")) return a * b;
        if (t.contains("vagu") || t.contains("divide") || t.contains("வகு") || t.contains("/")) return b == 0 ? Double.NaN : a / b;
        return Double.NaN;
    }

    public static String extractSearchQuery(String t) {
        String s = t.replaceAll("^(google|youtube|song)\\s+", "")
                .replaceAll("\\s+(search|thedu|podu|play|pannu)$", "")
                .replaceAll("^(search|thedu)\\s+", "")
                .replaceAll("\\s+(search|thedu)(\\s+(pannu|podu))?$", "").trim();
        return s;
    }

    private void handleMessageCommand(String t, String kind) {
        String[] parsed = parseMessageCommand(t);
        if (parsed != null) {
            if (listener != null) listener.onReply("செய்தது: " + kind + " -> "
                    + parsed[0] + " : " + parsed[1]);
            resolveContact(parsed[0], kind, parsed[1]);
            return;
        }
        // Parse failed (no name/message): STILL go to WhatsApp/SMS.
        String msg = extractLooseMessage(t);
        if ("whatsapp".equals(kind)) {
            if (listener != null) listener.onReply("செய்தது: WhatsApp திறக்குறேன் Jack"
                    + (msg.isEmpty() ? "." : ", message: " + msg));
            openWhatsAppFallback(msg);
        } else {
            if (listener != null) listener.onReply("செய்தது: SMS திறக்குறேன் Jack.");
            openShareMessage("sms", msg);
        }
    }

    private static String extractLooseMessage(String t) {
        String s = t.replace("whatsapp", " ").replace("sms", " ")
                .replace("open", " ").replace("message", " ")
                .replace("pannu", " ").replace("anuppu", " ")
                .replaceAll("\\s+", " ").trim();
        return s.length() >= 2 ? s : "";
    }

    private boolean handleAdvanced(String heardText, String t) {
        // Help
        if (has(t, "enna panna mudiyum", "என்ன பண்ண முடியும்", "help", "features", "என்ன செய்வ")) {
            reply("Jack, நான் " + ASSISTANT_NAME + ". App open, call, WhatsApp message, "
                    + "SMS, reminder, note, Google/YouTube search, song, battery, brightness, "
                    + "torch, volume, selfie, alarm, bag கணக்கு, quotation, caption, கணக்கு "
                    + "எல்லாம் பண்ணுவேன். கீழ இருக்குற button தட்டியும் பாக்கலாம்.");
            return true;
        }
        if (isWhatsAppCommand(t)) { handleMessageCommand(t, "whatsapp"); return true; }
        if (isSmsCommand(t)) { handleMessageCommand(t, "sms"); return true; }
        // Reminder
        if (has(t, "reminder", "ஞாபகம்", "nyabagam")) {
            doReminder(t);
            return true;
        }
        // Notes
        if (has(t, "note sollu", "note read", "note kaattu", "குறிப்பு சொல்லு")
                || (t.contains("note") && has(t, "sollu", "read", "kaattu"))) {
            String notes = prefs().getString(KEY_NOTES, "");
            reply(notes == null || notes.trim().isEmpty()
                    ? "Note எதுவும் இல்ல Jack. 'note save pannu'னு சொல்லி save பண்ணுங்க."
                    : "உங்க note Jack: " + notes.replace("\n", ". "));
            return true;
        }
        if (t.contains("note")) {
            String note = t.replaceAll(".*note\\s+(save\\s+)?(pannu\\s+)?", "")
                    .replaceAll("^note\\s+", "").trim();
            if (note.length() < 2) {
                reply("என்ன note save பண்ணணும் Jack?");
                return true;
            }
            String old = prefs().getString(KEY_NOTES, "");
            prefs().edit().putString(KEY_NOTES,
                    (old == null || old.isEmpty() ? "" : old + "\n") + note).apply();
            reply("Note save பண்ணிட்டேன் Jack: " + note);
            return true;
        }
        // Battery
        if (has(t, "battery", "charge evlo", "சார்ஜ்")) {
            BatteryManager bm = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
            int level = bm == null ? -1
                    : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            Intent batt = ctx.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            boolean charging = batt != null && batt.getIntExtra(
                    BatteryManager.EXTRA_PLUGGED, 0) != 0;
            reply(level >= 0
                    ? "Battery " + level + " percent Jack" + (charging ? ", charge ஆகிட்டு இருக்கு." : ".")
                    : "Battery தெரியல Jack.");
            return true;
        }
        // Brightness
        if (has(t, "brightness")) {
            doBrightness(has(t, "down", "குறை", "kammi") ? -51 : 51);
            return true;
        }
        // Connectivity settings
        if (has(t, "wifi")) {
            launchExternal(new Intent(Settings.ACTION_WIFI_SETTINGS), "WiFi settings");
            return true;
        }
        if (has(t, "bluetooth")) {
            launchExternal(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth settings");
            return true;
        }
        if (has(t, "data settings", "mobile data", "network settings")) {
            launchExternal(new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS), "Data settings");
            return true;
        }
        // Caption
        if (has(t, "caption")) {
            doCaption(t);
            return true;
        }
        // Song / YouTube search (before plain YouTube open)
        if (has(t, "song", "paattu", "பாடல்") || (t.contains("youtube") && has(t, "search", "podu", "play"))) {
            String q = extractSearchQuery(t.replace("youtube", "").trim());
            if (q.isEmpty()) q = "tamil songs";
            if (!q.toLowerCase(Locale.ROOT).contains("song")) q = q + " song";
            launchExternal(new Intent(Intent.ACTION_VIEW, Uri.parse(
                    "https://www.youtube.com/results?search_query=" + Uri.encode(q))), "YouTube");
            return true;
        }
        // Google search
        if (has(t, "google") || (has(t, "search") && !t.contains("youtube"))) {
            String q = extractSearchQuery(t);
            if (q.isEmpty()) {
                reply("என்ன search பண்ணணும் Jack?");
                return true;
            }
            launchExternal(new Intent(Intent.ACTION_VIEW, Uri.parse(
                    "https://www.google.com/search?q=" + Uri.encode(q))), "Google search");
            return true;
        }
        // Arithmetic calculator
        if (has(t, "plus", "minus", "perukku", "multiply", "vagu", "divide",
                "koottu", "kazhi", "கூட்டு", "கழி", "பெருக்கு", "வகு")) {
            double result = parseArithmetic(t);
            if (!Double.isNaN(result)) {
                String out = result == Math.floor(result)
                        ? String.valueOf((long) result)
                        : String.format(Locale.US, "%.2f", result);
                reply("பதில் " + out + " Jack.");
                return true;
            }
        }
        return false;
    }

    private void resolveContact(String query, String kind, String message) {
        if (checkPerm(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            if (listener != null) listener.onNeedPermissions();
            if ("whatsapp".equals(kind)) { openWhatsAppFallback(message); return; }
            if ("sms".equals(kind)) { openShareMessage("sms", message); return; }
            reply("Jack, contact permission இல்ல. Permission Allow குடுத்துட்டு மறுபடி சொல்லுங்க.");
            return;
        }
        List<ContactMatch> matches = findMatches(query);
        if (matches.isEmpty()) {
            List<ContactMatch> closest = closestNames(query, 3);
            if (closest.isEmpty()) {
                if (("whatsapp".equals(kind) || "sms".equals(kind))
                        && message != null && !message.trim().isEmpty()) {
                    // Something must happen: open share/send with text ready.
                    if (listener != null) listener.onReply("செய்தது: '" + query
                            + "' contact-ல இல்ல Jack. Message ready பண்ணி "
                            + ("whatsapp".equals(kind) ? "WhatsApp" : "SMS")
                            + " திறந்துட்டேன், யாருக்குனு நீங்க select பண்ணுங்க.");
                    speak("Jack, அந்த பேர் contact-ல இல்ல. Message ready, யாருக்குனு select பண்ணுங்க.");
                    openShareMessage(kind, message);
                } else {
                    reply("Jack, '" + query + "' அந்த பேர் contact-ல இல்ல.");
                }
            } else if ("whatsapp".equals(kind) || "sms".equals(kind)) {
                if (listener != null) listener.onReply("செய்தது: '" + query
                        + "' exact contact இல்ல Jack. Message ready-யோட "
                        + ("whatsapp".equals(kind) ? "WhatsApp" : "SMS")
                        + " திறந்துட்டேன், யாருக்குனு select பண்ணுங்க.");
                if ("whatsapp".equals(kind)) openWhatsAppFallback(message);
                else openShareMessage("sms", message);
            } else {
                pendingMatches = closest;
                pendingKind = kind;
                pendingMessage = message;
                StringBuilder sb = new StringBuilder("Jack, அந்த பேர் இல்ல. இதுல யாரு? ");
                for (int i = 0; i < closest.size(); i++) {
                    sb.append(i + 1).append(". ").append(closest.get(i).name).append("  ");
                }
                reply(sb.toString());
            }
            return;
        }
        ContactMatch top = matches.get(0);
        List<ContactMatch> distinct = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (ContactMatch m : matches) {
            if (names.add(normalize(m.name))) distinct.add(m);
            if (distinct.size() >= 3) break;
        }
        if (distinct.size() > 1 && distinct.get(1).score >= top.score - 8 && top.score < 100) {
            pendingMatches = distinct;
            pendingKind = kind;
            pendingMessage = message;
            StringBuilder sb = new StringBuilder("Jack, எந்த பேருக்கு அனுப்பணும்? ");
            for (int i = 0; i < distinct.size(); i++) {
                sb.append(i + 1).append(". ").append(distinct.get(i).name).append("  ");
            }
            sb.append("Number சொல்லுங்க.");
            reply(sb.toString());
            return;
        }
        pendingKind = kind;
        pendingMessage = message;
        dispatchPending(top);
    }

    private String intlNumber(String number) {
        String d = number.replaceAll("[^0-9]", "");
        if (d.length() == 10) d = "91" + d;
        if (d.startsWith("0") && d.length() == 11) d = "91" + d.substring(1);
        return d;
    }

    private void openWhatsAppMessage(ContactMatch c, String message) {
        String num = intlNumber(c.number);
        String text = message == null ? "" : message;
        if (listener != null) listener.onReply("செய்தது: WhatsApp-ல " + c.name
                + "-க்கு message ready Jack. Send button தட்டுங்க.");
        // Fallback chain, each quiet on failure except last.
        if (tryLaunch(new Intent(Intent.ACTION_VIEW, Uri.parse(
                "https://wa.me/" + num + "?text=" + Uri.encode(text))),
                "WhatsApp", true)) return;
        if (tryLaunch(new Intent(Intent.ACTION_VIEW, Uri.parse(
                "whatsapp://send?phone=" + num + "&text=" + Uri.encode(text))),
                "WhatsApp", true)) return;
        openWhatsAppFallback(text);
    }

    /** Always lands in WhatsApp (or store/web) — never stays in Ultron. */
    public void openWhatsAppFallback(String message) {
        String text = message == null ? "" : message;
        if (!text.isEmpty()) {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.setPackage("com.whatsapp");
            send.putExtra(Intent.EXTRA_TEXT, text);
            if (tryLaunch(send, "WhatsApp", true)) return;
            if (tryLaunch(new Intent(Intent.ACTION_VIEW, Uri.parse(
                    "https://wa.me/?text=" + Uri.encode(text))),
                    "WhatsApp", true)) return;
        }
        Intent launch = null;
        try { launch = ctx.getPackageManager().getLaunchIntentForPackage("com.whatsapp"); }
        catch (Exception ignored) { }
        if (launch != null && tryLaunch(launch, "WhatsApp", true)) return;
        if (tryLaunch(new Intent(Intent.ACTION_VIEW, Uri.parse(
                "market://details?id=com.whatsapp")), "WhatsApp", true)) return;
        tryLaunch(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.whatsapp.com")), "WhatsApp", false);
    }

    private void openSmsMessage(ContactMatch c, String message) {
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + c.number));
        i.putExtra("sms_body", message);
        if (listener != null) listener.onReply("செய்தது: SMS ready Jack, Send தட்டுங்க.");
        launchExternal(i, "SMS");
    }

    private void openShareMessage(String kind, String message) {
        if ("whatsapp".equals(kind)) { openWhatsAppFallback(message); return; }
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"));
        i.putExtra("sms_body", message == null ? "" : message);
        launchExternal(i, "SMS");
    }

    private void doReminder(String t) {
        List<Double> nums = numbersIn(t);
        String text = t.replaceAll(".*reminder\\s+", "")
                .replaceAll("\\b\\d+(?::\\d+)?\\s*(mani|மணி)?\\b", "")
                .replaceAll("\\s+", " ").trim();
        if (text.length() < 2) text = "Reminder Jack";
        String old = prefs().getString(KEY_NOTES, "");
        prefs().edit().putString(KEY_NOTES,
                (old == null || old.isEmpty() ? "" : old + "\n") + "Reminder: " + text).apply();
        if (nums.isEmpty()) {
            reply("Reminder note save பண்ணிட்டேன் Jack: " + text
                    + ". நேரம் சொன்னா alarm-ம் வைப்பேன்.");
            return;
        }
        int hour = nums.get(0).intValue();
        int minute = nums.size() > 1 ? nums.get(1).intValue() : 0;
        if (has(t, "pm", "மாலை", "இரவு", "night") && hour < 12) hour += 12;
        try {
            Intent i = new Intent(android.provider.AlarmClock.ACTION_SET_ALARM);
            i.putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour);
            i.putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute);
            i.putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, text);
            i.putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false);
            launchExternal(i, "Reminder");
        } catch (Exception e) {
            reply("Reminder save பண்ணிட்டேன் Jack, alarm வைக்க முடியல.");
        }
    }

    private void doBrightness(int delta) {
        if (!Settings.System.canWrite(ctx)) {
            reply("Jack, brightness மாத்த permission வேணும். Settings திறக்கும், "
                    + ASSISTANT_NAME + "-க்கு Allow குடுத்துட்டு மறுபடி சொல்லுங்க.");
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:" + ctx.getPackageName()));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
            } catch (Exception ignored) { }
            return;
        }
        try {
            int cur = Settings.System.getInt(ctx.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, 128);
            int next = Math.max(10, Math.min(255, cur + delta));
            Settings.System.putInt(ctx.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(ctx.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, next);
            reply(delta > 0 ? "Brightness கூட்டிட்டேன் Jack." : "Brightness குறைச்சுட்டேன் Jack.");
        } catch (Exception e) {
            reply("Brightness மாத்த முடியல Jack.");
        }
    }

    private void doCaption(String t) {
        String topic = t.replaceAll(".*caption\\s*", "")
                .replaceAll("(ready|pannu|kudu|குடு)\\s*$", "").trim();
        if (topic.length() < 3) topic = "thermoplastic road marking work";
        String caption = "🚧 " + topic + " 🚧\n"
                + "Thiruvallur Road Marking Works\n"
                + "சாலை பாதுகாப்புக்கு தரமான thermoplastic marking!\n"
                + "📞 Call / WhatsApp: 76398 77589\n"
                + "#RoadMarking #ThermoplasticMarking #Thiruvallur #TamilNadu "
                + "#RoadSafety #LaneMarking #ZebraCrossing";
        try {
            ClipboardManager cm = (ClipboardManager)
                    ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("caption", caption));
        } catch (Exception ignored) { }
        if (listener != null) listener.onReply("Caption ready Jack (copy ஆயிடுச்சு):\n" + caption);
        speak("Caption ready Jack, copy பண்ணிட்டேன். Share பண்ணலாமா?");
        try {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, caption);
            Intent chooser = Intent.createChooser(share, "Caption share");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            main.postDelayed(() -> {
                try { ctx.startActivity(chooser); } catch (Exception ignored) { }
            }, 1200);
        } catch (Exception ignored) { }
    }

    // ---------- Call by name ----------
    public int contactCount() {
        if (checkPerm(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            return -1;
        }
        return loadContacts().size();
    }

    private List<ContactMatch> loadContacts() {
        List<ContactMatch> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Cursor cursor = null;
        try {
            cursor = ctx.getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER},
                    null, null,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    String name = cursor.getString(0);
                    String number = cursor.getString(1);
                    if (name == null || number == null) continue;
                    String key = normalize(name) + "|"
                            + number.replaceAll("[^0-9]", "");
                    if (seen.add(key)) out.add(new ContactMatch(name.trim(), number.trim()));
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return out;
    }

    private void doCall(String heardText, String lower) {
        String digits = heardText.replaceAll("[^0-9+]", "");
        if (digits.replace("+", "").length() >= 10) {
            placeCall(digits, null);
            return;
        }
        if (checkPerm(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            if (listener != null) listener.onNeedPermissions();
            reply("Jack, contact பாக்க permission இல்ல. Permission button தட்டி "
                    + "Contact Allow குடுங்க, அப்புறம் பேர் சொல்லி call பண்ணலாம்.");
            return;
        }
        String query = extractCallName(lower);
        if (query.length() < 2) {
            reply("யாருக்கு call பண்ணணும் Jack? பேர் சொல்லுங்க. "
                    + "உதாரணம்: Santhanam anna-ku call pannu.");
            return;
        }
        List<ContactMatch> matches = findMatches(query);
        if (matches.isEmpty()) {
            List<ContactMatch> closest = closestNames(query, 3);
            StringBuilder sb = new StringBuilder();
            sb.append("Jack, '").append(query)
                    .append("' அந்த பேர் contact-ல இல்ல.");
            if (!closest.isEmpty()) {
                sb.append(" இதுல யாராவதா: ");
                for (int i = 0; i < closest.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(closest.get(i).name);
                }
                sb.append("?");
                pendingMatches = closest;
            }
            reply(sb.toString());
            return;
        }
        ContactMatch top = matches.get(0);
        // ambiguous: another different name with nearly same score
        List<ContactMatch> distinct = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (ContactMatch m : matches) {
            if (names.add(normalize(m.name))) distinct.add(m);
            if (distinct.size() >= 3) break;
        }
        if (distinct.size() > 1 && distinct.get(1).score >= top.score - 8
                && top.score < 100) {
            pendingMatches = distinct;
            StringBuilder sb = new StringBuilder("Jack, எந்த பேருக்கு call பண்ணணும்? ");
            for (int i = 0; i < distinct.size(); i++) {
                sb.append(i + 1).append(". ").append(distinct.get(i).name).append("  ");
            }
            sb.append("Number சொல்லுங்க, அல்லது பேர் சொல்லுங்க.");
            reply(sb.toString());
            return;
        }
        pendingMatches = null;
        placeCall(top.number, top.name);
    }

    private boolean tryPendingSelection(String t) {
        List<ContactMatch> options = pendingMatches;
        if (options == null || options.isEmpty()) return false;
        // number selection: 1 / 2 / 3, முதல் / ரெண்டாவது / மூணாவது
        int idx = -1;
        List<Double> nums = numbersIn(t);
        if (!nums.isEmpty() && nums.get(0) >= 1 && nums.get(0) <= options.size()
                && t.replaceAll("[0-9.\\s]", "").length() <= 4) {
            idx = nums.get(0).intValue() - 1;
        } else if (has(t, "முதல்", "first", "onnu", "ஒண்ணு")) {
            idx = 0;
        } else if (has(t, "ரெண்டாவது", "இரண்டாவது", "second", "rendu", "ரெண்டு")) {
            idx = 1;
        } else if (has(t, "மூணாவது", "மூன்றாவது", "third", "moonu", "மூணு")) {
            idx = 2;
        }
        if (idx >= 0 && idx < options.size()) {
            ContactMatch chosen = options.get(idx);
            pendingMatches = null;
            dispatchPending(chosen);
            return true;
        }
        // name selection
        for (ContactMatch m : options) {
            if (scoreName(t, m.name) >= 70) {
                pendingMatches = null;
                dispatchPending(m);
                return true;
            }
        }
        return false;
    }

    private void placeCall(String number, String name) {
        try {
            Intent call;
            if (checkPerm(Manifest.permission.CALL_PHONE)
                    == PackageManager.PERMISSION_GRANTED) {
                call = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + number));
            } else {
                if (listener != null) listener.onNeedPermissions();
                call = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number));
            }
            call.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(call);
            reply(name != null
                    ? name + "-க்கு call போடுறேன் Jack."
                    : "Call போடுறேன் Jack.");
        } catch (Exception e) {
            reply("Call போட முடியல Jack.");
        }
    }

    private String extractCallName(String lower) {
        Set<String> stop = new HashSet<>();
        Collections.addAll(stop, "call", "phone", "pannu", "pannunga", "please",
                "ku", "kku", "sir", "jarvis", "milk", "ultron", "friday",
                "கால்", "போன்", "பண்ணு", "பண்ணுங்க", "கூப்பிடு", "க்கு", "கு",
                "ஜார்விஸ்", "மில்க்", "ஜார்விஸ", "மில்க", "சார்", "jack", "ஜாக்");
        StringBuilder sb = new StringBuilder();
        for (String token : lower.split("[\\s,.-]+")) {
            String tok = token.trim();
            if (tok.isEmpty() || stop.contains(tok)) continue;
            // strip Tamil dative suffix stuck to name: சந்தானமுக்கு -> சந்தானம்
            if (tok.endsWith("க்கு") && tok.length() > 4) {
                tok = tok.substring(0, tok.length() - 3);
            } else if (tok.endsWith("கு") && tok.length() > 4) {
                tok = tok.substring(0, tok.length() - 2);
            }
            if (stop.contains(tok)) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(tok);
        }
        return sb.toString().trim();
    }

    private List<ContactMatch> findMatches(String query) {
        List<ContactMatch> scored = new ArrayList<>();
        for (ContactMatch c : loadContacts()) {
            c.score = scoreName(query, c.name);
            if (c.score >= 55) scored.add(c);
        }
        Collections.sort(scored, (a, b) -> b.score - a.score);
        return scored;
    }

    private List<ContactMatch> closestNames(String query, int limit) {
        List<ContactMatch> scored = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (ContactMatch c : loadContacts()) {
            c.score = scoreName(query, c.name);
            if (c.score >= 30 && names.add(normalize(c.name))) scored.add(c);
        }
        Collections.sort(scored, (a, b) -> b.score - a.score);
        return scored.size() > limit ? scored.subList(0, limit) : scored;
    }

    private int scoreName(String query, String name) {
        String q = normalize(query);
        String n = normalize(name);
        if (q.isEmpty() || n.isEmpty()) return 0;
        if (q.equals(n)) return 100;
        int best = 0;
        if (n.startsWith(q)) best = Math.max(best, 92);
        if (q.startsWith(n)) best = Math.max(best, 88);
        if (n.contains(q)) best = Math.max(best, 84);
        if (q.contains(n)) best = Math.max(best, 80);
        // token match (query tokens vs name tokens)
        String[] qTokens = transliterate(query.toLowerCase(Locale.ROOT))
                .split("[^a-z0-9]+");
        String[] nTokens = transliterate(name.toLowerCase(Locale.ROOT))
                .split("[^a-z0-9]+");
        for (String qt : qTokens) {
            if (qt.length() < 2) continue;
            for (String nt : nTokens) {
                if (nt.length() < 2) continue;
                if (qt.equals(nt)) best = Math.max(best, 90);
                else if (nt.startsWith(qt) || qt.startsWith(nt)) {
                    best = Math.max(best, 78);
                } else if (nt.contains(qt) || qt.contains(nt)) {
                    best = Math.max(best, 72);
                }
            }
        }
        // consonant skeleton (handles Tamil speech vs English contact names)
        String qs = skeleton(query);
        String ns = skeleton(name);
        if (!qs.isEmpty() && !ns.isEmpty()) {
            if (qs.equals(ns)) best = Math.max(best, 86);
            else if (ns.startsWith(qs) || qs.startsWith(ns)) best = Math.max(best, 76);
            else if (ns.contains(qs) || qs.contains(ns)) best = Math.max(best, 68);
            // per-token skeleton
            for (String qt : qTokens) {
                String qts = skeleton(qt);
                if (qts.length() < 2) continue;
                for (String nt : nTokens) {
                    String nts = skeleton(nt);
                    if (qts.equals(nts)) best = Math.max(best, 84);
                    else if (nts.startsWith(qts) || qts.startsWith(nts)) {
                        best = Math.max(best, 70);
                    }
                }
            }
        }
        // edit-distance similarity
        double sim = similarity(q, n);
        if (sim >= 0.85) best = Math.max(best, 82);
        else if (sim >= 0.75) best = Math.max(best, 70);
        else if (sim >= 0.65) best = Math.max(best, 58);
        else if (sim >= 0.55) best = Math.max(best, 45);
        else if (sim >= 0.45) best = Math.max(best, 35);
        return best;
    }

    private double similarity(String a, String b) {
        int max = Math.max(a.length(), b.length());
        if (max == 0) return 1;
        return 1.0 - (double) levenshtein(a, b) / max;
    }

    private int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost);
            }
            int[] tmp = prev; prev = cur; cur = tmp;
        }
        return prev[b.length()];
    }

    /** Normalize for matching: transliterate Tamil, lowercase, strip punctuation. */
    static String normalize(String s) {
        if (s == null) return "";
        return transliterate(s.toLowerCase(Locale.ROOT))
                .replaceAll("[^a-z0-9]", "");
    }

    static String skeleton(String s) {
        String t = normalize(s);
        t = t.replace("ph", "f").replace("th", "t").replace("dh", "d")
                .replace("bh", "b").replace("gh", "g").replace("kh", "k")
                .replace("zh", "l").replace("sh", "s").replace("ch", "s")
                .replace("ng", "n").replace("ny", "n").replace("aa", "a")
                .replace("ee", "i").replace("oo", "u");
        t = t.replaceAll("[aeiou]", "");
        t = t.replaceAll("(.)\\1+", "$1");
        return t;
    }

    /** Basic Tamil -> Latin transliteration for name matching. */
    static String transliterate(String s) {
        if (s == null) return "";
        Map<Character, String> vowels = new HashMap<>();
        vowels.put('அ', "a"); vowels.put('ஆ', "aa"); vowels.put('இ', "i");
        vowels.put('ஈ', "ee"); vowels.put('உ', "u"); vowels.put('ஊ', "oo");
        vowels.put('எ', "e"); vowels.put('ஏ', "ae"); vowels.put('ஐ', "ai");
        vowels.put('ஒ', "o"); vowels.put('ஓ', "oo"); vowels.put('ஔ', "au");
        vowels.put('ஃ', "h");
        Map<Character, String> consonants = new HashMap<>();
        consonants.put('க', "k"); consonants.put('ங', "ng");
        consonants.put('ச', "s"); consonants.put('ஞ', "ny");
        consonants.put('ட', "t"); consonants.put('ண', "n");
        consonants.put('த', "th"); consonants.put('ந', "n");
        consonants.put('ப', "p"); consonants.put('ம', "m");
        consonants.put('ய', "y"); consonants.put('ர', "r");
        consonants.put('ல', "l"); consonants.put('வ', "v");
        consonants.put('ழ', "zh"); consonants.put('ள', "l");
        consonants.put('ற', "r"); consonants.put('ன', "n");
        consonants.put('ஜ', "j"); consonants.put('ஷ', "sh");
        consonants.put('ஸ', "s"); consonants.put('ஹ', "h");
        Map<Character, String> signs = new HashMap<>();
        signs.put('ா', "aa"); signs.put('ி', "i"); signs.put('ீ', "ee");
        signs.put('ு', "u"); signs.put('ூ', "oo"); signs.put('ெ', "e");
        signs.put('ே', "ae"); signs.put('ை', "ai"); signs.put('ொ', "o");
        signs.put('ோ', "oo"); signs.put('ௌ', "au");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (consonants.containsKey(c)) {
                // க்ஷ = ksh
                if (c == 'க' && i + 2 < s.length()
                        && s.charAt(i + 1) == '்' && s.charAt(i + 2) == 'ஷ') {
                    out.append("ksh");
                    i += 2;
                    if (i + 1 < s.length() && signs.containsKey(s.charAt(i + 1))) {
                        out.append(signs.get(s.charAt(++i)));
                    } else if (i + 1 < s.length() && s.charAt(i + 1) == '்') {
                        i++;
                    } else {
                        out.append('a');
                    }
                    continue;
                }
                out.append(consonants.get(c));
                if (i + 1 < s.length() && signs.containsKey(s.charAt(i + 1))) {
                    out.append(signs.get(s.charAt(++i)));
                } else if (i + 1 < s.length() && s.charAt(i + 1) == '்') {
                    i++; // pulli: no inherent vowel
                } else {
                    out.append('a');
                }
            } else if (vowels.containsKey(c)) {
                out.append(vowels.get(c));
            } else if (signs.containsKey(c)) {
                out.append(signs.get(c));
            } else if (c == '்') {
                // stray pulli, skip
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
