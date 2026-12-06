#include <jni.h>
#include <lame.h>
#include <stdint.h>
JNIEXPORT jlong JNICALL Java_com_fathi_voicerecorder_LameRuntime_create(JNIEnv *env,jobject self,jint rate,jint channels,jint bitrate) {
 if((rate!=16000 && rate!=44100 && rate!=48000) || (channels!=1 && channels!=2) || (bitrate!=128 && bitrate!=192 && bitrate!=256 && bitrate!=320) || (rate==16000 && bitrate>128))return 0;
 lame_t g=lame_init();if(!g)return 0;
 lame_set_write_id3tag_automatic(g,0);
 if(lame_set_in_samplerate(g,rate)<0 || lame_set_out_samplerate(g,rate)<0 || lame_set_num_channels(g,channels)<0 || lame_set_brate(g,bitrate)<0 || lame_set_VBR(g,vbr_off)<0 || lame_set_quality(g,2)<0 || lame_set_mode(g,channels==1?MONO:JOINT_STEREO)<0 || lame_set_bWriteVbrTag(g,1)<0 || lame_init_params(g)<0) {lame_close(g);return 0;}
 return (jlong)(intptr_t)g;
}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_LameRuntime_encode(JNIEnv *env,jobject self,jlong handle,jshortArray samples,jint frames,jint channels,jbyteArray output) {
 lame_t g=(lame_t)(intptr_t)handle;
 if(!g || !samples || !output || frames<1 || frames>65536 || (channels!=1 && channels!=2) || lame_get_num_channels(g)!=channels || (*env)->GetArrayLength(env,samples)<frames*channels)return -10;
 jshort *pcm=(*env)->GetShortArrayElements(env,samples,NULL);if(!pcm)return -11;
 jbyte *bytes=(*env)->GetByteArrayElements(env,output,NULL);if(!bytes){(*env)->ReleaseShortArrayElements(env,samples,pcm,JNI_ABORT);return -12;}
 int n=channels==2?lame_encode_buffer_interleaved(g,pcm,frames,(unsigned char*)bytes,(*env)->GetArrayLength(env,output)):lame_encode_buffer(g,pcm,pcm,frames,(unsigned char*)bytes,(*env)->GetArrayLength(env,output));
 (*env)->ReleaseShortArrayElements(env,samples,pcm,JNI_ABORT);(*env)->ReleaseByteArrayElements(env,output,bytes,0);return n;
}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_LameRuntime_finish(JNIEnv *env,jobject self,jlong handle,jbyteArray output,jboolean tag) {
 lame_t g=(lame_t)(intptr_t)handle;if(!g || !output)return -10;
 jsize size=(*env)->GetArrayLength(env,output);jbyte *bytes=(*env)->GetByteArrayElements(env,output,NULL);if(!bytes)return -11;
 int n=tag?(int)lame_get_lametag_frame(g,(unsigned char*)bytes,size):lame_encode_flush(g,(unsigned char*)bytes,size);
 (*env)->ReleaseByteArrayElements(env,output,bytes,0);return n;
}
JNIEXPORT void JNICALL Java_com_fathi_voicerecorder_LameRuntime_destroy(JNIEnv *env,jobject self,jlong handle) { if(handle)lame_close((lame_t)(intptr_t)handle); }
