package com.hemanta.hmai;

// HM_WAKE_V1: "hello sir" wakes once, "stop" puts it back to sleep
final class HMWake {
    static volatile boolean awake;

    /** null = ignore, "" = just woke up, otherwise the command to run. */
    static String filter(String heard) {
        String t = heard.toLowerCase().replaceAll("[.!?,।]", "").trim();
        if (t.matches("(hello|helo|हेलो|हैलो|हलो) (sir|सर)( .*)?")) {
            awake = true;
            return t.replaceFirst("^\\S+ \\S+", "").trim();
        }
        if (!awake) return null;
        if (t.matches("(stop|stop ho jao|stop ho jaye|स्टॉप|स्टाप|स्टॉप हो जाओ)")) {
            awake = false;
            return null;
        }
        return heard;
    }
}
