package com.fathi.voicerecorder;

/** JNI over the Sonic core (Apache-2.0). Library libvrsonic is built from app/src/main/cpp (unverified native build). */
final class SonicNative {
 static { System.loadLibrary("vrsonic"); }
 static native long create(int sampleRate, int channels, float speed, float pitch);
 static native int write(long handle, short[] samples, int frames);
 static native int read(long handle, short[] out, int maxFrames);
 static native int flush(long handle);
 static native void destroy(long handle);
 private SonicNative() {}
}
