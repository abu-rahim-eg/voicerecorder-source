package com.fathi.voicerecorder;
import java.io.*;
/** Actual Kotlin/JNI encoder, synthetic short-tail fixtures. No Android/device/listening claim. */
public class VorbisTailHost {
 public static void main(String[] args)throws Exception {
  File root=new File(args[0]);if(!root.mkdirs()&&!root.isDirectory())throw new IOException("fixture folder");
  int cases=0;
  for(int rate:new int[]{44100,48000})for(int channels=1;channels<=2;channels++)for(int frames:new int[]{1,63,255,256,257,1023,1024,1025,11025}){
   File output=new File(root,"tail-"+rate+"-"+channels+"-"+frames+".ogg");
   try(VorbisRuntime encoder=new VorbisRuntime(output,rate,channels,128)){
    for(int start=0;start<frames;){int n=Math.min(137,frames-start);short[] pcm=new short[n*channels];for(int i=0;i<n;i++)for(int c=0;c<channels;c++)pcm[i*channels+c]=(short)(12000*Math.sin(2*Math.PI*(c==0?440:880)*(start+i)/rate));encoder.encode(pcm,n);start+=n;}
    encoder.finish();
   }
   if(output.length()==0)throw new AssertionError("empty output");cases++;
  }
  System.out.println("Encoded "+cases+" actual Kotlin/JNI Vorbis short-tail fixtures. Decode/count verification still required.");
 }
}
