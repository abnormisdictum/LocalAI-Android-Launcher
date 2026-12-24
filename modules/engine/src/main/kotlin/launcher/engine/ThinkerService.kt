package launcher.engine

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process

/** Keeps one AI model in memory while the launcher holds on to this service. */
class ThinkerService : Service() {
    private var name = ""
    private var thinker: Thinker? = null

    private val binder = object : IThinker.Stub() {
        override fun answer(request: Int, name: String, file: ParcelFileDescriptor, messages: ByteArray, tools: ByteArray, listener: IWords): ByteArray =
            file.use { thinker(request, name, it) }.answer(request, messages, tools, listener)

        override fun stop(request: Int) = Thinker.stop(request)
    }

    @Synchronized private fun thinker(request: Int, name: String, file: ParcelFileDescriptor): Thinker {
        thinker?.takeIf { this.name == name }?.let { return it }
        thinker?.close()
        thinker = null
        return Thinker(file.fd, request).also { thinker = it; this.name = name }
    }

    override fun onBind(intent: Intent): IBinder = binder

    /** Ends the process too, so that the model's memory is free at once. */
    override fun onDestroy() = Process.killProcess(Process.myPid())
}
