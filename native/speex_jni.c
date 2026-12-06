#include <jni.h>
#include <speex/speex_preprocess.h>
#include <stdint.h>
#include <stdlib.h>
struct vr_state { SpeexPreprocessState *processor; int frames; };
JNIEXPORT jlong JNICALL Java_com_fathi_voicerecorder_SpeexRuntime_create(JNIEnv *env,jobject self,jint rate,jint frames,jint suppression) {
 if((rate!=8000 && rate!=16000 && rate!=32000 && rate!=44100 && rate!=48000) || frames!=rate/50 || suppression>0 || suppression< -100) return 0;
 struct vr_state *s=calloc(1,sizeof(*s)); if(!s)return 0;
 s->processor=speex_preprocess_state_init(frames,rate);s->frames=frames;
 if(!s->processor){free(s);return 0;}
 int on=1,off=0,value=suppression;
 if(speex_preprocess_ctl(s->processor,SPEEX_PREPROCESS_SET_DENOISE,&on) || speex_preprocess_ctl(s->processor,SPEEX_PREPROCESS_SET_AGC,&off) || speex_preprocess_ctl(s->processor,SPEEX_PREPROCESS_SET_NOISE_SUPPRESS,&value)) {
  speex_preprocess_state_destroy(s->processor);free(s);return 0;
 }
 return (jlong)(intptr_t)s;
}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_SpeexRuntime_process(JNIEnv *env,jobject self,jlong handle,jshortArray samples) {
 struct vr_state *s=(struct vr_state*)(intptr_t)handle;
 if(!s || !samples || (*env)->GetArrayLength(env,samples)!=s->frames)return -1;
 jshort *pcm=(*env)->GetShortArrayElements(env,samples,NULL);if(!pcm)return -2;
 speex_preprocess_run(s->processor,pcm);
 (*env)->ReleaseShortArrayElements(env,samples,pcm,0);return 0;
}
JNIEXPORT void JNICALL Java_com_fathi_voicerecorder_SpeexRuntime_destroy(JNIEnv *env,jobject self,jlong handle) {
 struct vr_state *s=(struct vr_state*)(intptr_t)handle;
 if(s){speex_preprocess_state_destroy(s->processor);free(s);}
}
