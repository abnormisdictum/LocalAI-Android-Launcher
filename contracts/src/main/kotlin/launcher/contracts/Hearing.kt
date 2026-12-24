package launcher.contracts

/** When the launcher listens for its wake word: never, while it is on the screen, or whenever the phone is unlocked. */
enum class Wake { NEVER, ON_SCREEN, ALWAYS }

/** How long the person may be silent before what they said counts as finished. */
enum class Pause(val seconds: Float) { SHORT(0.6f), NORMAL(0.9f), LONG(1.8f) }
