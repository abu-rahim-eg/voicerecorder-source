package com.fathi.voicerecorder;
import java.util.*;
import java.io.*;
/** Shared capture-session owner regression for the older Speex path. */
public class DenoiseSessionHost {
 public static void main(String[] args)throws Exception {
  int cases=0;
  for(int rate:new int[]{8000,16000,32000,44100,48000})for(int ch=1;ch<=2;ch++)for(int n:new int[]{1,rate/50-1,rate/50,rate/50+1,rate/50*3+17})for(int mix:new int[]{0,50,100}){
   byte[] pcm=SpeexCaptureHost.input(n,ch),expected=SpeexCaptureHost.reference(pcm,rate,ch,mix);ByteArrayOutputStream output=new ByteArrayOutputStream();
   DenoiseCaptureSession session=new DenoiseCaptureSession(rate,ch,new LiveDenoise(true,false,mix,-15,LiveDenoise.Engine.SPEEX,2));
   try{for(int start=0;start<pcm.length;){int end=Math.min(pcm.length,start+14*ch);output.write(session.process(Arrays.copyOfRange(pcm,start,end)));start=end;}output.write(session.finish());if(!Arrays.equals(expected,output.toByteArray()))throw new AssertionError("Speex session differs");try{session.finish();throw new AssertionError("double finish");}catch(IllegalStateException good){};session.close();session.close();cases++;}finally{session.close();}
  }
  for(LiveDenoise.Engine engine:LiveDenoise.Engine.values()){
   DenoiseCaptureSession failed=new DenoiseCaptureSession(16000,2,new LiveDenoise(true,false,100,-15,engine,2));
   try{failed.process(new byte[1]);throw new AssertionError("unaligned accepted");}catch(IllegalArgumentException good){}
   try{failed.process(new byte[640]);throw new AssertionError("failed session retried");}catch(IllegalStateException good){}
   try{failed.finish();throw new AssertionError("failed session flushed");}catch(IllegalStateException good){}failed.close();
  }
  System.out.println("PASS shared DenoiseCaptureSession "+cases+" Speex configurations match independent native block reference, both engines close permanently on malformed frame failure. Host only.");
 }
}
