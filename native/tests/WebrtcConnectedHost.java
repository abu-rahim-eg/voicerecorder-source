package com.fathi.voicerecorder;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class WebrtcConnectedHost {
 public static void main(String[] args)throws Exception {
  Path directory=Files.createTempDirectory("webrtc-connected-");int cases=0;
  try{
   for(int rate:new int[]{8000,16000})for(int ch:new int[]{1,2})for(int policy:new int[]{0,1,2,3})for(int n:new int[]{1,rate/100-1,rate/100+1,rate+37}) {
    byte[] pcm=new byte[n*ch*2];new Random(135+n).nextBytes(pcm);
    LiveDenoise config=new LiveDenoise(true,false,50,-15,LiveDenoise.Engine.WEBRTC_NSX,policy);
    byte[] expected=WebrtcStreamHost.reference(rate,ch,policy,50,pcm);
    DenoiseCaptureSession session=new DenoiseCaptureSession(rate,ch,config);ByteArrayOutputStream stream=new ByteArrayOutputStream();
    try{for(int at=0;at<pcm.length;){int end=Math.min(pcm.length,at+14*ch);stream.write(session.process(Arrays.copyOfRange(pcm,at,end)));at=end;}stream.write(session.finish());if(!Arrays.equals(expected,stream.toByteArray()))throw new AssertionError("session differs");try{session.process(new byte[0]);throw new AssertionError("closed session");}catch(IllegalStateException good){}}finally{session.close();}
    File source=directory.resolve("source.wav").toFile(),output=directory.resolve("output.wav").toFile();
    try(RandomAccessFile f=new RandomAccessFile(source,"rw")){WavIO.INSTANCE.header(f,pcm.length,rate,ch,16);f.seek(44);f.write(pcm);}
    byte[] before=Files.readAllBytes(source.toPath());WebrtcAudio.INSTANCE.render(source,output,policy,()->false);
    WavIO.Info info=WavIO.INSTANCE.read(output);if(info.getSampleRate()!=rate||info.getChannels()!=ch||info.getBits()!=32||info.getEncoding()!=3||info.getDataSize()!=n*ch*4L)throw new AssertionError("output metadata");
    byte[] wet=WebrtcStreamHost.reference(rate,ch,policy,100,pcm);
    try(RandomAccessFile f=new RandomAccessFile(output,"r")){f.seek(info.getDataOffset());for(int i=0;i<wet.length;i+=2){short value=(short)((wet[i]&255)|(wet[i+1]<<8));int bits=Integer.reverseBytes(f.readInt());if(Float.intBitsToFloat(bits)!=value/32768f)throw new AssertionError("file sample differs");}}
    if(!Arrays.equals(before,Files.readAllBytes(source.toPath())))throw new AssertionError("source changed");
    byte[] occupied=Files.readAllBytes(output.toPath());try{WebrtcAudio.INSTANCE.render(source,output,policy,()->false);throw new AssertionError("overwrite");}catch(IllegalArgumentException good){}
    if(!Arrays.equals(occupied,Files.readAllBytes(output.toPath())))throw new AssertionError("existing output changed");output.delete();
    try{WebrtcAudio.INSTANCE.render(source,output,policy,()->true);throw new AssertionError("cancel");}catch(java.util.concurrent.CancellationException good){}if(output.exists())throw new AssertionError("cancel output");source.delete();cases++;
   }
   System.out.println("PASS actual connected WebRTC capture session and file renderer "+cases+" configurations, native reference equivalence, exact float output/count, source preservation, occupied-target refusal and cancellation. Host only.");
  }finally{try(java.util.stream.Stream<Path> files=Files.walk(directory)){files.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException e){throw new RuntimeException(e);}});}}
 }
}
