package com.fathi.voicerecorder;
import java.util.*;
import java.io.*;
/** Host JNI+actual compiled capture-adapter parity, not Android capture or listening. */
public class SpeexCaptureHost {
 static byte[] input(int frames,int channels){byte[] b=new byte[frames*channels*2];for(int i=0;i<frames*channels;i++){int v=i*73%50001-25000;b[2*i]=(byte)v;b[2*i+1]=(byte)(v>>8);}return b;}
 static int sample(byte[] b,int i){return (short)((b[2*i]&255)|b[2*i+1]<<8);}
 static byte[] reference(byte[] bytes,int rate,int channels,int amount) throws Exception {
  int n=rate/50,count=bytes.length/channels/2;SpeexRuntime[] states=new SpeexRuntime[channels];for(int c=0;c<channels;c++)states[c]=new SpeexRuntime(rate,-15);
  ByteArrayOutputStream output=new ByteArrayOutputStream();short[][] data=new short[channels][n];int written=0;
  try {for(int f=0;f<(count+n-1)/n+1;f++){
   for(int c=0;c<channels;c++){for(int i=0;i<n;i++)data[c][i]=f*n+i<count?(short)sample(bytes,(f*n+i)*channels+c):0;states[c].process(data[c]);}
   if(f>0)for(int i=0;i<n&&written<count;i++,written++)for(int c=0;c<channels;c++){
    int dry=sample(bytes,written*channels+c),wet=data[c][i];int v=(int)Math.floor(dry+(wet-dry)*amount/100.0+0.5);v=Math.max(-32768,Math.min(32767,v));output.write(v&255);output.write(v>>>8&255);
   }
  }}finally{for(SpeexRuntime state:states){state.close();state.close();}}
  return output.toByteArray();
 }
 public static void main(String[] args)throws Exception {
  int cases=0;
  for(int rate:new int[]{8000,16000,32000,44100,48000})for(int channels=1;channels<=2;channels++)for(int count:new int[]{1,rate/50-1,rate/50,rate/50+1,rate/50*3+17})for(int mix:new int[]{0,50,100}){
   byte[] source=input(count,channels),expected=reference(source,rate,channels,mix);List<SpeexRuntime> owned=new ArrayList<>();for(int c=0;c<channels;c++)owned.add(new SpeexRuntime(rate,-15));
   byte[] actual;
   try {SpeexCaptureStream stream=new SpeexCaptureStream(rate,channels,owned,mix);ByteArrayOutputStream result=new ByteArrayOutputStream();for(int p=0;p<source.length;){int end=Math.min(source.length,p+14*channels);result.write(stream.process(Arrays.copyOfRange(source,p,end)));p=end;}result.write(stream.finish());actual=result.toByteArray();}
   finally {for(SpeexRuntime state:owned)state.close();}
   if(!Arrays.equals(expected,actual))throw new AssertionError("stream/native mismatch rate="+rate+" channels="+channels+" frames="+count+" mix="+mix);
   if(mix==0&&!Arrays.equals(source,actual))throw new AssertionError("zero mix changed input");cases++;
  }
  System.out.println("PASS "+cases+" host actual JNI+compiled SpeexCaptureStream cases; all output bytes match independent block reference. No Android/device/realtime/listening claim.");
 }
}
