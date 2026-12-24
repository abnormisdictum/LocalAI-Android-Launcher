package launcher.app

import launcher.contracts.Access

/** What the orchestrator needs from Android that only an open screen can give. */
interface Phone {
    val granted: Set<Access>
    val offered: Set<Access>
    val isLocked: Boolean
    val isHome: Boolean

    /** Asks Android's own question for [access] unless it was given before; true when the launcher has it. */
    suspend fun allow(access: Access): Boolean

    suspend fun becomeHome()
}
