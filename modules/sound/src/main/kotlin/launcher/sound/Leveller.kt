package launcher.sound

/** Brings soft and far voices to the loudness that speech models know best, by following the loudest sound of late. */
class Leveller {
    private var loudest = SILENCE
    private var gain = 1f

    /** [piece], a tenth of a second, made louder or softer; little by little, so that it doesn't crackle. */
    fun level(piece: FloatArray): FloatArray {
        loudest = maxOf(loudest * FADE, loudness(piece))
        val before = gain
        gain = minOf(MOST_GAIN, WANTED / loudest)
        return FloatArray(piece.size) { i -> (piece[i] * (before + (gain - before) * i / piece.size)).coerceIn(-1f, 1f) }
    }

    private companion object {
        const val SILENCE = 0.0001f

        /** A loud sound is forgotten within a few seconds. */
        const val FADE = 0.93f
        const val WANTED = 0.07f
        const val MOST_GAIN = 63f
    }
}
