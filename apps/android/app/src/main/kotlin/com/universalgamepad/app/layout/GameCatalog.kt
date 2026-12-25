package com.universalgamepad.app.layout

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The downloadable-in-future, baked-in game library: one [GameEntry] per game in
 * `assets/games.json`, plus the small per-game overrides on top of a genre
 * template ([GenreTemplate]). Templates keep the library scalable — a new game
 * is one JSON entry with only the keys that differ from its genre template —
 * while overrides keep every shipped binding honest: a game's defaults are
 * never guessed, they are either the verified template defaults or an override
 * taken from the game's published default PC controls (see `source_url`).
 */

/** Prefix of the saved-layout profile id for a library game, e.g. `game_minecraft`. */
const val GAME_LAYOUT_PREFIX = "game_"

/** The saved-layout profile a library game's own (editable) layout lives under. */
fun gameLayoutProfileId(gameId: String): String = GAME_LAYOUT_PREFIX + gameId

/** The game id of a library layout profile (`game_minecraft` -> `minecraft`), or null. */
fun gameIdFromProfileId(profileId: String): String? =
    if (profileId.startsWith(GAME_LAYOUT_PREFIX)) profileId.removePrefix(GAME_LAYOUT_PREFIX) else null

/**
 * One per-game change to a template slot: send a different [action] under a
 * game's own button [label], or [hide] the slot when the game has no such
 * control (for example a crouch button in a game without crouching).
 * A hidden override carries no action and no label.
 */
@Serializable
data class GameKeyOverride(
    val slot: String,
    val action: String = "",
    val label: String = "",
    val hide: Boolean = false,
    /** Keys pressed together, for controls such as Shift+I. Used instead of [action]. */
    val keys: List<String> = emptyList(),
)

/** The keys tilting the phone holds in a game that is steered with the keyboard. */
@Serializable
data class TiltSpec(
    val left: String,
    val right: String,
    @SerialName("source_url") val sourceUrl: String,
)

/**
 * One game in the library. [verified] is true only when [sourceUrl] was opened
 * and actually confirms the bindings this entry ships (template defaults plus
 * [overrides]); the Games screen shows an "Unverified" badge otherwise.
 */
@Serializable
data class GameEntry(
    val id: String,
    val name: String,
    val aliases: List<String> = emptyList(),
    /** Id of a [GenreTemplate], e.g. `fps`. */
    val template: String,
    val verified: Boolean = false,
    @SerialName("source_name") val sourceName: String = "",
    @SerialName("source_url") val sourceUrl: String = "",
    val overrides: List<GameKeyOverride> = emptyList(),
    /** Further pages for bindings that [sourceUrl] does not list. */
    @SerialName("more_sources") val moreSources: List<String> = emptyList(),
    /** For a mobile game: the PC emulator whose key mapping these bindings are, e.g. BlueStacks. */
    val emulator: String = "",
    /** Null means tilt steering is not offered for this game. */
    val tilt: TiltSpec? = null,
)

@Serializable
data class GameCatalogFile(
    val version: Int = 1,
    val games: List<GameEntry> = emptyList(),
)

val gameCatalogJson = Json {
    ignoreUnknownKeys = true
}

/** Returns null (never throws) on malformed input, like [layoutFromJson]. */
fun parseGameCatalog(raw: String): GameCatalogFile? = try {
    gameCatalogJson.decodeFromString(GameCatalogFile.serializer(), raw)
} catch (e: Exception) {
    null
}

/**
 * Search + genre filter for the library list. Every word of [query] must match
 * the game name, id, an alias, or its genre's display name, so "apex fps" and
 * old nicknames such as "cs2" or "lol" both work. Order is the catalog's order.
 */
fun filterGameCatalog(games: List<GameEntry>, query: String, templateId: String?): List<GameEntry> {
    val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return games.filter { entry ->
        if (templateId != null && genreTemplate(entry.template)?.genre != templateId) return@filter false
        if (tokens.isEmpty()) return@filter true
        val genreName = genreTemplate(entry.template)?.genre
            ?.let { genreTemplate(it)?.displayName?.lowercase() }.orEmpty()
        val haystacks = listOf(entry.name.lowercase(), entry.id.lowercase(), genreName) +
            entry.aliases.map { it.lowercase() }
        tokens.all { token -> haystacks.any { it.contains(token) } }
    }
}

/** Every problem wrong with this catalog, in entry order; empty means it is clean. */
fun validateGameCatalog(catalog: GameCatalogFile): List<String> {
    val errors = mutableListOf<String>()
    if (catalog.version != 1) errors += "catalog: unsupported version ${catalog.version}"
    val seenIds = mutableSetOf<String>()
    for (entry in catalog.games) {
        val where = entry.id.ifBlank { "<blank id>" }
        if (entry.id.isBlank()) errors += "$where: blank id"
        if (!seenIds.add(entry.id)) errors += "$where: duplicate id"
        if (entry.name.isBlank()) errors += "$where: blank name"
        if (!entry.sourceUrl.startsWith("https://")) errors += "$where: source_url must be an https URL"
        if (entry.sourceName.isBlank()) errors += "$where: blank source_name"
        if (entry.moreSources.any { !it.startsWith("https://") }) errors += "$where: more_sources must be https URLs"
        entry.tilt?.let { tilt ->
            if (!isValidButtonAction(tilt.left) || !isValidButtonAction(tilt.right)) {
                errors += "$where: invalid tilt keys ${tilt.left}/${tilt.right}"
            }
            if (!tilt.sourceUrl.startsWith("https://")) errors += "$where: tilt source_url must be an https URL"
        }
        val template = genreTemplate(entry.template)
        if (template == null) {
            errors += "$where: unknown template '${entry.template}'"
            continue
        }
        val seenSlots = mutableSetOf<String>()
        for (override in entry.overrides) {
            val slot = template.slots.find { it.id == override.slot }
            if (slot == null) {
                errors += "$where: unknown slot '${override.slot}' for template ${template.id}"
                continue
            }
            if (!seenSlots.add(override.slot)) errors += "$where: duplicate override for slot '${override.slot}'"
            if (override.hide) {
                if (override.action.isNotBlank() || override.label.isNotBlank() || override.keys.isNotEmpty()) {
                    errors += "$where: hidden slot '${override.slot}' must not carry an action or label"
                }
                continue
            }
            if (override.label.isBlank()) errors += "$where: slot '${override.slot}' has a blank label"
            if (override.keys.isNotEmpty()) {
                if (slot.kind != TemplateSlotKind.BUTTON || override.action.isNotBlank() ||
                    !override.keys.all { it.startsWith("KEY_") && isValidButtonAction(it) }
                ) {
                    errors += "$where: slot '${override.slot}' has an invalid key combination ${override.keys}"
                }
                continue
            }
            val valid = when (slot.kind) {
                TemplateSlotKind.BUTTON -> isValidButtonAction(override.action)
                TemplateSlotKind.STICK -> isValidStickAction(override.action)
            }
            if (!valid) errors += "$where: slot '${override.slot}' has invalid ${slot.kind} action '${override.action}'"
        }
    }
    return errors
}
