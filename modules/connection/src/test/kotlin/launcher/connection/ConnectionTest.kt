package launcher.connection

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.Server
import launcher.contracts.WebRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionTest {
    private val asked = mutableListOf<String>()
    private val fake = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { call ->
            asked += "${call.requestMethod} ${call.requestURI} ${call.requestHeaders.getFirst("Authorization")} ${call.requestBody.readBytes().decodeToString()}"
            if (call.requestURI.path == "/away") call.responseHeaders.add("Location", "http://localhost:${address.port}/stolen")
            val code = when (call.requestURI.path) { "/away" -> 302; "/no" -> 401; else -> 200 }
            val rest = call.requestURI.path == "/rest" && call.requestHeaders.getFirst("Range") == "bytes=1-"
            call.sendResponseHeaders(if (rest) 206 else code, if (rest) 1 else 2)
            call.responseBody.use { it.write((if (rest) "k" else "ok").toByteArray()) }
        }
        start()
    }
    private val server = Server("http://127.0.0.1:${fake.address.port}", "secret", plainAllowed = true)

    @After fun stop() = fake.stop(0)

    private fun send(path: String, to: Server? = server, body: String? = null) = runBlocking {
        ConnectionManager { to }.send(WebRequest(if (body == null) "GET" else "POST", path, body?.toByteArray())) { it.readBytes().decodeToString() }
    }

    @Test fun `sends the request with the key and reads the answer`() {
        assertEquals("ok", send("/v1/models", body = "{}"))
        assertEquals(listOf("POST /v1/models Bearer secret {}"), asked)
    }

    @Test fun `a redirect is refused, not followed`() {
        assertEquals(302, assertThrows(Refused::class.java) { send("/away") }.code)
        assertEquals(1, asked.size)
    }

    @Test fun `the server's refusal carries its code`() {
        assertEquals(401, assertThrows(Refused::class.java) { send("/no") }.code)
    }

    @Test fun `a path can't lead to another host`() {
        listOf("@evil.example/", "http://evil.example/", ".evil.example/", ":80@evil.example").forEach { path ->
            assertThrows(Problem::class.java) { send(path) }
        }
        assertEquals("evil.example/x", addressOf(server, "//evil.example/x").path.trimStart('/'))
        assertEquals("127.0.0.1", addressOf(server, "//evil.example/x").host)
    }

    @Test fun `a server that is off is a problem that says so`() {
        fake.stop(0)
        assertTrue(assertThrows(Problem::class.java) { send("/") }.unreachable)
    }

    @Test fun `nothing is sent without a server`() {
        assertThrows(Problem::class.java) { send("/", to = null) }
    }

    @Test fun `plain http needs a yes and a home address`() {
        assertThrows(Problem::class.java) { addressOf(server.copy(plainAllowed = false), "/") }
        assertThrows(Problem::class.java) { addressOf(Server("http://example.com", plainAllowed = true), "/") }
        assertEquals("example.com", addressOf(Server("https://example.com/ai"), "/v1").host)
    }

    @Test fun `odd addresses are refused`() {
        listOf("", "ftp://a.b", "https://user@evil.example", "https://", "javascript:alert(1)").forEach { address ->
            assertThrows(Problem::class.java) { addressOf(Server(address, plainAllowed = true), "/") }
        }
    }

    @Test fun `knows home addresses`() {
        listOf("192.168.1.5", "10.0.0.2", "172.20.1.1", "100.100.1.1", "localhost", "nas", "ai.local", "ai.lan").forEach { assertTrue(it, isAtHome(it)) }
        listOf("8.8.8.8", "172.32.0.1", "100.1.1.1", "example.com", "local.evil.example", "192.168.1.5.evil.example").forEach { assertFalse(it, isAtHome(it)) }
    }

    @Test fun `remembers which hosts it reached`() = runBlocking {
        val manager = ConnectionManager { server }
        manager.send(WebRequest("GET", "/")) { }
        assertEquals(listOf("127.0.0.1"), manager.visits().map { it.host })
    }

    private fun fetch(path: String, to: File, print: String = "") = runBlocking { ConnectionManager { server }.fetch(server.address + path, to, print) { _, _ -> } }

    @Test fun `downloads a file from the server with its key`() {
        val to = File.createTempFile("part", "")
        fetch("/model", to)
        assertEquals("ok", to.readText())
        assertTrue(asked.single().startsWith("GET /model Bearer secret"))
    }

    @Test fun `goes on with a download only when its fingerprint is known`() {
        val to = File.createTempFile("part", "").apply { writeText("o") }
        fetch("/rest", to, "f".repeat(64))
        assertEquals("ok", to.readText())
        to.writeText("wrong")
        fetch("/rest", to)
        assertEquals("ok", to.readText())
    }

    @Test fun `a download from the server isn't followed elsewhere`() {
        assertThrows(Problem::class.java) { fetch("/away", File.createTempFile("part", "")) }
        assertEquals(1, asked.size)
    }

    @Test fun `other links must be encrypted and stay with their host or its known stores`() {
        listOf("http://huggingface.co/m.gguf", "file:///data/x", "https://user@huggingface.co/m").forEach { assertThrows(it, Problem::class.java) { fileAddress(it) } }
        val hub = fileAddress("https://huggingface.co/a/b/resolve/main/m.gguf")
        assertEquals("cas-bridge.xethub.hf.co", nextAddress(hub, "https://cas-bridge.xethub.hf.co/x").host)
        assertEquals("huggingface.co", nextAddress(hub, "/other").host)
        listOf("https://evil.example/m", "https://evilhf.co/m", "http://cdn-lfs.hf.co/m").forEach { assertThrows(it, Problem::class.java) { nextAddress(hub, it) } }
    }

    @Test fun `an address that only starts like the server's isn't the server`() {
        assertTrue(isOn(server, server.address + "/x"))
        assertFalse(isOn(server, server.address + "0/x"))
        assertFalse(isOn(server, server.address + "@evil.example/x"))
    }
}
