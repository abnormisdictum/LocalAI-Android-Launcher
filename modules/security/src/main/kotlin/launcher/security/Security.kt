package launcher.security

import launcher.contracts.Action
import launcher.contracts.Verdict

/**
 * Decides whether an action may be done, by fixed rules. The model has no say in it: it can't make an
 * action safer than it is.
 */
class Security {
    /** [locked] is whether the phone is locked; [readPrivate] whether this request has read texts, notifications, calls or the calendar, which may hold a stranger's words. */
    fun check(action: Action, locked: Boolean, readPrivate: Boolean): Verdict = when {
        locked -> Verdict.No("Unlock your phone first.")
        reachesSomeone(action) || keepsSomething(action) -> Verdict.Ask
        readPrivate && leavesTheLauncher(action) -> Verdict.Ask
        else -> Verdict.Go
    }

    private fun reachesSomeone(action: Action) = action is Action.Call || action is Action.SendText || action is Action.WriteWhatsApp || action is Action.Reply

    /** What stays: in the server's memory, or in a calendar that others may see. */
    private fun keepsSomething(action: Action) = action is Action.Remember || action is Action.AddAppointment

    /** What could carry private words to another app, or do something in it. */
    private fun leavesTheLauncher(action: Action) = when (action) {
        is Action.SearchWeb, is Action.Navigate, is Action.Play, is Action.OpenShortcut, is Action.Timer, is Action.Alarm -> true
        else -> false
    }

    /** Whether what [action] gives back holds words of other people. */
    fun readsPrivate(action: Action) = action is Action.ReadTexts || action is Action.ReadNotifications || action is Action.MissedCalls || action is Action.ReadCalendar

    /** [text] with login codes hidden, when it looks like a message that brings one. */
    fun hideCodes(text: String): String = if (CODE_WORDS.containsMatchIn(text)) text.replace(CODE, "[code hidden]") else text

    private companion object {
        val CODE_WORDS = Regex("""(?i)\b(code|código|codice|kod|passwort|kennwort|contraseña|mot de passe|passcode|otp|pin|one[- ]time|verif\w*|2fa|log[- ]?in|sign[- ]?in|authenti\w*|password|token|security)\b""")

        /** Four to ten letters and digits with at least two digits, also written as "123 456", "123-456" or "G-123456". */
        val CODE = Regex("""(?<![\w£$€])(?:[A-Z]-)?(?:\d{3,4}[ -]\d{3,4}|(?=[A-Z0-9]*\d[A-Z0-9]*\d)[A-Z0-9]{4,10})(?!\w)""")
    }
}
