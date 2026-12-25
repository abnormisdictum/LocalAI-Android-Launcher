package launcher.backend

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import launcher.contracts.Agent
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.Wire
import org.json.JSONObject

/** The agents that the person made on the server. LocalAI runs them, with their tools, in chats of their own. */
class Agents(private val wire: Wire) {

    /** The agents that can be asked now. A server without agents has none. */
    suspend fun all(): List<Agent> = try {
        wire.json("GET", "$CHATS/agents").optJSONArray("agents").objects().filterNot { it.optBoolean("paused") }.map { Agent(it.getString("id"), it.text("name"), it.text("project_id")) }
    } catch (none: Problem) {
        if (none.unreachable) throw none else emptyList()
    }

    /** Begins a chat with [agent] and gives its id. [model] thinks when the agent has none of its own. An agent of another project keeps its chats there. */
    suspend fun begin(agent: Agent, model: String, project: String): String =
        wire.json("POST", CHATS, JSONObject().put("title", "Asked from the launcher").put("agent_id", agent.id).put("model", model).put("project_id", agent.project.ifEmpty { project })).getString("id")

    /** Whether the chat [id] is still there. */
    suspend fun has(id: String): Boolean = try { state(id); true } catch (gone: Problem) { if ((gone.cause as? Refused)?.code == 404) false else throw gone }

    /** Asks [question] in the chat [id] and waits for the answer. When nobody waits any more, the agent stops too. */
    suspend fun ask(id: String, question: String): String {
        val before = lines(id, 0).lastOrNull()?.getLong("seq") ?: 0
        var answered = false
        try {
            wire.json("POST", "${path(id)}/messages", JSONObject().put("text", question))
            val answer = withTimeoutOrNull(MOST_MS) { answerAfter(id, before) } ?: throw Problem("The agent took too long, so it was stopped.")
            answered = true
            return answer
        } finally {
            if (!answered) withContext(NonCancellable) { stop(id) }
        }
    }

    private suspend fun answerAfter(id: String, before: Long): String {
        while (true) {
            val state = state(id)
            if (state.optJSONObject("host_consent") != null) throw Problem("The agent wants to run a command that needs your yes in LocalAI, so it was stopped.")
            val last = if (state.optBoolean("running")) null else lines(id, before).lastOrNull { it.text("role") in setOf("assistant", "failure") }
            if (last != null) return if (last.text("role") == "failure") throw Problem("The agent couldn't finish: ${last.text("text")}") else withoutThoughts(last.text("text")).take(MOST_LETTERS)
            delay(LOOK_MS)
        }
    }

    private suspend fun stop(id: String) {
        try { wire.json("POST", "${path(id)}/stop", JSONObject()) } catch (_: Problem) { /* It ends by itself. */ }
    }

    private suspend fun state(id: String) = wire.json("GET", path(id))

    /** Every line of the chat [id] after the one numbered [after]; the server gives them page by page. */
    private suspend fun lines(id: String, after: Long): List<JSONObject> {
        val page = wire.json("GET", "${path(id)}/messages?after=$after&limit=$PAGE").optJSONArray("messages").objects()
        return if (page.size < PAGE) page else page + lines(id, page.last().getLong("seq"))
    }

    private fun path(id: String) = "$CHATS/${encoded(id)}"

    private companion object {
        const val CHATS = "/api/chats"
        const val PAGE = 1_000
        const val LOOK_MS = 700L
        const val MOST_MS = 5 * 60_000L
        const val MOST_LETTERS = 8_000
    }
}
