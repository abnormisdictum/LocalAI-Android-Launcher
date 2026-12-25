package launcher.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import launcher.contracts.Sound

/** Plays the [pieces] of a sentence as they arrive, and returns when all of it was heard. Cancelling stops it at once. */
internal suspend fun playSentence(pieces: Flow<Sound>) = withContext(Dispatchers.IO) {
    var speaker: Speaker? = null
    try {
        pieces.collect { piece ->
            // Another voice steps in when the first one fails, and it may have another rate.
            if (speaker?.rate != piece.rate) {
                speaker?.finish()
                speaker = Speaker(piece.rate)
            }
            speaker?.play(piece.samples)
        }
        speaker?.finish()
    } finally {
        speaker?.release()
    }
}

/** Android's speaker for sound at [rate]. */
private class Speaker(val rate: Int) {
    private val track = track(rate).apply { play() }
    private var given = 0

    suspend fun play(samples: FloatArray) {
        write(samples)
        given += samples.size
    }

    /** Waits until all was heard. The speaker starts only once it has enough sound: the silence makes sure of that for short words. */
    suspend fun finish() {
        write(FloatArray(rate / 2))
        var waited = 0
        while (track.playbackHeadPosition < given && waited < MOST_WAIT_MS) {
            delay(STEP_MS.toLong())
            waited += STEP_MS
        }
        release()
    }

    fun release() = track.release()

    private suspend fun write(samples: FloatArray) {
        var written = 0
        while (written < samples.size) {
            currentCoroutineContext().ensureActive()
            val count = track.write(samples, written, minOf(rate / 10, samples.size - written), AudioTrack.WRITE_BLOCKING)
            check(count > 0) { "The speaker stopped ($count)" }
            written += count
        }
    }
}

private fun track(rate: Int) = AudioTrack.Builder().setAudioAttributes(VOICE)
    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
    .setBufferSizeInBytes(rate * 2).setTransferMode(AudioTrack.MODE_STREAM).build()
    // Without this, the first half second of sound would have to be there before any of it is heard.
    .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) startThresholdInFrames = rate / 5 }

/** Runs [block] while other apps play more softly. */
internal suspend fun <T> overOtherSound(context: Context, block: suspend () -> T): T {
    val audio = context.getSystemService(AudioManager::class.java)
    val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(VOICE).build()
    audio.requestAudioFocus(focus)
    try {
        return block()
    } finally {
        audio.abandonAudioFocusRequest(focus)
    }
}

private val VOICE: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
private const val STEP_MS = 20
private const val MOST_WAIT_MS = 1_500
