package com.fathi.voicerecorder;

import java.nio.ByteBuffer;
/** Exact pinned standard model only. All calls must stay on one owning worker thread. */
final class DeepFilterNative {
 static { System.loadLibrary("vrdeepfilter"); }
 static native long create(String path);
 static native float process(long handle, ByteBuffer buffer);
 static native float processFloat(long handle, ByteBuffer buffer);
 static native void configure(long handle, float attenuation, boolean postFilter, float beta, float minimum, float erbMaximum, float dfMaximum);
 static native boolean destroy(long handle);
 private DeepFilterNative() {}
}
