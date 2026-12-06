package com.fathi.voicerecorder;
import java.lang.reflect.*;
import java.util.*;
public class WebrtcRuntimeHost {
 public static void main(String[] args)throws Exception {
  int cases=0;
  for(int rate:new int[]{8000,16000})for(int policy=0;policy<=3;policy++) {
   short[] input=new short[rate/100];Random random=new Random(129+rate);
   try(WebrtcRuntime a=new WebrtcRuntime(rate,policy);WebrtcRuntime b=new WebrtcRuntime(rate,policy)){
    for(int frame=0;frame<100;frame++){
     for(int i=0;i<input.length;i++)input[i]=(short)(random.nextInt(16001)-8000);
     short[] x=input.clone(),y=input.clone();a.process(x);b.process(y);if(!Arrays.equals(x,y))throw new AssertionError("non deterministic independent lanes");
    }
    try{a.process(new short[input.length-1]);throw new AssertionError("short accepted");}catch(IllegalArgumentException expected){}
    Field state=WebrtcRuntime.class.getDeclaredField("state");state.setAccessible(true);
    Method process=WebrtcRuntime.class.getDeclaredMethod("process",long.class,short[].class);process.setAccessible(true);
    long handle=state.getLong(a);
    for(short[] bad:new short[][]{null,new short[1],new short[input.length+1]})if((int)process.invoke(a,handle,bad)!=-1)throw new AssertionError("bad native array accepted");
    if((int)process.invoke(a,0L,input)!=-1)throw new AssertionError("null handle accepted");
    a.process(new short[input.length]);a.close();a.close();
    try{a.process(input);throw new AssertionError("closed accepted");}catch(IllegalStateException expected){}
    cases++;
   }
  }
  for(int rate:new int[]{0,7999,32000,44100,48000})try{new WebrtcRuntime(rate,2);throw new AssertionError("bad rate accepted");}catch(IllegalArgumentException expected){}
  for(int policy:new int[]{-1,4,Integer.MAX_VALUE})try{new WebrtcRuntime(16000,policy);throw new AssertionError("bad policy accepted");}catch(IllegalArgumentException expected){}
  System.out.println("PASS actual Kotlin/JNI WebRTC runtime: "+cases+" rate/policy combinations, independent lanes, invalid arrays/handles/rates/policies, close idempotence and closed refusal. Host only.");
 }
}
