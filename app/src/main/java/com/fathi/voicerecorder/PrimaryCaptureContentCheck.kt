package com.fathi.voicerecorder
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.CancellationException

/** Explicit read-only current content check. Never repairs or writes the provider document. */
internal object PrimaryCaptureContentCheck{
 fun verify(entry:PrimaryCaptureRegistry.Entry,input:InputStream,cancelled:()->Boolean={false}){
  entry.validate();val digest=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(65536);var count=0L;var emptyReads=0
  while(true){if(cancelled())throw CancellationException("Primary verification cancelled");val n=input.read(buffer);if(n<0)break;if(n==0){check(++emptyReads<=16){"Primary provider made no read progress"};continue};emptyReads=0;check(n.toLong()<=entry.bytes-count){"Primary document grew or contents changed"};digest.update(buffer,0,n);count+=n}
  if(cancelled())throw CancellationException("Primary verification cancelled")
  check(count==entry.bytes && digest.digest().joinToString(""){"%02x".format(it)}==entry.sha256){"Primary contents no longer match saved verification"}
  if(cancelled())throw CancellationException("Primary verification cancelled")
 }
}
