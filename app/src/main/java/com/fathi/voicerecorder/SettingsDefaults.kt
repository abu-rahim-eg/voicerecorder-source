package com.fathi.voicerecorder

/**
 * Pure rules for turning a saved settings combination into one the chosen format can actually record,
 * so every correction can be said out loud instead of happening silently.
 */
internal object SettingsNormalization {

 data class Result(
  val sampleRate:Int,
  val bitDepth:Int,
  val bitRate:Int,
  val stereo:Boolean,
  val changes:List<String>
 )

 /** 48000 to "48 kilohertz", 44100 to "44100 hertz", 8000 to "8 kilohertz". Said in words, with no decimal: a rate
  * read out as "44.1 kHz" is a decimal and two letters, and this line is spoken on the record screen. */
 fun rateText(rate:Int):String {
  if(rate<=0)return rate.toString()+" hertz"
  return if(rate%1000==0)(rate/1000).toString()+" kilohertz" else rate.toString()+" hertz"
 }

 fun formatName(format:Format):String=format.label.substringBefore(" (")

 fun normalize(format:Format,sampleRate:Int,bitDepth:Int,bitRate:Int,stereo:Boolean):Result {
  val changes=ArrayList<String>()
  val name=formatName(format)
  var rate=sampleRate
  var depth=bitDepth
  var bits=bitRate
  var channels=stereo
  if(rate !in format.sampleRates) {
   rate=format.sampleRates.first()
   changes+="Sample rate changed from "+rateText(sampleRate)+" to "+rateText(rate)+", because "+name+" does not offer "+rateText(sampleRate)+"."
  }
  val depths=format.availableBitDepths
  if(depths.isNotEmpty() && depth !in depths) {
   depth=depths.first()
   changes+="Bit depth changed from "+bitDepth+" bit to "+depth+" bit, because "+name+" does not offer "+bitDepth+" bit."
  }
  if(format.bitRates.isNotEmpty() && bits !in format.bitRates) {
   bits=format.bitRates.firstOrNull{it==128} ?: format.bitRates.first()
   changes+="Bit rate changed from "+bitRate+" kbps to "+bits+" kbps, because "+name+" does not offer "+bitRate+" kbps."
  }
  if(format==Format.AMR && channels) {
   channels=false
   changes+="Channels changed from stereo to mono, because AMR is a mono format."
  }
  return Result(rate,depth,bits,channels,changes)
 }
}

/**
 * The saved starting values for split at pauses. Every field is written and read here,
 * so a setting can never be saved and then come back as something else.
 */
internal object PauseDefaults {
 const val MS="pauseMs"
 const val THRESHOLD="pauseThresholdDb"
 const val MIN="pauseMinPieceMs"
 const val PAD="pausePaddingMs"
 const val KEEP="pauseKeepPauses"

 fun keys():List<String> = listOf(MS,THRESHOLD,MIN,PAD,KEEP)

 fun decode(values:Map<String,Any?>):PauseSplit.Params {
  val d=PauseSplit.Params()
  val params=PauseSplit.Params(
   (values[MS] as? Int) ?: d.pauseMs,
   ((values[THRESHOLD] as? Number) ?: d.thresholdDb).toDouble(),
   (values[MIN] as? Int) ?: d.minPieceMs,
   (values[PAD] as? Int) ?: d.paddingMs,
   (values[KEEP] as? Boolean) ?: d.keepPauses
  )
  params.validate()
  return params
 }

 fun encode(params:PauseSplit.Params):Map<String,Any> = linkedMapOf(
  MS to params.pauseMs,
  THRESHOLD to params.thresholdDb.toFloat(),
  MIN to params.minPieceMs,
  PAD to params.paddingMs,
  KEEP to params.keepPauses
 )
}
