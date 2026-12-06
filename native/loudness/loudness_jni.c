#include <jni.h>
#include <stdlib.h>
#include <stdint.h>
#include <math.h>
#include "ebur128.h"
#include "speex_resampler.h"

typedef struct { ebur128_state *meter; SpeexResamplerState *resampler; unsigned channels,rate,out_rate; int finished; uint64_t input_frames,output_frames; unsigned until_tick; double max_m,max_s; } Analysis;
static void fail(JNIEnv *e,const char *s) { jclass c=(*e)->FindClass(e,"java/lang/IllegalArgumentException");if(c)(*e)->ThrowNew(e,c,s); }
static void destroy(Analysis *s) { if(s) {if(s->resampler)speex_resampler_destroy(s->resampler);if(s->meter)ebur128_destroy(&s->meter);free(s);} }
static int meter_feed(Analysis *s,const float *in,unsigned frames) {
 while(frames){unsigned n=frames<s->until_tick?frames:s->until_tick;
  if(ebur128_add_frames_float(s->meter,in,n))return 0;
  s->output_frames+=n;s->until_tick-=n;frames-=n;in+=n*s->channels;
  if(!s->until_tick){double value;
   if(s->output_frames>=((uint64_t)s->out_rate*4+9)/10 && !ebur128_loudness_momentary(s->meter,&value) && value>s->max_m)s->max_m=value;
   if(s->output_frames>=(uint64_t)s->out_rate*3 && !ebur128_loudness_shortterm(s->meter,&value) && value>s->max_s)s->max_s=value;
   s->until_tick=s->out_rate/10;
  }
 }
 return 1;
}
static int feed(Analysis *s,const float *in,unsigned frames) {
 if(!s->resampler)return meter_feed(s,in,frames);
 float out[24576*2];unsigned used=0;
 while(used<frames) {unsigned n=frames-used,m=24576;int rc=speex_resampler_process_interleaved_float(s->resampler,in+used*s->channels,&n,out,&m);if(s->finished){uint64_t target=(s->input_frames*s->out_rate+s->rate-1)/s->rate;if(s->output_frames+m>target)m=(unsigned)(target-s->output_frames);}
 if(rc || !n || !meter_feed(s,out,m))return 0;used+=n;}
 return 1;
}
JNIEXPORT jlong JNICALL Java_com_fathi_voicerecorder_LoudnessRuntime_create(JNIEnv *e,jclass c,jint rate,jint channels) {
 (void)c;if(rate<8000 || rate>192000 || channels<1 || channels>2) {fail(e,"Unsupported measurement format");return 0;}
 Analysis *s=calloc(1,sizeof(*s));if(!s){fail(e,"Measurement allocation failed");return 0;}
 s->channels=channels;s->rate=rate;s->out_rate=rate<48000?48000:rate;
 s->until_tick=s->out_rate/10;s->max_m=-INFINITY;s->max_s=-INFINITY;
 s->meter=ebur128_init(channels,s->out_rate,EBUR128_MODE_I|EBUR128_MODE_LRA|EBUR128_MODE_TRUE_PEAK|EBUR128_MODE_HISTOGRAM);
 if(!s->meter)goto bad;
 if(s->out_rate!=s->rate){int error=0;s->resampler=speex_resampler_init(channels,rate,s->out_rate,10,&error);if(!s->resampler || error)goto bad;speex_resampler_skip_zeros(s->resampler);}
 return (jlong)(intptr_t)s;
 bad:destroy(s);fail(e,"Measurement initialization failed");return 0;
}
JNIEXPORT void JNICALL Java_com_fathi_voicerecorder_LoudnessRuntime_add(JNIEnv *e,jclass c,jlong handle,jfloatArray data,jint frames) {
 (void)c;Analysis *s=(Analysis*)(intptr_t)handle;if(!s || s->finished || !data || frames<1 || frames>4096 || (*e)->GetArrayLength(e,data)!=(jsize)(frames*s->channels)){fail(e,"Invalid measurement block or state");return;}
 float in[4096*2];(*e)->GetFloatArrayRegion(e,data,0,frames*s->channels,in);if((*e)->ExceptionCheck(e))return;
 for(int i=0;i<frames*(int)s->channels;i++)if(!isfinite(in[i])){fail(e,"Non-finite audio sample");return;}
 s->input_frames+=frames;
 if(!feed(s,in,frames))fail(e,"Measurement feed failed");
}
JNIEXPORT jdoubleArray JNICALL Java_com_fathi_voicerecorder_LoudnessRuntime_finish(JNIEnv *e,jclass c,jlong handle) {
 (void)c;Analysis *s=(Analysis*)(intptr_t)handle;if(!s || s->finished){fail(e,"Measurement already finished");return NULL;}s->finished=1;
 if(s->resampler){float zeros[4096*2]={0};unsigned left=speex_resampler_get_input_latency(s->resampler)+1;while(left){unsigned n=left>4096?4096:left;if(!feed(s,zeros,n)){fail(e,"Measurement drain failed");return NULL;}left-=n;}}
 double result[7]={-INFINITY,0,-INFINITY,-INFINITY,-INFINITY,-INFINITY,NAN};if(ebur128_loudness_global(s->meter,&result[0])){fail(e,"Loudness unavailable");return NULL;}
 for(unsigned ch=0;ch<s->channels;ch++){double p=0;if(ebur128_true_peak(s->meter,ch,&p)){fail(e,"Peak unavailable");return NULL;}if(p>result[1])result[1]=p;}
 if(s->output_frames>=((uint64_t)s->out_rate*4+9)/10){if(ebur128_loudness_momentary(s->meter,&result[2])){fail(e,"Momentary unavailable");return NULL;}result[3]=fmax(s->max_m,result[2]);}
 if(s->output_frames>=(uint64_t)s->out_rate*3){if(ebur128_loudness_shortterm(s->meter,&result[4]) || ebur128_loudness_range(s->meter,&result[6])){fail(e,"Short-term or range unavailable");return NULL;}result[5]=fmax(s->max_s,result[4]);}
 jdoubleArray out=(*e)->NewDoubleArray(e,7);if(out)(*e)->SetDoubleArrayRegion(e,out,0,7,result);return out;
}
JNIEXPORT void JNICALL Java_com_fathi_voicerecorder_LoudnessRuntime_destroy(JNIEnv *e,jclass c,jlong handle) {(void)e;(void)c;destroy((Analysis*)(intptr_t)handle);}
