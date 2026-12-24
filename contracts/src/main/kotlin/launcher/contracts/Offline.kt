package launcher.contracts

/** A model file that can be downloaded. [print] is its SHA-256 fingerprint, "" when nobody published one. */
data class Offer(val name: String, val link: String, val about: String = "", val use: Use? = null, val bytes: Long = 0, val print: String = "")

/** A model on the phone. There is one for each use. */
data class Kept(val use: Use, val name: String, val bytes: Long)

/** A download going on: [bytes] of [whole] are here; [whole] is 0 when nobody said how many there are. */
data class Arriving(val name: String, val bytes: Long = 0, val whole: Long = 0)

/** What there is, and what can be had, for working without the server. */
data class Offline(
    val kept: List<Kept> = emptyList(),
    val offers: List<Offer> = emptyList(),
    val onServer: List<Offer> = emptyList(),
    val arriving: Arriving? = null,
    val free: Long = 0,
)
