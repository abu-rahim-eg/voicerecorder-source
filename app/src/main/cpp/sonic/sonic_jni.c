#include <jni.h>
#include <stdlib.h>
#include "sonic.h"
/* JNI for com.fathi.voicerecorder.SonicNative. One stream per handle; use from one thread. */
JNIEXPORT jlong JNICALL Java_com_fathi_voicerecorder_SonicNative_create(JNIEnv *e, jclass c, jint rate, jint ch, jfloat speed, jfloat pitch) {
  sonicStream s = sonicCreateStream(rate, ch);
  if (!s) return 0;
  sonicSetSpeed(s, speed); sonicSetPitch(s, pitch); sonicSetQuality(s, 1);
  return (jlong)(intptr_t)s;
}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_SonicNative_write(JNIEnv *e, jclass c, jlong h, jshortArray a, jint frames) {
  jshort *p = (*e)->GetShortArrayElements(e, a, NULL); if (!p) return 0;
  int ok = sonicWriteShortToStream((sonicStream)(intptr_t)h, p, frames);
  (*e)->ReleaseShortArrayElements(e, a, p, JNI_ABORT); return ok;
}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_SonicNative_read(JNIEnv *e, jclass c, jlong h, jshortArray a, jint maxFrames) {
  jshort *p = (*e)->GetShortArrayElements(e, a, NULL); if (!p) return 0;
  int n = sonicReadShortFromStream((sonicStream)(intptr_t)h, p, maxFrames);
  (*e)->ReleaseShortArrayElements(e, a, p, 0); return n;
}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_SonicNative_flush(JNIEnv *e, jclass c, jlong h) { return sonicFlushStream((sonicStream)(intptr_t)h); }
JNIEXPORT void JNICALL Java_com_fathi_voicerecorder_SonicNative_destroy(JNIEnv *e, jclass c, jlong h) { sonicDestroyStream((sonicStream)(intptr_t)h); }
