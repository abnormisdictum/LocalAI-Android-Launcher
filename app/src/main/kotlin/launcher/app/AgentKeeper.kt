package launcher.app

import launcher.communication.doing
import launcher.contracts.Action
import launcher.contracts.Problem

/** Asks the person's agent, in one chat for as long as they chose for all chats, so that the server isn't filled with them. */
class AgentKeeper(private val modules: Modules, private val upkeep: Upkeep) {

    suspend fun ask(action: Action.AskAgent): String {
        modules.communication.use { talk -> talk.show { it.copy(doing = doing(action)) } }
        val chat = chat()
        return modules.agents.use { it.ask(chat, action.question) }
    }

    /** The chat going on with the agent, or a new one. */
    private suspend fun chat(): String {
        val choices = modules.settings.use { it.read() }
        val agent = choices.agent ?: throw Problem("No agent is chosen. See Settings, Models and voice.")
        val now = System.currentTimeMillis()
        val fresh = choices.agentChat.isNotEmpty() && now - choices.agentChatAt < choices.chatMinutes * MINUTE_MS
        if (fresh && modules.agents.use { it.has(choices.agentChat) }) return choices.agentChat
        val project = upkeep.project()
        return modules.agents.use { it.begin(agent, choices.chatModel, project) }.also { id -> upkeep.choose { it.copy(agentChat = id, agentChatAt = now) } }
    }

    private companion object {
        const val MINUTE_MS = 60_000L
    }
}
