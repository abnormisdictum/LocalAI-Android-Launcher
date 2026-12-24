package launcher.catalogue

/** The one of [things] whose name best fits what was said, or null when none is close enough. */
internal fun <T> bestNamed(said: String, things: List<T>, name: (T) -> String): T? {
    val wanted = plain(said)
    if (wanted.isEmpty()) return null
    return things.map { it to distance(wanted, plain(name(it))) }.filter { it.second <= FARTHEST }.minByOrNull { it.second }?.first
}

/** How far [name] is from what is [wanted]: 0 is the same, more than [FARTHEST] is something else. */
private fun distance(wanted: String, name: String): Int = when {
    wanted == name -> 0
    wanted.replace(" ", "") == name.replace(" ", "") -> 1
    name.startsWith("$wanted ") -> 2
    " $wanted " in " $name " -> 3
    wanted.length >= 5 && typos(wanted, name) == 1 -> 4
    wanted.length >= 8 && typos(wanted, name) == 2 -> 5
    else -> FARTHEST + 1
}

/** [text] in lower case, with letters, digits and single spaces only. */
internal fun plain(text: String) = text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

/** How many letters must change to turn [one] into [other]. */
internal fun typos(one: String, other: String): Int {
    var before = IntArray(other.length + 1) { it }
    one.forEachIndexed { row, letter ->
        val now = IntArray(other.length + 1).also { it[0] = row + 1 }
        other.forEachIndexed { column, match -> now[column + 1] = minOf(before[column + 1] + 1, now[column] + 1, before[column] + if (letter == match) 0 else 1) }
        before = now
    }
    return before.last()
}

private const val FARTHEST = 5
