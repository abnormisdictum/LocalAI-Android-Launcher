package launcher.downloads

import java.io.File
import launcher.contracts.Offer
import launcher.contracts.Use
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Remembers in [file] what is still to be downloaded, in case Android stops the launcher. */
internal class Unfinished(private val file: File) {

    fun all(): List<Offer> = try {
        if (file.exists()) JSONArray(file.readText()).let { list -> List(list.length()) { offer(list.getJSONObject(it)) } } else emptyList()
    } catch (_: JSONException) {
        emptyList()
    }

    fun add(offer: Offer) = write(all().filter { it.id != offer.id } + offer)

    fun remove(offer: Offer) = write(all().filter { it.id != offer.id })

    /** Writes beside [file] first, so that a stop halfway leaves the old list whole. */
    private fun write(offers: List<Offer>) {
        val new = File(file.path + ".new")
        new.writeText(JSONArray(offers.map(::json)).toString())
        new.renameTo(file)
    }

    private fun json(offer: Offer) = JSONObject(mapOf("name" to offer.name, "link" to offer.link, "about" to offer.about, "use" to offer.use?.name.orEmpty(), "bytes" to offer.bytes, "print" to offer.print))

    private fun offer(json: JSONObject) = Offer(json.getString("name"), json.getString("link"), json.optString("about"), Use.entries.find { it.name == json.optString("use") }, json.optLong("bytes"), json.optString("print"))
}
