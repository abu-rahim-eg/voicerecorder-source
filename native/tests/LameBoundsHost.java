package com.fathi.voicerecorder;
import java.lang.reflect.*;
public class LameBoundsHost {
 public static void main(String[] args)throws Exception {
  try(LameRuntime runtime=new LameRuntime(48000,2,128)){
   Field state=LameRuntime.class.getDeclaredField("state");state.setAccessible(true);long handle=state.getLong(runtime);
   Method encode=LameRuntime.class.getDeclaredMethod("encode",long.class,short[].class,int.class,int.class,byte[].class);encode.setAccessible(true);
   for(int frames:new int[]{-1,0,65537,Integer.MAX_VALUE,1073741824}){
    int result=(int)encode.invoke(runtime,handle,new short[2],frames,2,new byte[8192]);if(result!=-10)throw new AssertionError("native accepted frames="+frames);
    try{runtime.encode(new short[2],frames,2,new byte[8192]);throw new AssertionError("wrapper accepted");}catch(IllegalArgumentException expected){}
   }
   int result=(int)encode.invoke(runtime,handle,new short[1],1,2,new byte[8192]);if(result!=-10)throw new AssertionError("short input accepted");
   if(runtime.encode(new short[2],1,2,new byte[8192])<0)throw new AssertionError("valid call failed after refused calls");
  }
  System.out.println("PASS LAME JNI frame bounds, overflow/short-array refusal and subsequent valid call. Host only.");
 }
}
