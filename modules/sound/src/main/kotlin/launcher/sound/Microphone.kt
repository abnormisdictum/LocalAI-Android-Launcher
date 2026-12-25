package launcher.sound

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import launcher.contracts.Problem
import launcher.contracts.Sound

/** Records from the microphone and plays sound. */
class SoundBox(private val context: Context) {

    /** The microphone in pieces of a tenth of a second, for as long as they are collected. The permission is the caller's to ask for. */
    fun microphone(): Flow<FloatArray> = flow {
        val record = openMicrophone()
        try {
            record.startRecording()
            while (currentCoroutineContext().isActive) emit(piece(record))
        } finally {
            record.release()
        }
    }.flowOn(Dispatchers.IO)

    /** Plays each of [sentences] as its pieces arrive, one after the other. */
    suspend fun play(sentences: Flow<Flow<Sound>>) = overOtherSound(context) { sentences.collect(::playSentence) }

    @SuppressLint("MissingPermission")
    private fun openMicrophone(): AudioRecord {
        val size = maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT), RATE * BYTES)
        val record = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT, size)
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw Problem("The microphone isn't available. Another app may be using it.")
        }
        return record
    }

    private fun piece(record: AudioRecord): FloatArray {
        val samples = FloatArray(RATE / 10)
        val read = record.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
        if (read < 0) throw Problem("The microphone stopped.")
        return samples.copyOf(read)
    }

    companion object {
        /** The rate speech models listen at. */
        const val RATE = 16_000
        private const val BYTES = 4
    }
}

/** How loud [piece] is, from 0 (silence) to 1. */
fun loudness(piece: FloatArray): Float = if (piece.isEmpty()) 0f else sqrt(piece.fold(0f) { sum, sample -> sum + sample * sample } / piece.size)
