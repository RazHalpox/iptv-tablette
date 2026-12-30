package android.media

import com.razhalpox.iptvtablette.apple.Volume

/** Volume de Lunar TV (Apple ne laisse pas une appli changer celui de l'appareil). */
class AudioManager {
    fun getStreamMaxVolume(@Suppress("UNUSED_PARAMETER") stream: Int): Int = 100
    fun getStreamVolume(@Suppress("UNUSED_PARAMETER") stream: Int): Int = (Volume.niveau * 100).toInt()
    fun setStreamVolume(@Suppress("UNUSED_PARAMETER") stream: Int, value: Int, @Suppress("UNUSED_PARAMETER") flags: Int) = Volume.regler(value / 100f)

    fun requestAudioFocus(@Suppress("UNUSED_PARAMETER") r: AudioFocusRequest) = Unit
    fun abandonAudioFocusRequest(@Suppress("UNUSED_PARAMETER") r: AudioFocusRequest) = Unit

    companion object {
        const val STREAM_MUSIC = 3
        const val AUDIOFOCUS_GAIN = 1
    }
}

class AudioFocusRequest private constructor() {
    class Builder(@Suppress("UNUSED_PARAMETER") gain: Int) {
        fun setAudioAttributes(@Suppress("UNUSED_PARAMETER") a: AudioAttributes) = this
        fun build() = AudioFocusRequest()
    }
}

class AudioAttributes private constructor() {
    class Builder {
        fun setUsage(@Suppress("UNUSED_PARAMETER") u: Int) = this
        fun setContentType(@Suppress("UNUSED_PARAMETER") t: Int) = this
        fun build() = AudioAttributes()
    }

    companion object {
        const val USAGE_MEDIA = 1
        const val CONTENT_TYPE_MOVIE = 3
    }
}
