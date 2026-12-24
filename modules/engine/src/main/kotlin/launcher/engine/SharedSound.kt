package launcher.engine

import android.os.SharedMemory

/** Sound that crosses between processes: it is too large for an ordinary call. */
internal fun shared(samples: FloatArray): SharedMemory {
    val memory = SharedMemory.create("sound", samples.size.coerceAtLeast(1) * Float.SIZE_BYTES)
    val bytes = memory.mapReadWrite()
    bytes.asFloatBuffer().put(samples)
    SharedMemory.unmap(bytes)
    return memory
}

internal fun samplesIn(memory: SharedMemory): FloatArray {
    val bytes = memory.mapReadOnly()
    val samples = FloatArray(memory.size / Float.SIZE_BYTES)
    bytes.asFloatBuffer().get(samples)
    SharedMemory.unmap(bytes)
    return samples
}
