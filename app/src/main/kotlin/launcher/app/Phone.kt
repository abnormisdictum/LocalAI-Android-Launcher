package launcher.app

import java.io.InputStream
import launcher.contracts.Access

/** A file that the person picked. */
class Picked(val name: String, val open: () -> InputStream)

/** What the orchestrator needs from Android that only an open screen can give. */
interface Phone {
    val granted: Set<Access>
    val offered: Set<Access>
    val isLocked: Boolean
    val isHome: Boolean

    /** Asks Android's own question for [access] unless it was given before; true when the launcher has it. */
    suspend fun allow(access: Access): Boolean

    suspend fun becomeHome()

    /** Whether data costs money now, as mobile data may. */
    val metered: Boolean

    /** Lets the person pick a file; null when they don't. */
    suspend fun pickFile(): Picked?
}
