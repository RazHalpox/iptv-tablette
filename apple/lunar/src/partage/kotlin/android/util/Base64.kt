package android.util

import kotlin.io.encoding.ExperimentalEncodingApi

object Base64 {
    const val DEFAULT = 0

    /** Refuse ce qui n'est pas du base64 (comme Android) ; les fins de ligne sont acceptées. */
    @OptIn(ExperimentalEncodingApi::class)
    fun decode(s: String, @Suppress("UNUSED_PARAMETER") flags: Int): ByteArray {
        val net = s.filterNot { it == '\n' || it == '\r' || it == ' ' || it == '\t' }
        return kotlin.io.encoding.Base64.withPadding(kotlin.io.encoding.Base64.PaddingOption.PRESENT_OPTIONAL).decode(net)
    }
}
