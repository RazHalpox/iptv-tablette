@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package java.security

class SecureRandom {
    fun nextInt(limite: Int): Int = platform.posix.arc4random_uniform(limite.toUInt()).toInt()
}
