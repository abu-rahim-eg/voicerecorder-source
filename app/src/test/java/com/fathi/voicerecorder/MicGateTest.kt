package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
class MicGateTest {
 private fun data(values:List<Float>,bits:Int):ByteArray {
  val b=ByteBuffer.allocate(values.size*bits/8).order(ByteOrder.LITTLE_ENDIAN)
  values.forEach {x ->when(bits) {32 ->b.putFloat(x);16 ->b.putShort((x*32768).toInt().toShort());else -> {val v=(x*8388608).toInt();repeat(3) {b.put((v ushr(it*8)).toByte())}}}};return b.array()
 }
 @Test fun disabledBypassAndZeroAmountAreExactForAllDepths() {
  for(bits in listOf(16,24,32))for(p in listOf(MicGate.Parameters(),MicGate.Parameters(enabled=true,bypass=true),MicGate.Parameters(enabled=true,amount=0))) {
   val b=data(listOf(-.8f,.1f,0f,.8f),bits);val before=b.copyOf();MicGate.Processor(p,16000,1,bits).process(b,b.size);assertArrayEquals(before,b)
  }
 }
 @Test fun gateSuppressesQuietThenOpensLinkedStereoWithoutRemovingFrames() {
  val b=data(listOf(.001f,-.001f,.2f,.001f),32);val length=b.size
  MicGate.Processor(MicGate.Parameters(enabled=true,thresholdDb=-30,attackMs=0),16000,2,32).process(b,b.size)
  val values=ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);assertTrue(kotlin.math.abs(values.getFloat(0))<.00001)
  assertEquals(.2f,values.getFloat(8),1e-7f);assertEquals(.001f,values.getFloat(12),1e-7f);assertEquals(length,b.size)
 }
 @Test fun holdAndReleaseCarryAcrossBlocks() {
  val gate=MicGate.Processor(MicGate.Parameters(enabled=true,attackMs=0,holdMs=10,releaseMs=1),1000,1,32)
  val loud=data(listOf(.2f),32);gate.process(loud,loud.size)
  val short=data(List(5){.0001f},32);gate.process(short,short.size);assertEquals(.0001f,ByteBuffer.wrap(short).order(ByteOrder.LITTLE_ENDIAN).getFloat(),1e-9f)
  val quiet=data(List(100){.0001f},32);gate.process(quiet,quiet.size);assertTrue(ByteBuffer.wrap(quiet).order(ByteOrder.LITTLE_ENDIAN).getFloat(quiet.size-4)<.000001f)
 }
 @Test fun unalignedInputRejectedBeforeMutation() {
  val b=data(listOf(.1f),32);val before=b.copyOf();try {MicGate.Processor(MicGate.Parameters(enabled=true),16000,1,32).process(b,3);fail()} catch(_:IllegalArgumentException) {};assertArrayEquals(before,b)
 }
}
