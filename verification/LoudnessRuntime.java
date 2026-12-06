package com.fathi.voicerecorder;
public class LoudnessRuntime {
 static {System.loadLibrary("vrloudness");}
 private native long create(int rate,int channels);
 private native void add(long s,float[] d,int frames);
 private native double[] finish(long s);
 private native void destroy(long s);
 double[] run(int rate,int ch,int frames,int chunk,boolean silent){long s=create(rate,ch);try{for(int at=0;at<frames;){int n=Math.min(chunk,frames-at);float[] a=new float[n*ch];for(int i=0;i<n;i++)for(int c=0;c<ch;c++)a[i*ch+c]=silent?0f:(float)(.1*Math.sin(2*Math.PI*1000*(at+i)/rate))*(c==0?1f:-1f);add(s,a,n);at+=n;}return finish(s);}finally{destroy(s);}}
 public static void main(String[] args){LoudnessRuntime m=new LoudnessRuntime();int cases=0;for(int rate:new int[]{8000,16000,44100,48000,96000,192000})for(int ch:new int[]{1,2}){double[] a=m.run(rate,ch,rate*8,4096,false),b=m.run(rate,ch,rate*8,137,false);for(int i=0;i<7;i++){if(!Double.isFinite(a[i])||Math.abs(a[i]-b[i])>1e-8)throw new AssertionError("fragment/rate "+rate+" index"+i+" "+a[i]+" "+b[i]);}if(a[1]<.09||a[1]>.13||Math.abs(a[0]+23.0-(ch==2?3.01:0))>.6)throw new AssertionError("level "+java.util.Arrays.toString(a));cases++;System.out.println(rate+"Hz "+ch+"ch "+java.util.Arrays.toString(a));}double[] z=m.run(48000,2,48000*4,4096,true);if(z[0]!=Double.NEGATIVE_INFINITY||z[1]!=0)throw new AssertionError("silence");cases++;double[] t=m.run(48000,1,4800,4096,false);if(t[2]!=Double.NEGATIVE_INFINITY||!Double.isNaN(t[6]))throw new AssertionError("short");cases++;System.out.println("PASS "+cases+" native JNI cases, source/generated stereo antiphase protected");}
}
