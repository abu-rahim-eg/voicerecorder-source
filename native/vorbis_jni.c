#include <jni.h>
#include <vorbis/vorbisenc.h>
#include <ogg/ogg.h>
#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>
#include <limits.h>
#include <fcntl.h>
#include <unistd.h>

typedef struct { FILE *file; vorbis_info info; vorbis_comment comment; vorbis_dsp_state dsp; vorbis_block block; ogg_stream_state stream; int vi,vc,vd,vb,os,channels,failed,ended; } Encoder;
static int page(Encoder *s,ogg_page *p){if(fwrite(p->header,1,p->header_len,s->file)!=(size_t)p->header_len || fwrite(p->body,1,p->body_len,s->file)!=(size_t)p->body_len)return s->failed=1;return 0;}
static void destroy(Encoder *s){if(!s)return;if(s->os)ogg_stream_clear(&s->stream);if(s->vb)vorbis_block_clear(&s->block);if(s->vd)vorbis_dsp_clear(&s->dsp);if(s->vc)vorbis_comment_clear(&s->comment);if(s->vi)vorbis_info_clear(&s->info);if(s->file)fclose(s->file);free(s);}
static int drain(Encoder *s){ogg_packet packet;ogg_page p;while(vorbis_analysis_blockout(&s->dsp,&s->block)==1){if(vorbis_analysis(&s->block,NULL)||vorbis_bitrate_addblock(&s->block))return s->failed=1;while(vorbis_bitrate_flushpacket(&s->dsp,&packet)){if(ogg_stream_packetin(&s->stream,&packet))return s->failed=1;while(ogg_stream_pageout(&s->stream,&p)){if(page(s,&p))return 1;if(ogg_page_eos(&p))s->ended=1;}}}return 0;}
JNIEXPORT jlong JNICALL Java_com_fathi_voicerecorder_VorbisRuntime_create(JNIEnv *env,jobject self,jstring path,jint rate,jint channels,jint kbps,jint serial){
 (void)self;if(!path || rate<8000 || rate>192000 || channels<1 || channels>2 || kbps<16 || kbps>500)return 0;
 Encoder *s=calloc(1,sizeof(*s));if(!s)return 0;s->channels=channels;
 vorbis_info_init(&s->info);s->vi=1;if(vorbis_encode_init(&s->info,channels,rate,-1,kbps*1000L,-1))goto fail;
 vorbis_comment_init(&s->comment);s->vc=1;vorbis_comment_add_tag(&s->comment,"ENCODER","VoiceRecorder libvorbis 1.3.7");
 if(vorbis_analysis_init(&s->dsp,&s->info))goto fail;s->vd=1;if(vorbis_block_init(&s->dsp,&s->block))goto fail;s->vb=1;
 if(ogg_stream_init(&s->stream,serial))goto fail;s->os=1;
 const char *name=(*env)->GetStringUTFChars(env,path,NULL);if(!name)goto fail;int fd=open(name,O_WRONLY|O_CREAT|O_EXCL,0600);(*env)->ReleaseStringUTFChars(env,path,name);if(fd<0)goto fail;s->file=fdopen(fd,"wb");if(!s->file){close(fd);goto fail;}
 ogg_packet a,b,c;ogg_page p;if(vorbis_analysis_headerout(&s->dsp,&s->comment,&a,&b,&c))goto fail;
 if(ogg_stream_packetin(&s->stream,&a)||ogg_stream_packetin(&s->stream,&b)||ogg_stream_packetin(&s->stream,&c))goto fail;
 while(ogg_stream_flush(&s->stream,&p))if(page(s,&p))goto fail;return (jlong)(intptr_t)s;
 fail:destroy(s);return 0;
}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_VorbisRuntime_write(JNIEnv *env,jobject self,jlong handle,jshortArray pcm,jint frames){
 (void)self;Encoder *s=(Encoder*)(intptr_t)handle;if(!s||s->failed||s->ended||!pcm||frames<1||frames>65536||(*env)->GetArrayLength(env,pcm)<frames*s->channels)return -1;
 float **buffer=vorbis_analysis_buffer(&s->dsp,frames);if(!buffer)return s->failed=1;
 jshort *input=(*env)->GetShortArrayElements(env,pcm,NULL);if(!input)return s->failed=1;
 for(int i=0;i<frames;i++)for(int c=0;c<s->channels;c++)buffer[c][i]=input[i*s->channels+c]/32768.f;
 (*env)->ReleaseShortArrayElements(env,pcm,input,JNI_ABORT);if(vorbis_analysis_wrote(&s->dsp,frames))return s->failed=1;return drain(s);
}
JNIEXPORT jint JNICALL Java_com_fathi_voicerecorder_VorbisRuntime_finish(JNIEnv *env,jobject self,jlong handle){
 (void)env;(void)self;Encoder *s=(Encoder*)(intptr_t)handle;if(!s||s->failed||s->ended)return -1;
 if(vorbis_analysis_wrote(&s->dsp,0)||drain(s))return -1;ogg_page p;while(ogg_stream_flush(&s->stream,&p)){if(page(s,&p))return -1;if(ogg_page_eos(&p))s->ended=1;}
 return s->ended && fflush(s->file)==0 && !ferror(s->file)?0:-1;
}
JNIEXPORT void JNICALL Java_com_fathi_voicerecorder_VorbisRuntime_destroy(JNIEnv *env,jobject self,jlong handle){(void)env;(void)self;destroy((Encoder*)(intptr_t)handle);}
