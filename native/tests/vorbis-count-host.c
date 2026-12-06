#include <vorbis/vorbisfile.h>
#include <stdio.h>
int main(int argc,char**argv){for(int i=1;i<argc;i++){OggVorbis_File vf;if(ov_fopen(argv[i],&vf))return 2;long long total=0;char b[4096];int section;long n;vorbis_info*info=ov_info(&vf,-1);int ch=info->channels;ogg_int64_t declared=ov_pcm_total(&vf,-1);while((n=ov_read(&vf,b,sizeof b,0,2,1,&section))!=0){if(n<0)return 3;total+=n;}ov_clear(&vf);printf("%s declared=%lld decoded=%lld\n",argv[i],(long long)declared,total/(ch*2));if(total/(ch*2)!=declared)return 4;}return 0;}
