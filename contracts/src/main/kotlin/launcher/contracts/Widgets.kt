package launcher.contracts

/** A widget that an app on the phone offers. [provider] is Android's name for it. */
data class WidgetOffer(val provider: String, val name: String, val app: App)

/** A widget on the home screen: Android's number for it, and how many dp [tall] it is. */
data class PlacedWidget(val id: Int, val name: String, val tall: Int) {
    fun taller() = copy(tall = (tall + STEP).coerceAtMost(TALLEST))
    fun shorter() = copy(tall = (tall - STEP).coerceAtLeast(SHORTEST))

    private companion object {
        const val STEP = 40
        const val SHORTEST = 60
        const val TALLEST = 460
    }
}
