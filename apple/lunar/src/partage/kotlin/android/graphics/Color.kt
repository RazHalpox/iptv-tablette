package android.graphics

import kotlin.math.abs
import kotlin.math.roundToInt

object Color {
    /** [hsv] : teinte (0 à 360), saturation et luminosité (0 à 1). */
    fun HSVToColor(hsv: FloatArray): Int {
        val (h, s, v) = hsv
        val c = v * s
        val x = c * (1 - abs((h / 60f) % 2 - 1))
        val m = v - c
        val (r, g, b) = when ((h / 60f).toInt() % 6) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun p(f: Float) = ((f + m) * 255f).roundToInt().coerceIn(0, 255)
        return (255 shl 24) or (p(r) shl 16) or (p(g) shl 8) or p(b)
    }

    fun colorToHSV(color: Int, hsv: FloatArray) {
        val r = (color shr 16 and 255) / 255f
        val g = (color shr 8 and 255) / 255f
        val b = (color and 255) / 255f
        val max = maxOf(r, g, b)
        val d = max - minOf(r, g, b)
        hsv[0] = when {
            d == 0f -> 0f
            max == r -> 60f * (((g - b) / d + 6f) % 6f)
            max == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        hsv[1] = if (max == 0f) 0f else d / max
        hsv[2] = max
    }
}
