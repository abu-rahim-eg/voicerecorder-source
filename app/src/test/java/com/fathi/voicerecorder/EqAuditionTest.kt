package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class EqAuditionTest {
 @Test fun inputResultAndDifferenceAreAlignedAndReconstructInput() {
  for (dry in listOf(-.7f,0f,.9f)) for(wet in listOf(-.3f,0f,.6f)) {
   assertEquals(dry, EqAudition.INPUT.sample(dry,wet),0f)
   assertEquals(wet, EqAudition.RESULT.sample(dry,wet),0f)
   assertEquals(dry, EqAudition.RESULT.sample(dry,wet)+EqAudition.DIFFERENCE.sample(dry,wet),.000001f)
  }
 }
 @Test fun eachBandSoloProducesBandpassAndTurningItOffRestoresNeutral() {
  val engine=EqEngine(); val chain=EqChain(engine)
  for (band in engine.bands) {
   band.solo=true;chain.reset();chain.prepare(1,48000)
   val output=chain.process(1f,0)
   assertTrue("Solo band "+band.id, output.isFinite() && output != 1f)
   band.solo=false;chain.reset();chain.prepare(1,48000);assertEquals(1f,chain.process(1f,0),0f)
  }
 }
}
