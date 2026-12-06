#include <jni.h>
#include <FLAC/stream_encoder.h>
#include <stdlib.h>
#include <stdint.h>
#include <stdio.h>
#include <fcntl.h>
#include <unistd.h>
typedef struct {FLAC__StreamEncoder *encoder; FILE *file; int channels,bits,failed,ended;} State;
static void dispose(State *s){if(!s)return;if(s->encoder)FLAC__stream_encoder_delete(s->encoder);if(s->file)fclose(s->file);free(s);}
JNIEXPORT jlong JNICALL Java_com_fathi_voicerecorder_LibFlacRuntime_create(JNIEnv *env,jobject self,jstring path,jint rate,jint channels,jint bits,jint level,jlong frames){
 (void)self;if(!path || rate<8000 || rate>192000 || channels<1 || channels>2 || (bits!=16 && bits!=24) || level<0 || level>8 || frames<=0)return 0;
 State *s=calloc(1,sizeof(*s));if(!s)return 0;s->channels=channels;s->bits=bits;s->encoder=FLAC__stream_encoder_new();if(!s->encoder)goto fail;
 if(!FLAC__stream_encoder_set_channels(s->encoder,channels)||!FLAC__stream_encoder_set_bits_per_sample(s->encoder,bits)||!FLAC__stream_encoder_set_sample_rate(s->encoder,rate)||!FLAC__stream_encoder_set_compression_level(s->encoder,level)||!FLAC__stream_encoder_set_verify(s->encoder,1)||!FLAC__stream_encoder_set_total_samples_estimate(s->encoder,(FLAC__uint64)frames))goto fail;
 const char *name=(*env)->GetStringUTFChars(env,path,NULL);if(!name)goto fail;int fd=open(name,O_RDWR|O_CREAT|O_EXCL,0600);(*env)->ReleaseStringUTFChars(env,path,name);if(fd<0)goto fail;s->file=fdopen(fd,"w+b");if(!s->file){close(fd);goto fail;}
 /* libFLAC owns FILE after successful init and closes it on finish/delete. */
 if(FLAC__stream_encoder_init_FILE(s->encoder,s->file,NULL,NULL)!=FLAC__STREAM_ENCODER_INIT_STATUS_OK)goto fail;
 s->file=NULL;return (jlong)(intptr_t)s;
 fail:dispose(s);return 0;
}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_LibFlacRuntime_write(JNIEnv *env,jobject self,jlong handle,jintArray samples,jint frames){
 (void)self;State *s=(State*)(intptr_t)handle;
 if(!s || s->failed || s->ended || !samples || frames<1 || frames>65536 || (*env)->GetArrayLength(env,samples)<frames*s->channels)return -1;
 jint *values=(*env)->GetIntArrayElements(env,samples,NULL);if(!values)return -1;
 int minimum= s->bits==16 ? -32768 : -8388608;int maximum=s->bits==16 ? 32767 : 8388607;
 for(int i=0;i<frames*s->channels;i++)if(values[i]<minimum || values[i]>maximum){(*env)->ReleaseIntArrayElements(env,samples,values,JNI_ABORT);s->failed=1;return -1;}
 FLAC__bool ok=FLAC__stream_encoder_process_interleaved(s->encoder,(FLAC__int32*)values,frames);
 (*env)->ReleaseIntArrayElements(env,samples,values,JNI_ABORT);if(!ok)s->failed=1;return ok?0:-1;
}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_LibFlacRuntime_finish(JNIEnv *env,jobject self,jlong handle){
 (void)env;(void)self;State *s=(State*)(intptr_t)handle;if(!s || s->failed || s->ended)return -1;s->ended=1;FLAC__bool ok=FLAC__stream_encoder_finish(s->encoder);if(!ok)s->failed=1;return ok?0:-1;
}
JNIEXPORT void JNICALL Java_com_fathi_voicerecorder_LibFlacRuntime_destroy(JNIEnv *env,jobject self,jlong handle){(void)env;(void)self;dispose((State*)(intptr_t)handle);}
