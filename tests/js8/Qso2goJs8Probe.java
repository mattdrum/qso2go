package com.drummonds.qso2go;

/** Runs the APK's actual Kotlin Js8Bridge on Android ART, without installing it.
 * CLASSPATH includes this probe dex and the verified app-debug.apk.
 */
public final class Qso2goJs8Probe {
    public static void main(String[] args) {
        if (args.length != 1) throw new IllegalArgumentException("fixture directory required");
        String[] names = {"js8-normal-cq-kn4crd.wav", "js8-normal-hello-world.wav", "ft8-k1abc-w9xyz.wav"};
        String[] expected = {"KN4CRD: CQ CQ CQ EM73", "HELLO WORLD", "no decode"};
        for (int i = 0; i < names.length; ++i) {
            long start = System.nanoTime();
            String decoded = Js8Bridge.INSTANCE.decodeWav(args[0] + "/" + names[i]);
            long elapsedMs = (System.nanoTime() - start) / 1000000;
            if (!expected[i].equals(decoded)) throw new AssertionError(names[i] + ": " + decoded);
            System.out.println("Android APK Kotlin/JNI PASS " + names[i] + " => " + decoded + " (" + elapsedMs + " ms)");
        }
    }
}
