package com.meyer.unified;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.util.Locale;

/**
 * Native Android TTS bridge for the Meyer Life books reader (books.js).
 * WebView speechSynthesis is unreliable/absent on many Android WebViews,
 * so books.js prefers window.MeyerTTS when present and falls back to
 * Web Speech API in a desktop browser.
 *
 * Register in MainActivity.onCreate (next to the other bridges):
 *   webView.addJavascriptInterface(new MeyerTts(this, webView), "MeyerTTS");
 * And release in onDestroy:  if (meyerTts != null) meyerTts.shutdown();
 *
 * JS contract (books.js):
 *   MeyerTTS.speak(text, lang /*"ar-EG"|"en-US"*\/, rate /*float*\/, utteranceId)
 *   MeyerTTS.pause() / MeyerTTS.resume() / MeyerTTS.stop() / MeyerTTS.isReady()
 *   Callbacks into JS: MeyerBooksTts.onDone(id) / MeyerBooksTts.onError(id)
 * Pause note: Android TTS has no true pause; pause() stops the current
 * utterance and resume() re-speaks it from its start (sentence-sized
 * chunks from books.js, so at most one sentence repeats).
 * No manifest permission needed. Arabic voice quality depends on the
 * device TTS engine (Google TTS ar-EG if installed); if the language is
 * missing, onError fires and books.js moves on — surface that in UI copy.
 */
public class MeyerTts {
    private final WebView webView;
    private TextToSpeech tts;
    private volatile boolean ready = false;
    private String lastText, lastLang, lastId;
    private float lastRate = 1f;
    private volatile boolean paused = false;

    public MeyerTts(Context ctx, WebView webView) {
        this.webView = webView;
        tts = new TextToSpeech(ctx.getApplicationContext(), new TextToSpeech.OnInitListener() {
            @Override public void onInit(int status) {
                ready = (status == TextToSpeech.SUCCESS);
                if (ready) {
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String id) {}
                        @Override public void onDone(String id) { if (!paused) callback("onDone", id); }
                        @Override public void onError(String id) { if (!paused) callback("onError", id); }
                    });
                }
            }
        });
    }

    private void callback(final String fn, final String id) {
        webView.post(new Runnable() {
            @Override public void run() {
                webView.evaluateJavascript(
                    "window.MeyerBooksTts&&MeyerBooksTts." + fn + "('" + id + "')", null);
            }
        });
    }

    @JavascriptInterface public boolean isReady() { return ready; }

    @JavascriptInterface public void speak(String text, String lang, float rate, String id) {
        lastText = text; lastLang = lang; lastRate = rate; lastId = id; paused = false;
        if (!ready || text == null || text.trim().isEmpty()) { callback("onError", id); return; }
        Locale loc = "ar-EG".equals(lang) ? new Locale("ar", "EG") : Locale.US;
        int r = tts.setLanguage(loc);
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            // fall back to generic Arabic / default voice rather than silence
            r = tts.setLanguage("ar-EG".equals(lang) ? new Locale("ar") : Locale.ENGLISH);
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                callback("onError", id); return;
            }
        }
        tts.setSpeechRate(rate > 0 ? rate : 1f);
        Bundle params = new Bundle();
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id);
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, id) == TextToSpeech.ERROR) callback("onError", id);
    }

    @JavascriptInterface public void pause() {
        paused = true;
        if (tts != null) tts.stop();
    }

    @JavascriptInterface public void resume() {
        if (paused && lastText != null) speak(lastText, lastLang, lastRate, lastId);
        paused = false;
    }

    @JavascriptInterface public void stop() {
        paused = false; lastText = null;
        if (tts != null) tts.stop();
    }

    public void shutdown() {
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; ready = false; }
    }
}
