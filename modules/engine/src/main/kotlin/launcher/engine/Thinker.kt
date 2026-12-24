package launcher.engine

/** An AI model in memory, read from the open [file]. The work is done in cpp/thinker.cpp. */
internal class Thinker(file: Int) : AutoCloseable {
    private val at = load(file)

    fun answer(messages: ByteArray, tools: ByteArray, listener: IWords): ByteArray = answer(at, messages, tools, listener)

    fun stop() = stop(at)

    override fun close() = free(at)

    private external fun load(file: Int): Long
    private external fun answer(at: Long, messages: ByteArray, tools: ByteArray, listener: IWords): ByteArray
    private external fun stop(at: Long)
    private external fun free(at: Long)

    companion object {
        init { System.loadLibrary("thinker") }
    }
}
