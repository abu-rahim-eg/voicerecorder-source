package com.fathi.voicerecorder;
public class LibFlacRuntime {
 private native long create(String p,int rate,int channels,int bits,int level,long frames);
 private native int write(long h,int[] data,int frames);
 private native int finish(long h);
 private native void destroy(long h);
 public static void main(String[] args)throws Exception{
  System.load(args[0]);LibFlacRuntime r=new LibFlacRuntime();
  for(int bits:new int[]{16,24})for(int channels:new int[]{1,2})for(int level:new int[]{0,5,8}){
   String base="/tmp/flac-native-test/b"+bits+"c"+channels+"l"+level;int frames=20000;
   java.io.ByteArrayOutputStream raw=new java.io.ByteArrayOutputStream();int[] data=new int[frames*channels];int max=(1<<(bits-1))-1;
   for(int i=0;i<frames;i++)for(int c=0;c<channels;c++){int v=(int)(Math.sin(i*.031+(c*.5))*max*.7);data[i*channels+c]=v;for(int b=0;b<bits/8;b++)raw.write(v>>>(8*b));}
   long h=r.create(base+".flac",48000,channels,bits,level,frames);if(h==0)throw new Exception("create");
   try{if(r.write(h,data,frames)!=0||r.finish(h)!=0)throw new Exception("encode");}finally{r.destroy(h);}
   java.nio.file.Files.write(java.nio.file.Path.of(base+".raw"),raw.toByteArray());
  }
  long h=r.create("/tmp/flac-native-test/bounds.flac",48000,2,24,5,100);if(h==0)throw new Exception("bounds create");try{if(r.write(h,new int[1],100)!=-1)throw new Exception("bounds not rejected");}finally{r.destroy(h);}
 }
}
