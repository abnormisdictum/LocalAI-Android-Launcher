package launcher.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import launcher.contracts.Sound

/** Plays [sound] as an assistant's voice, and returns when all of it was heard. Cancelling stops it at once. */
internal suspend fun playSound(sound: Sound) = withContext(Dispatchers.IO) {
    val track = track(sound.rate)
    // The speaker starts only once its buffer fills up: the silence at the end makes sure of that for short words.
    val samples = sound.samples + FloatArray(sound.rate / 2)
    try {
        track.play()
        var written = 0
        while (written < samples.size) {
            ensureActive()
            val count = track.write(samples, written, minOf(sound.rate / 10, samples.size - written), AudioTrack.WRITE_BLOCKING)
            check(count > 0) { "The speaker stopped ($count)" }
            written += count
        }
        waitUntilHeard(track, sound)
    } finally {
        track.release()
    }
}

/** The last of the sound is still in the speaker's buffer when all of it is written. */
private suspend fun waitUntilHeard(track: AudioTrack, sound: Sound) {
    var waited = 0
    while (track.playbackHeadPosition < sound.samples.size && waited < MOST_WAIT_MS) {
        delay(STEP_MS.toLong())
        waited += STEP_MS
    }
}

private fun track(rate: Int) = AudioTrack.Builder().setAudioAttributes(VOICE)
    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
    .setBufferSizeInBytes(rate * 2).setTransferMode(AudioTrack.MODE_STREAM).build()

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
