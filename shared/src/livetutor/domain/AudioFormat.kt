package de.franzsw.ststutor.livetutor.domain

enum class PcmEncoding {
    PCM_16BIT,
}

data class AudioFormat(
    val sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
    val channels: Int = DEFAULT_CHANNELS,
    val encoding: PcmEncoding = PcmEncoding.PCM_16BIT,
) {
    init {
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(channels > 0) { "channels must be positive" }
    }

    companion object {
        const val DEFAULT_SAMPLE_RATE_HZ = 24_000
        const val DEFAULT_CHANNELS = 1
    }
}
