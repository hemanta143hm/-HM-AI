from pathlib import Path

p = Path("android/app/src/main/java/com/hemanta/hmai/MainActivity.java")
s = p.read_text()

if "private volatile String hmPendingSpeech;" not in s:
    s = s.replace(
        "private volatile boolean hmTtsReady = false;",
        """private volatile boolean hmTtsReady = false;
private volatile String hmPendingSpeech;
private volatile String hmPendingLanguage;"""
    )

# Flush pending speech after TTS initialization.
s = s.replace(
    "hmTtsReady = true;\n                hmTts.setLanguage(Locale.forLanguageTag(\"hi-IN\"));",
    """hmTts.setLanguage(Locale.forLanguageTag("hi-IN"));
                hmTtsReady = true;

                String queued = hmPendingSpeech;
                String queuedLanguage = hmPendingLanguage;
                hmPendingSpeech = null;
                hmPendingLanguage = null;

                if (queued != null) {
                    speakNativeNow(queued, queuedLanguage);
                }"""
)

start = s.index("    private class HMVoiceBridge {")
end = s.index("    private void loadHMInterface()", start)

replacement = r'''    private void speakNativeNow(String text, String language) {
        if (hmTts == null || !hmTtsReady || text == null) return;

        Locale locale = Locale.forLanguageTag(
            language == null ? "hi-IN" : language
        );

        int result = hmTts.setLanguage(locale);

        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED) {
            result = hmTts.setLanguage(Locale.US);
        }

        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED) {
            runOnUiThread(() -> {
                if (webView != null) {
                    webView.evaluateJavascript(
                        "if(window.hmNativeSpeechError)window.hmNativeSpeechError();",
                        null
                    );
                }
            });
            return;
        }

        hmTts.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "HM_AI_REPLY"
        );
    }

    private class HMVoiceBridge {
        @JavascriptInterface
        public void speak(String text, String language) {
            if (text == null || text.trim().isEmpty()) return;

            runOnUiThread(() -> {
                if (!hmTtsReady || hmTts == null) {
                    hmPendingSpeech = text;
                    hmPendingLanguage = language;
                    return;
                }

                speakNativeNow(text, language);
            });
        }

        @JavascriptInterface
        public boolean isReady() {
            return hmTtsReady;
        }
    }

'''
s = s[:start] + replacement + s[end:]
p.write_text(s)

# Make JavaScript use native TTS even while it is initializing.
p = Path("index.html")
s = p.read_text()

old = """ if(window.HMNativeVoice && window.HMNativeVoice.isReady()){
  speaking = true;
  document.getElementById('core').classList.add('talking');
  setVoiceStatus('ANDROID VOICE SPEAKING');
  window.HMNativeVoice.speak(clean, isHindi ? 'hi-IN' : 'en-IN');
  return;
 }"""

new = """ if(window.HMNativeVoice &&
    typeof window.HMNativeVoice.speak === 'function'){
  speaking = true;
  document.getElementById('core').classList.add('talking');
  setVoiceStatus('ANDROID VOICE QUEUED');
  window.HMNativeVoice.speak(clean, isHindi ? 'hi-IN' : 'en-IN');
  return;
 }"""

if old not in s:
    raise SystemExit("JavaScript voice block not found. No frontend change made.")

s = s.replace(old, new, 1)
p.write_text(s)

print("HM Android voice queue patch applied.")
