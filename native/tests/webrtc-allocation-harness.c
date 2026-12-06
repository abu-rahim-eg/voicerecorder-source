/* Qualification-only malloc failure injection. */
#include <stdio.h>
#include <stdlib.h>
#include "webrtc/modules/audio_processing/ns/noise_suppression_x.h"
static int countdown=-1;
void* __real_malloc(size_t);
void* __wrap_malloc(size_t n){if(countdown==0){countdown=-1;return NULL;}if(countdown>0)countdown--;return __real_malloc(n);}
void rtc_FatalMessage(const char*f,int l,const char*m){fprintf(stderr,"fatal %s:%d %s\n",f,l,m);abort();}
int main(void){countdown=0;NsxHandle*s=WebRtcNsx_Create();if(s)return 2;s=WebRtcNsx_Create();if(!s)return 3;countdown=0;if(WebRtcNsx_Init(s,16000)!=-1)return 4;WebRtcNsx_Free(s);for(int r=8000;r<=16000;r*=2){s=WebRtcNsx_Create();if(!s||WebRtcNsx_Init(s,r))return 5;WebRtcNsx_Free(s);}puts("PASS injected NS-state allocation failure and FFT allocation failure; later fresh create/init/free succeeds.");return 0;}
