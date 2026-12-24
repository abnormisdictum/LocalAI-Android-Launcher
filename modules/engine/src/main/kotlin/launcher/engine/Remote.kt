package launcher.engine

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.RemoteException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import launcher.contracts.Problem

/**
 * One of the engine's services, which runs in a process of its own so that a crash or a full memory
 * there never closes the home screen. It starts when it is needed and ends after some quiet minutes.
 */
internal class Remote<S>(private val context: Context, private val service: Class<out Service>, private val named: String, private val asInterface: (IBinder) -> S) {
    private val oneAtATime = Mutex()
    private var line: Line? = null
    private var ending: Job? = null

    suspend fun <T> use(work: suspend (S) -> T): T = oneAtATime.withLock {
        ending?.cancel()
        try {
            withContext(Dispatchers.IO) { work(asInterface((line ?: open()).binder.await())) }
        } catch (gone: RemoteException) {
            close()
            throw Problem("$named on this phone stopped. Its model may need more memory than is free.", cause = gone)
        } catch (wrong: IllegalStateException) {
            // What the service says went wrong, in words for the person. A cancelled coroutine says the same way that it is.
            if (wrong is kotlinx.coroutines.CancellationException) throw wrong
            throw Problem(wrong.message ?: "$named on this phone can't do that.", cause = wrong)
        } finally {
            ending = CoroutineScope(Dispatchers.IO).launch { delay(QUIET_MS); oneAtATime.withLock { close() } }
        }
    }

    private fun open(): Line {
        val opened = Line().also { line = it }
        if (!context.bindService(Intent(context, service), opened, Context.BIND_AUTO_CREATE)) throw Problem("$named on this phone can't start.")
        return opened
    }

    private fun close() {
        line?.let(context::unbindService)
        line = null
    }

    private class Line : ServiceConnection {
        val binder = CompletableDeferred<IBinder>()
        override fun onServiceConnected(name: ComponentName, service: IBinder) { binder.complete(service) }
        override fun onServiceDisconnected(name: ComponentName) = Unit // the next call finds out
    }

    private companion object {
        const val QUIET_MS = 5 * 60_000L
    }
}
