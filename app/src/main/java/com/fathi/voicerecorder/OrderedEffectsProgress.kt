package com.fathi.voicerecorder
/** Stage counts are not time estimates or percentage-of-work claims. */
internal object OrderedEffectsProgress {
 fun stage(index:Int,total:Int,label:String,bypassed:Boolean):String {
  require(total>0 && index in 0 until total && label.isNotBlank())
  return "Filter ${index+1} of $total: $label. "+if(bypassed)"Bypassed." else "Processing. No time estimate available."
 }
}
