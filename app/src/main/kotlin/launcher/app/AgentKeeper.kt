package launcher.app

import launcher.contracts.Problem
import launcher.contracts.Use

/** A chat with the person's agent on the server; [begun] when it has no words yet. */
class AgentChat(val id: String, val begun: Boolean)

/** Keeps one chat with the person's agent for as long as they chose for all chats, so that the server isn't filled with them. */
class AgentKeeper(private val modules: Modules, private val upkeep: Upkeep) {

    /** The chat with the agent that is the assistant. None when a model is, or while the server is away and the phone's model can step in. */
    suspend fun open(): AgentChat? = try {
        if (modules.settings.use { it.read() }.agent == null) null else goingOn() ?: begin()
    } catch (away: Problem) {
        if (away.unreachable && modules.phoneCan(Use.CHAT)) null else throw away
    }

    /** The next words begin a new chat. */
    fun forget() { upkeep.choose { it.copy(agentChat = "") } }

    private suspend fun goingOn(): AgentChat? {
        val choices = modules.settings.use { it.read() }
        val fresh = choices.agentChat.isNotEmpty() && System.currentTimeMillis() - choices.agentChatAt < choices.chatMinutes * MINUTE_MS
        return if (fresh && modules.agents.use { it.has(choices.agentChat) }) AgentChat(choices.agentChat, begun = false) else null
    }

    private suspend fun begin(): AgentChat {
        upkeep.needModel(Use.CHAT)
        val project = upkeep.project()
        val choices = modules.settings.use { it.read() }
        val id = modules.agents.use { it.begin(requireNotNull(choices.agent), choices.chatModel, project) }
        upkeep.choose { it.copy(agentChat = id, agentChatAt = System.currentTimeMillis()) }
        return AgentChat(id, begun = true)
    }

    private companion object {
        const val MINUTE_MS = 60_000L
    }
}
