package com.fathi.voicerecorder;
public class VorbisRuntime {
 private native long create(String path,int rate,int channels,int kbps,int serial);
 private native int write(long h,short[] samples,int frames);
 private native int finish(long h);
 private native void destroy(long h);
 public static void main(String[] args){System.load(args[0]);VorbisRuntime v=new VorbisRuntime();int rate=args.length>3?Integer.parseInt(args[3]):48000,channels=Integer.parseInt(args[2]);int kbps=args.length>4?Integer.parseInt(args[4]):128;long h=v.create(args[1],rate,channels,kbps,123456);if(h==0)throw new AssertionError("create");try{for(int block=0;block<rate/1000;block++){short[] pcm=new short[1000*channels];for(int i=0;i<1000;i++)for(int c=0;c<channels;c++)pcm[i*channels+c]=(short)(12000*Math.sin(2*Math.PI*(c==0?440:880)*(block*1000+i)/rate));if(v.write(h,pcm,1000)!=0)throw new AssertionError("write");}if(v.finish(h)!=0)throw new AssertionError("finish");}finally{v.destroy(h);}}
}
