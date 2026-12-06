package com.fathi.voicerecorder;
import java.io.*;
import java.util.*;
public class WebrtcStreamHost {
 static byte[] reference(int rate,int channels,int policy,int mix,byte[] input)throws Exception{
  int frames=input.length/channels/2,block=rate/100,delay=rate*6/1000;
  short[][] wet=new short[channels][((frames+delay+block-1)/block)*block];
  for(int c=0;c<channels;c++)try(WebrtcRuntime runtime=new WebrtcRuntime(rate,policy)){
   for(int start=0;start<wet[c].length;start+=block){short[] pcm=new short[block];for(int i=0;i<block&&start+i<frames;i++){int at=((start+i)*channels+c)*2;pcm[i]=(short)((input[at]&255)|(input[at+1]<<8));}runtime.process(pcm);System.arraycopy(pcm,0,wet[c],start,block);}
  }
  byte[] output=new byte[input.length];
  for(int i=0;i<frames;i++)for(int c=0;c<channels;c++){int at=(i*channels+c)*2,a=(short)((input[at]&255)|(input[at+1]<<8)),b=wet[c][i+delay];int value=(int)Math.floor(a+(b-a)*mix/100.0+0.5);value=Math.max(-32768,Math.min(32767,value));output[at]=(byte)value;output[at+1]=(byte)(value>>8);}
  return output;
 }
 public static void main(String[] args)throws Exception{
  int cases=0;
  for(int rate:new int[]{8000,16000})for(int channels:new int[]{1,2})for(int policy:new int[]{0,1,2,3})for(int n:new int[]{0,1,17,rate/100-1,rate/100,rate/100+1,rate+37})for(int mix:new int[]{0,50,100}){
   byte[] input=new byte[n*channels*2];new Random(219+n).nextBytes(input);
   List<WebrtcRuntime> states=new ArrayList<>();List<WebrtcPcmStream.Processor> processors=new ArrayList<>();
   try{for(int c=0;c<channels;c++){WebrtcRuntime state=new WebrtcRuntime(rate,policy);states.add(state);processors.add(state::process);}
    WebrtcPcmStream stream=new WebrtcPcmStream(rate,channels,processors,mix);ByteArrayOutputStream output=new ByteArrayOutputStream();
    for(int start=0;start<input.length;){int end=Math.min(input.length,start+14*channels);output.write(stream.process(Arrays.copyOfRange(input,start,end)));start=end;}output.write(stream.finish());
    if(!Arrays.equals(reference(rate,channels,policy,mix,input),output.toByteArray()))throw new AssertionError(rate+"/"+channels+"/"+policy+"/"+n+"/"+mix);
    if(mix==0&&!Arrays.equals(input,output.toByteArray()))throw new AssertionError("dry differs");cases++;
   }finally{for(WebrtcRuntime state:states)state.close();}
  }
  System.out.println("PASS actual WebRTC Kotlin streaming/JNI "+cases+" configurations byte-identical to separate whole-buffer block/timeline reference; policies 0/1/2/3, rates 8/16k, mono/stereo, arbitrary chunks/short tails and mix 0/50/100. Host only.");
 }
}
