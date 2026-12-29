package com.meyer.unified;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.util.ArrayList;

/** Native speech-to-text for scenario voice replies (Android WebView has
 *  no SpeechRecognition). JS: MeyerSpeech.start() ->
 *  window.__scenarioVoiceResult(textOrEmpty). */
public class MeyerSpeech {
    private final Activity activity;
    private final WebView webView;
    private SpeechRecognizer recognizer;

    public MeyerSpeech(Activity activity, WebView webView) {
        this.activity = activity;
        this.webView = webView;
    }

    private void result(final String text) {
        webView.post(new Runnable() {
            @Override public void run() {
                webView.evaluateJavascript(
                    "window.__scenarioVoiceResult&&__scenarioVoiceResult("
                        + org.json.JSONObject.quote(text == null ? "" : text) + ")", null);
            }
        });
    }

    @JavascriptInterface public void start() {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                if (activity.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    activity.requestPermissions(
                        new String[]{android.Manifest.permission.RECORD_AUDIO}, 77);
                    result("");
                    return;
                }
                if (!SpeechRecognizer.isRecognitionAvailable(activity)) { result(""); return; }
                if (recognizer != null) { try { recognizer.destroy(); } catch (Exception ignored) {} }
                recognizer = SpeechRecognizer.createSpeechRecognizer(activity);
                recognizer.setRecognitionListener(new RecognitionListener() {
                    public void onReadyForSpeech(Bundle p) {}
                    public void onBeginningOfSpeech() {}
                    public void onRmsChanged(float v) {}
                    public void onBufferReceived(byte[] b) {}
                    public void onEndOfSpeech() {}
                    public void onError(int e) { result(""); }
                    public void onResults(Bundle b) {
                        ArrayList<String> m = b.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION);
                        result(m != null && !m.isEmpty() ? m.get(0) : "");
                    }
                    public void onPartialResults(Bundle b) {}
                    public void onEvent(int t, Bundle p) {}
                });
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
                i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                try { recognizer.startListening(i); } catch (Exception e) { result(""); }
            }
        });
    }

    public void shutdown() {
        if (recognizer != null) { try { recognizer.destroy(); } catch (Exception ignored) {} recognizer = null; }
    }
}
