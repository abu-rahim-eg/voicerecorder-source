package com.fathi.voicerecorder

/** The sentence a tool gives when one of its settings is out of range: which setting, what it may be, and that nothing
 * was changed. The processors used to say one lumped sentence, "settings outside supported range", which told a blind
 * user nothing about which field to fix and left him unsure whether his file had been touched. */
internal object SettingsRefusal {
 fun say(setting:String,range:String)="The "+setting+" has to be "+range+". Nothing was changed."
}
