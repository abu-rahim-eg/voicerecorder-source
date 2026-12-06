package com.fathi.voicerecorder;
import java.io.*;
import java.nio.file.*;
import java.lang.reflect.*;
import java.util.*;
/** Native create path is tested directly to cover a target appearing after Kotlin precheck. */
public class VorbisCreateHost {
 public static void main(String[] args)throws Exception {
  System.load(args[0]);Path root=Files.createTempDirectory("vorbis-create");
  try {
   VorbisRuntime encoder=new VorbisRuntime(root.resolve("owner.ogg").toFile(),48000,2,128);
   try {
   Method create=VorbisRuntime.class.getDeclaredMethod("create",String.class,int.class,int.class,int.class,int.class);create.setAccessible(true);
   Method destroy=VorbisRuntime.class.getDeclaredMethod("destroy",long.class);destroy.setAccessible(true);
   Path original=root.resolve("existing.ogg");byte[] prior={1,2,3,4,5};Files.write(original,prior);
   for(Path target:new Path[]{original,root.resolve("link.ogg")}) {
    if(!target.equals(original))Files.createSymbolicLink(target,original);
    long handle=(long)create.invoke(encoder,target.toString(),48000,2,128,123);
    if(handle!=0){destroy.invoke(encoder,handle);throw new AssertionError("existing target accepted");}
    if(!Arrays.equals(prior,Files.readAllBytes(original)))throw new AssertionError("existing bytes changed");
   }
   Path fresh=root.resolve("new.ogg");long handle=(long)create.invoke(encoder,fresh.toString(),48000,2,128,124);
   if(handle==0)throw new AssertionError("fresh target failed");destroy.invoke(encoder,handle);
   System.out.println("PASS native exclusive-create refuses existing file/symlink unchanged; fresh target succeeds. Host only.");
   }finally{encoder.close();}
  }finally{try(java.util.stream.Stream<Path> paths=Files.walk(root)){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.delete(p);}catch(IOException e){throw new UncheckedIOException(e);}});}}
 }
}
