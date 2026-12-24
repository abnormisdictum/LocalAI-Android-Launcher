package launcher.engine

/** An AI model in memory, read from the open [file] for its first [request]. The work is done in cpp/thinker.cpp. */
internal class Thinker(file: Int, request: Int) : AutoCloseable {
    private val at = load(file, request)

    fun answer(request: Int, messages: ByteArray, tools: ByteArray, listener: IWords): ByteArray = answer(at, request, messages, tools, listener)

    override fun close() = free(at)

    private external fun load(file: Int, request: Int): Long
    private external fun answer(at: Long, request: Int, messages: ByteArray, tools: ByteArray, listener: IWords): ByteArray
    private external fun free(at: Long)

    companion object {
        init { System.loadLibrary("thinker") }

        /** Ends [request], also while the model is still being read for it. */
        external fun stop(request: Int)
    }
}
