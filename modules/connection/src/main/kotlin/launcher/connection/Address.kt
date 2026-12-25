package launcher.connection

import java.net.URI
import java.net.URL
import launcher.contracts.Problem
import launcher.contracts.Server

/** The address of [path] on [server]. Anything that would lead to another host is refused. */
internal fun addressOf(server: Server, path: String): URL {
    val base = checkedBase(server)
    if (!path.startsWith("/")) throw Problem("Only addresses on your server can be used.")
    val address = runCatching { URI(base.toString().trimEnd('/') + path).toURL() }.getOrNull() ?: throw Problem("That address isn't written correctly.")
    if (address.authority != base.authority) throw Problem("Only addresses on your server can be used.")
    return address
}

/** The server's own address, when it is one the app may use. */
private fun checkedBase(server: Server): URI {
    val base = runCatching { URI(server.address.trim()) }.getOrNull()
    if (base?.host == null || base.userInfo != null || base.query != null || base.fragment != null) throw Problem("That doesn't look like a server address. Try one like https://ai.home.example")
    when (base.scheme) {
        "https" -> Unit
        "http" -> checkPlain(server, base.host)
        else -> throw Problem("The address must start with https:// or http://")
    }
    return base
}

/** Without encryption, only a server on the person's own network will do, and only after their yes. */
private fun checkPlain(server: Server, host: String) {
    if (!isAtHome(host)) throw Problem("Use https:// for a server outside your home network.")
    if (!server.plainAllowed) throw Problem("This address isn't encrypted. Allow that first, or use https://")
}

/** Whether [host] can only be on the person's own network: a private address, or a name that exists only there. */
internal fun isAtHome(host: String): Boolean {
    val numbers = host.split('.').map { it.toIntOrNull() ?: -1 }
    if (numbers.size == 4 && numbers.all { it in 0..255 }) return isPrivate(numbers[0], numbers[1])
    return host == "localhost" || '.' !in host && ':' !in host || HOME_NAMES.any(host::endsWith)
}

private fun isPrivate(first: Int, second: Int) = when (first) {
    10, 127 -> true
    172 -> second in 16..31
    192 -> second == 168
    100 -> second in 64..127 // Tailscale and similar private networks
    else -> false
}

private val HOME_NAMES = listOf(".local", ".lan", ".home.arpa", ".internal")
