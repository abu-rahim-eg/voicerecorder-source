package com.fathi.voicerecorder

/** Disk checks are advisory, not reservations; other processes can consume space afterward. */
internal object AudioStorageBudget {
 val RESERVE:Long get()=AppLimits.get(AppLimits.Key.RESERVE_MB)*1024L*1024
 const val CHECK_INTERVAL=4L*1024*1024
 fun floatWaveBytes(durationUs:Long,rate:Int,channels:Int):Long {
  require(durationUs>0 && rate in 8000..192000 && channels in 1..2)
  val micros=java.math.BigInteger.valueOf(durationUs)
  val frames=micros.multiply(java.math.BigInteger.valueOf(rate.toLong())).add(java.math.BigInteger.valueOf(999999)).divide(java.math.BigInteger.valueOf(1000000))
  val bytes=frames.multiply(java.math.BigInteger.valueOf(channels*4L)).add(java.math.BigInteger.valueOf(44))
  require(bytes<=java.math.BigInteger.valueOf(0xffffffffL+8)){"Estimated decoded audio exceeds RIFF limit"}
  return bytes.toLong()
 }
 fun requireFree(available:Long,nextBytes:Long){
  require(available>=0 && nextBytes>=0)
  require(nextBytes<=Long.MAX_VALUE-RESERVE){"Temporary storage estimate overflow"}
  // Zero means unknown on some providers/filesystems, not proof of empty storage.
  require(available==0L || available>=nextBytes+RESERVE){"Not enough free temporary storage; original audio is unchanged"}
 }
}
