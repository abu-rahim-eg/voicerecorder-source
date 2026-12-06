package com.fathi.voicerecorder;
import java.io.*;
public class Mp3TailHost {
 static void le(RandomAccessFile f,long v,int n)throws IOException{for(int i=0;i<n;i++)f.write((int)(v>>>(8*i))&255);}
 public static void main(String[] args)throws Exception {
  File root=new File(args[0]);root.mkdirs();int cases=0;
  for(int rate:new int[]{16000,44100,48000})for(int ch=1;ch<=2;ch++)for(int count:new int[]{1,63,575,576,577,1151,1152,1153,11025}){
   File wav=new File(root,"source.wav");try(RandomAccessFile f=new RandomAccessFile(wav,"rw")){f.setLength(0);f.writeBytes("RIFF");le(f,36+count*ch*2,4);f.writeBytes("WAVEfmt ");le(f,16,4);le(f,1,2);le(f,ch,2);le(f,rate,4);le(f,rate*ch*2,4);le(f,ch*2,2);le(f,16,2);f.writeBytes("data");le(f,count*ch*2,4);for(int i=0;i<count;i++)for(int c=0;c<ch;c++)le(f,(short)(12000*Math.sin(2*Math.PI*(c==0?440:880)*i/rate)),2);}
   File out=new File(root,"tail-"+rate+"-"+ch+"-"+count+".mp3");try(LameRuntime encoder=new LameRuntime(rate,ch,128)){Mp3WavExport.INSTANCE.render(wav,out,encoder,()->false);}cases++;
  }
  System.out.println("Encoded "+cases+" actual Kotlin export+JNI MP3 tail fixtures, with final LAME tag. Decode/count verification still required.");
 }
}
