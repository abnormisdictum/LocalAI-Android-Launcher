package launcher.contracts

enum class Theme { FOLLOW_PHONE, LIGHT, DARK, BLACK, HIGH_CONTRAST, WALLPAPER }

/** When the models on the phone answer instead of the server. */
enum class PhoneUse { NEVER, WHEN_AWAY, ALWAYS }

/** Everything the person chose in settings. [anyNetwork] allows downloads over mobile data. The server's key is kept apart and encrypted. */
data class Choices(
    val server: Server? = null,
    val chatModel: String = "",
    val hearModel: String = "",
    val speakModel: String = "",
    val voice: String = "",
    val speakReplies: Boolean = true,
    val tapOnly: Boolean = false,
    val theme: Theme = Theme.FOLLOW_PHONE,
    val pinned: List<String> = emptyList(),
    val setUp: Boolean = false,
    val projectId: String = "",
    val phoneUse: PhoneUse = PhoneUse.NEVER,
    val anyNetwork: Boolean = false,
)
