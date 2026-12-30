package com.razhalpox.iptvtablette.player

/** Réglages du lecteur au moment où il est créé (les mêmes que sur Android). [buffer] : 0 petit, 1 moyen, 2 grand. */
class PlayerOptions(
    val buffer: Int = 1,
    val softAudio: Boolean = false,
    val softVideo: Boolean = false,
    val passthrough: Boolean = true,
    val audioDelayMs: Int = 0,
    val audioFocus: Boolean = true,
    val keepBehindMs: Int = 0,
)
