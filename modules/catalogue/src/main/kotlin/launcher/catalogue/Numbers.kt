package launcher.catalogue

/** Numbers and times as people say them. */

private val UNITS = listOf(
    "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
    "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
).withIndex().associate { it.value to it.index }
private val TENS = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety").withIndex().associate { it.value to (it.index + 2) * 10 }

/** [text] with numbers in words written as digits: "twenty five" becomes "25". */
internal fun withDigits(text: String): String {
    val words = text.lowercase().replace(Regex("(?<=[a-z])-(?=[a-z])"), " ").split(' ').toMutableList()
    var at = 0
    while (at < words.size) {
        val tens = TENS[words[at]]
        val next = words.getOrNull(at + 1)?.trimEnd(',', '.')?.let(UNITS::get)
        if (tens != null && next in 1..9) words.removeAt(at + 1)
        val number = if (tens != null) tens + (next?.takeIf { it in 1..9 } ?: 0) else UNITS[words[at]]
        if (number != null) words[at] = number.toString()
        at++
    }
    return words.joinToString(" ")
}

private operator fun IntRange.contains(number: Int?) = number != null && number >= first && number <= last

private val LENGTH = Regex("""(\d+(?:\.\d+)?|an?|half an?)[ -](?:(half)[ -])?(hour|minute|min|second|sec)s?\b(?: and a (half))?""")

/** The length of time in [text] in seconds ("9 minutes", "an hour and a half"), or null when there is none. */
internal fun seconds(text: String): Int? {
    val parts = LENGTH.findAll(withDigits(text)).map(::partSeconds).toList()
    return parts.sum().toInt().takeIf { it > 0 }
}

private fun partSeconds(part: MatchResult): Double {
    val (count, halfOf, unit, andHalf) = part.destructured
    val length = when (unit.first()) { 'h' -> 3600; 'm' -> 60; else -> 1 }
    val many = if (count.startsWith("half") || halfOf.isNotEmpty()) 0.5 else count.toDoubleOrNull() ?: 1.0
    return (many + if (andHalf.isNotEmpty()) 0.5 else 0.0) * length
}

private val CLOCK = Regex("""\b(\d{1,2})(?:[:.](\d{2})| (\d{2}))?\s*(a\.?m\b|p\.?m\b|o'?clock)?""")

private val PAST = Regex("""(?:a )?(quarter|half|\d{1,2})(?: minutes)? (past|to) (\d{1,2})""")

private fun before(hour: Int) = when (hour) { 0 -> 23; 1 -> 12; else -> hour - 1 }

/** [text] with "half past 6" as "6:30" and "a quarter to 7" as "6:45". */
private fun plainClock(text: String) = PAST.replace(text) { found ->
    val (part, side, hour) = found.destructured
    val minutes = when (part) { "quarter" -> 15; "half" -> 30; else -> part.toInt() }
    if (side == "past") "%s:%02d".format(hour, minutes) else "%d:%02d".format(before(hour.toInt()), 60 - minutes)
}

/** The time of day in [text] as hour and minute ("7:30", "6 pm"), or null when there is none. */
internal fun timeOfDay(text: String): Pair<Int, Int>? {
    val (hour, minute, spoken, half) = CLOCK.find(plainClock(withDigits(text)))?.destructured ?: return null
    val said = hour.toInt()
    val at = when { half.startsWith("p") && said < 12 -> said + 12; half.startsWith("a") && said == 12 -> 0; else -> said }
    return (at to (minute.ifEmpty { spoken }.toIntOrNull() ?: 0)).takeIf { it.first in 0..23 && it.second in 0..59 }
}
