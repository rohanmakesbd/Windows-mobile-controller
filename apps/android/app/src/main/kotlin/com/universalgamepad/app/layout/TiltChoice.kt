package com.universalgamepad.app.layout

/** Which keys tilting the phone presses; [OFF] presses none. */
data class TiltChoice(val label: String, val left: String?, val right: String?) {
    companion object {
        val OFF = TiltChoice("Tilt: Off", null, null)
        val AD = TiltChoice("Tilt: A/D", "KEY_A", "KEY_D")
        val ARROWS = TiltChoice("Tilt: ◀▶", "KEY_LEFT", "KEY_RIGHT")
    }
}

/**
 * The choices the tilt button cycles through. A library game gets only its own
 * steering keys, or none; other controllers, whose game is unknown, get both.
 */
fun tiltChoices(profileId: String, games: List<GameEntry>): List<TiltChoice> {
    val gameId = gameIdFromProfileId(profileId)
        ?: return listOf(TiltChoice.OFF, TiltChoice.AD, TiltChoice.ARROWS)
    val tilt = games.find { it.id == gameId }?.tilt ?: return listOf(TiltChoice.OFF)
    return listOf(TiltChoice.OFF, TiltChoice("Tilt: Steer", tilt.left, tilt.right))
}
