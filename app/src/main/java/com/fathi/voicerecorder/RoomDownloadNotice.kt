package com.fathi.voicerecorder

/** Acknowledgement is pinned to the model, source and notice revision, not a legal clearance. */
internal object RoomDownloadNotice {
 const val REVISION="room-personal-comparison-v1"
 const val SOURCE="https://huggingface.co/audiojs/dereverb-room/blob/b4c2d14da9f2199099656195b06fd8253fd16e1d/README.md"
 const val LICENSE="GPL-3.0"
 const val PURPOSE="I am integrating and downloading this model for personal use and personal programming, to compare the same room-removal effect with another filter. I am not doing this for commerce or distribution."
 const val WARNING="This records my intended use only. Personal use is not a licence exemption or distribution clearance. GPL-3.0 terms still apply where applicable. Redistribution and app/model licence compatibility have not been cleared."
 fun key()=REVISION+"/"+RoomModel.SHA+"/"+RoomModel.URL
 fun accepted(saved:String?)=saved==key()
}
