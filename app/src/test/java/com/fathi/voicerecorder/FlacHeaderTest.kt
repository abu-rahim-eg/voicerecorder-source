package com.fathi.voicerecorder
import org.junit.Test

class FlacHeaderTest {
 private fun header(rate: Int=44100,channels: Int=2,bits: Int=16): ByteArray {
  val bytes=ByteArray(42);"fLaC".toByteArray().copyInto(bytes);bytes[4]=128.toByte();bytes[7]=34
  var packed=(rate.toLong() shl 44) or ((channels-1).toLong() shl 41) or ((bits-1).toLong() shl 36)
  for(i in 25 downTo 18) { bytes[i]=packed.toByte();packed=packed ushr 8 };return bytes
 }
 @Test fun validatesNativeHeaderWithSamePcmShape() { FlacHeader.validate(header(),44100,2,16) }
 @Test(expected=IllegalArgumentException::class) fun refusesWrongRate() { FlacHeader.validate(header(48000),44100,2,16) }
 @Test(expected=IllegalArgumentException::class) fun refusesWrongDepth() { FlacHeader.validate(header(bits=24),44100,2,16) }
 @Test(expected=IllegalArgumentException::class) fun refusesIncompleteMetadata() { val bytes=header();bytes[4]=0;FlacHeader.validate(bytes,44100,2,16) }
 @Test(expected=IllegalArgumentException::class) fun refusesMissingMarker() { val bytes=header();bytes[0]=0;FlacHeader.validate(bytes,44100,2,16) }
}
