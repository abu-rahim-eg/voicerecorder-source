package com.fathi.voicerecorder

/** A playback failure in words. The player's code name is a developer constant ("ERROR_CODE_DECODER_INIT_FAILED"),
 * and a blind user hears the whole sentence, so it is turned into something that can be understood. */
internal object PlaybackError {
    fun spoken(codeName: String): String = when (codeName) {
        "ERROR_CODE_IO_FILE_NOT_FOUND" -> "the file was not found"
        "ERROR_CODE_IO_NO_PERMISSION" -> "the file cannot be read, permission is missing"
        "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED", "ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT" -> "the connection failed"
        "ERROR_CODE_IO_BAD_HTTP_STATUS" -> "the server refused the request"
        "ERROR_CODE_IO_UNSPECIFIED", "ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE" -> "the file could not be read"
        "ERROR_CODE_PARSING_CONTAINER_MALFORMED", "ERROR_CODE_PARSING_MANIFEST_MALFORMED" -> "the file is damaged"
        "ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED", "ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED" -> "this file is not a format the player can read"
        "ERROR_CODE_DECODER_INIT_FAILED", "ERROR_CODE_DECODING_FAILED" -> "the audio could not be decoded"
        "ERROR_CODE_DECODER_QUERY_FAILED" -> "the audio decoder did not answer"
        "ERROR_CODE_DECODING_FORMAT_UNSUPPORTED", "ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES" -> "this audio format is not supported here"
        "ERROR_CODE_AUDIO_TRACK_INIT_FAILED", "ERROR_CODE_AUDIO_TRACK_WRITE_FAILED" -> "the audio output failed"
        "ERROR_CODE_TIMEOUT" -> "it took too long"
        "ERROR_CODE_UNSPECIFIED" -> "the player stopped for an unknown reason"
        else -> "the player reported " + codeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')
    }
}
