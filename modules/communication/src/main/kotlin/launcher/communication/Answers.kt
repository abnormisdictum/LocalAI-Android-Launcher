package launcher.communication

/** What a spoken answer to a yes-or-no question means. */
enum class Said { YES, NO, UNCLEAR }

private val YES = setOf("yes", "yeah", "yep", "yup", "sure", "ok", "okay", "please", "do", "it", "that", "send", "call", "go", "ahead", "confirm", "correct", "right", "remember", "him", "her", "them", "open", "write", "add")
private val NO = setOf("no", "nope", "not", "dont", "don", "stop", "cancel", "never", "wait", "nah")
private val NOT_ENOUGH = setOf("please", "it", "that", "him", "her", "them", "do", "right", "go")

/**
 * Reads a spoken answer by plain rules, never with an AI. One "no" anywhere is a no; a yes must be
 * nothing but a yes, so "yes, but tomorrow" is unclear and gets asked again.
 */
internal fun yesOrNo(heard: String): Said {
    val words = heard.lowercase().replace("'", "").replace("’", "").split(Regex("[^\\p{L}]+")).filter(String::isNotEmpty)
    return when {
        words.any { it in NO } -> Said.NO
        words.isNotEmpty() && words.all { it in YES } && words.any { it !in NOT_ENOUGH || words.size > 1 && words != listOf("do", "that") } -> Said.YES
        else -> Said.UNCLEAR
    }
}

private val COUNTS = listOf(setOf("1", "one", "first"), setOf("2", "two", "second"), setOf("3", "three", "third"), setOf("4", "four", "fourth"), setOf("5", "five", "fifth"))

/** Which of [options] was named, by its number or by a word only it has; null when that isn't clear. */
internal fun whichOne(heard: String, options: List<String>): Int? {
    val words = words(heard)
    val counted = COUNTS.take(options.size).indices.filter { COUNTS[it].any(words::contains) }
    if (counted.isNotEmpty()) return counted.singleOrNull() ?: counted.last().takeIf { "one" in words && counted.size == 2 && counted[0] == 0 }
    return options.indices.filter { at -> words.any { it in words(options[at]) && options.count { other -> it in words(other) } == 1 } }.singleOrNull()
}

private fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter(String::isNotEmpty).toSet()
