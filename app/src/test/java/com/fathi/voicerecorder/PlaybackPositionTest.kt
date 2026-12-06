package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class PlaybackPositionTest {
 @Test fun ordinarySeeksClampToTimeline(){
  assertEquals(0L,PlaybackPosition.shift(2000,-5000,10000));assertEquals(10000L,PlaybackPosition.shift(9000,5000,10000));assertEquals(7000L,PlaybackPosition.shift(2000,5000,10000))
 }
 @Test fun unknownNegativeDurationNeverPublishesNegativePosition(){
  for(position in listOf(Long.MIN_VALUE,-1,0,Long.MAX_VALUE))assertEquals(0L,PlaybackPosition.shift(position,5000,-1))
 }
 @Test fun longExtremesCannotWrap(){
  assertEquals(Long.MAX_VALUE,PlaybackPosition.shift(Long.MAX_VALUE-1,5000,Long.MAX_VALUE))
  assertEquals(0L,PlaybackPosition.shift(5000,Long.MIN_VALUE,Long.MAX_VALUE))
  assertEquals(Long.MAX_VALUE,PlaybackPosition.shift(1,Long.MAX_VALUE,Long.MAX_VALUE))
  assertEquals(0L,PlaybackPosition.shift(Long.MIN_VALUE,-5000,Long.MAX_VALUE))
 }
 @Test fun everyOutputStaysInBoundsAndDirection(){
  val values=listOf(Long.MIN_VALUE,-5000L,-1L,0L,1L,5000L,Long.MAX_VALUE)
  for(duration in values)for(position in values)for(delta in values){
   val at=PlaybackPosition.clamp(position,duration);val result=PlaybackPosition.shift(position,delta,duration)
   assertTrue(result>=0 && result<=duration.coerceAtLeast(0))
   if(delta>=0)assertTrue(result>=at) else assertTrue(result<=at)
  }
 }
}
