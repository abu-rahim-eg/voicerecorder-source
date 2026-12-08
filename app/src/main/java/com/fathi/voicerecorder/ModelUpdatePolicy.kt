package com.fathi.voicerecorder

import java.io.InputStream
import java.util.concurrent.CancellationException

/** Fixed owner metadata only. A changed revision is a review candidate, never an install grant. */
internal object ModelUpdatePolicy {
 val INTERVAL:Long get()=AppLimits.get(AppLimits.Key.MODEL_CHECK_HOURS)*60*60*1000L
 data class Watch(val name:String,val endpoint:String,val pinnedObject:String,val pinnedBytes:Long?,val field:String)
 val watches=listOf(
  Watch("Silero VAD","https://api.github.com/repos/snakers4/silero-vad/contents/src/silero_vad/data/silero_vad.onnx","80c5592ef1f4c9ede3e357bbd02eb863358a6a9d",2327524,"sha"),
  Watch("GTCRN","https://api.github.com/repos/Xiaobin-Rong/gtcrn/contents/stream/onnx_models/gtcrn_simple.onnx","015454eef64bd4328e6ff4946c231d4a4a632e93",535190,"sha"),
  Watch("Room dereverb","https://huggingface.co/api/models/audiojs/dereverb-room","b4c2d14da9f2199099656195b06fd8253fd16e1d",null,"sha")
 )
 enum class Status { SAME_PINNED_OBJECT, UPSTREAM_CHANGE_REQUIRES_REVIEW }
 /** The comparison result said in words, so no enum name reaches the user. */
 fun spoken(status:Status):String=when(status){Status.SAME_PINNED_OBJECT->"same as the installed pin";Status.UPSTREAM_CHANGE_REQUIRES_REVIEW->"the source changed, review needed"}
 fun compare(watch:Watch,objectId:String,bytes:Long?):Status {
  require(watch in watches && objectId.matches(Regex("[0-9a-f]{40}"))) {"Invalid update metadata"}
  if(watch.pinnedBytes!=null)require(bytes!=null && bytes>0) {"Missing model metadata size"}
  return if(objectId==watch.pinnedObject && (watch.pinnedBytes==null || bytes==watch.pinnedBytes))Status.SAME_PINNED_OBJECT else Status.UPSTREAM_CHANGE_REQUIRES_REVIEW
 }
 fun due(now:Long,lastAttempt:Long)=now>0 && (lastAttempt<=0 || now<lastAttempt || now-lastAttempt>=INTERVAL)
 fun bounded(input:InputStream,cancelled:()->Boolean={false}):String {
  val result=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192);var empty=0
  while(true){if(cancelled())throw CancellationException("Update check cancelled");val n=input.read(buffer);if(n<0)break;if(n==0){check(++empty<=16){"Update metadata stalled"};continue};empty=0;require(n<=2097152-result.size()){"Update metadata too large"};result.write(buffer,0,n)}
  if(cancelled())throw CancellationException("Update check cancelled")
  return Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(result.toByteArray())).toString()
 }
}
