/* Pinned scalar NSx bridge, 8/16k only. One instance per channel. */
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <stdio.h>
#include "webrtc/modules/audio_processing/ns/noise_suppression_x.h"
void rtc_FatalMessage(const char*f,int l,const char*m){fprintf(stderr,"NSx invariant %s:%d %s\n",f,l,m);abort();}
struct lane {NsxHandle* ns;int frames;};
JNIEXPORT jlong JNICALL Java_com_fathi_voicerecorder_WebrtcRuntime_create(JNIEnv*e,jobject self,jint rate,jint policy){if((rate!=8000&&rate!=16000)||policy<0||policy>3)return 0;struct lane*s=calloc(1,sizeof(*s));if(!s)return 0;s->ns=WebRtcNsx_Create();s->frames=rate/100;if(!s->ns||WebRtcNsx_Init(s->ns,rate)||WebRtcNsx_set_policy(s->ns,policy)){if(s->ns)WebRtcNsx_Free(s->ns);free(s);return 0;}return (jlong)(intptr_t)s;}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_WebrtcRuntime_process(JNIEnv*e,jobject self,jlong h,jshortArray a){struct lane*s=(struct lane*)(intptr_t)h;if(!s||!a||(*e)->GetArrayLength(e,a)!=s->frames)return -1;jshort*pcm=(*e)->GetShortArrayElements(e,a,0);if(!pcm)return -2;short output[160];const short*in[]={pcm};short*out[]={output};WebRtcNsx_Process(s->ns,in,1,out);for(int i=0;i<s->frames;i++)pcm[i]=output[i];(*e)->ReleaseShortArrayElements(e,a,pcm,0);return 0;}
JNIEXPORT void JNICALL Java_com_fathi_voicerecorder_WebrtcRuntime_destroy(JNIEnv*e,jobject self,jlong h){struct lane*s=(struct lane*)(intptr_t)h;if(s){WebRtcNsx_Free(s->ns);free(s);}}
