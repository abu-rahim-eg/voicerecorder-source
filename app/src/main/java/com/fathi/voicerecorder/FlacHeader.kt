package com.fathi.voicerecorder

/** Standard FLAC marker/metadata validation. Not an audio decoder. */
internal object FlacHeader {
    fun validate(bytes: ByteArray,rate: Int,channels: Int,bits: Int) {
        require(bytes.size>=42 && String(bytes,0,4,Charsets.US_ASCII)=="fLaC") { "Missing native FLAC stream marker" }
        require(bytes[4].toInt() and 127==0 && bytes[5].toInt()==0 && bytes[6].toInt()==0 && bytes[7].toInt()==34) { "Missing FLAC STREAMINFO" }
        val value=(18..25).fold(0L) { acc,i -> (acc shl 8) or (bytes[i].toLong() and 255) }
        require((value ushr 44).toInt()==rate && ((value ushr 41) and 7).toInt()+1==channels && ((value ushr 36) and 31).toInt()+1==bits) { "FLAC encoder changed PCM format" }
        var offset=4;var last=false
        while(!last) {
            require(offset+4<=bytes.size) { "Truncated FLAC metadata" }
            last=bytes[offset].toInt() and 128!=0
            val size=((bytes[offset+1].toInt() and 255) shl 16) or ((bytes[offset+2].toInt() and 255) shl 8) or (bytes[offset+3].toInt() and 255)
            offset+=4+size;require(offset<=bytes.size) { "Truncated FLAC metadata payload" }
        }
        require(offset==bytes.size) { "Unexpected data inside FLAC codec header" }
    }
}
