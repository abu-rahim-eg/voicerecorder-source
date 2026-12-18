package com.fathi.voicerecorder

/** Separates container/depth conversion from the effect's intentional sample/timeline changes. */
internal object WorkingAudioNotice {
 fun describe(info:WavIO.Info):String {
  require(info.sampleRate in 8000..192000 && info.channels in 1..2)
  val depth=when{info.encoding==3 && info.bits==32->"Input is already 32-bit float.";info.encoding==1 && info.bits in listOf(16,24)->"Input PCM${info.bits} samples are represented exactly in float before effects.";else->error("Unsupported working input")}
  return "Separate WAV output:32-bit float,${info.sampleRate} Hz,${info.channels} channels preserved. No sample-rate conversion or downmix. $depth Effects can change sample values or duration as described by the selected tool. No lossy codec encode. Original unchanged."
 }
 fun decoded(info:WavIO.Info):String = "Private decode ready: 32-bit float WAV, ${info.sampleRate} Hz, ${info.channels} channels. Decoded sample rate and mono/stereo are retained; no resampling or downmix. Phone decoder may supply 16-bit PCM before float representation. Decoding cannot restore lost detail or guarantee original high-depth precision. Original encoded file unchanged."
}
