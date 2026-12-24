package com.universalgamepad.app.data

import android.content.Context
import com.universalgamepad.app.layout.Control
import com.universalgamepad.app.layout.GameEntry
import com.universalgamepad.app.layout.Layout
import com.universalgamepad.app.layout.buildGameLayout
import com.universalgamepad.app.layout.defaultControls
import com.universalgamepad.app.layout.fpsControls
import com.universalgamepad.app.layout.gameIdFromProfileId
import com.universalgamepad.app.layout.gameLayoutProfileId
import com.universalgamepad.app.layout.layoutFromJson
import com.universalgamepad.app.layout.newLayout
import com.universalgamepad.app.layout.padPreset
import com.universalgamepad.app.layout.parseGameCatalog
import com.universalgamepad.app.layout.presetControls
import com.universalgamepad.app.layout.toJson
import com.universalgamepad.app.net.ActionSummary
import java.io.File
import java.util.UUID

/**
 * Layouts live as individual JSON files under filesDir/layouts/<profileId>/<layoutId>.json
 * — "layouts saved as JSON files" per the spec, and trivially shareable through
 * the share sheet (ACTION_SEND with a file Uri) since they're just plain files.
 */
/** What a new controller of the user's own starts with. */
enum class StartingLayout(val label: String) {
    GAMEPAD("Full gamepad"),
    SHOOTER("Shooting game"),
    EMPTY("Empty"),
}

private const val CUSTOM_PREFIX = "my_"

class LayoutRepository(private val context: Context) {

    /** The ready-made controller picked on the Games screen; null plays with the game's own layout. */
    var presetId: String? = null

    private val remembered by lazy { context.getSharedPreferences("game_controllers", Context.MODE_PRIVATE) }

    fun rememberPreset(gameProfileId: String, preset: String?) {
        remembered.edit().putString(gameProfileId, preset).apply()
    }

    /** Switches to the controller last picked for this game; null is the game's own layout. */
    fun restorePreset(gameProfileId: String) {
        val saved = remembered.getString(gameProfileId, null)
        // A controller the user has deleted since is forgotten.
        presetId = saved?.takeUnless { isCustom(it) && listLayouts(it).isEmpty() }
    }

    private fun isCustom(id: String) = id.startsWith(CUSTOM_PREFIX)

    /** The controllers the user made: one saved layout each, carrying the name they gave it. */
    fun customControllers(): List<Layout> =
        File(context.filesDir, "layouts").listFiles { f -> f.isDirectory && isCustom(f.name) }
            ?.mapNotNull { listLayouts(it.name).firstOrNull() }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()

    fun createCustom(name: String, start: StartingLayout): Layout {
        val layout = newLayout(CUSTOM_PREFIX + UUID.randomUUID(), name).copy(controls = startingControls(start))
        save(layout)
        return layout
    }

    fun renameCustom(layout: Layout, name: String) = save(layout.copy(name = name))

    fun deleteCustom(layout: Layout) {
        File(File(context.filesDir, "layouts"), sanitize(layout.profileId)).deleteRecursively()
        if (presetId == layout.profileId) presetId = null
        val editor = remembered.edit()
        remembered.all.filterValues { it == layout.profileId }.keys.forEach { editor.remove(it) }
        editor.apply()
    }

    fun startingControls(start: StartingLayout): List<Control> {
        // The controller is always landscape, even if the phone is still portrait right now.
        val metrics = context.resources.displayMetrics
        val width = maxOf(metrics.widthPixels, metrics.heightPixels).toFloat()
        val height = minOf(metrics.widthPixels, metrics.heightPixels).toFloat()
        return when (start) {
            StartingLayout.GAMEPAD -> presetControls(padPreset("xbox360")!!, width, height, metrics.density)
            StartingLayout.SHOOTER -> fpsControls(width, height, metrics.density)
            StartingLayout.EMPTY -> emptyList()
        }
    }

    /** Each ready-made controller keeps its own saved layout, so edits to one stay with it. */
    fun layoutProfileId(gameProfileId: String): String =
        presetId?.let {
            if (isCustom(it) || gameIdFromProfileId(it) != null) it else "pad_$it"
        } ?: gameProfileId

    private var catalogCache: List<GameEntry>? = null

    /**
     * The game library baked into the app (`assets/games.json`): every entry is
     * a genre template plus the game's own key overrides. Read once and cached;
     * an unreadable catalog is an empty library, never a crash.
     */
    fun gameCatalog(): List<GameEntry> {
        catalogCache?.let { return it }
        val loaded = try {
            context.assets.open("games.json").bufferedReader().use { reader ->
                parseGameCatalog(reader.readText())?.games
            }
        } catch (e: Exception) {
            null
        }.orEmpty()
        catalogCache = loaded
        return loaded
    }

    /**
     * The library game's saved layout, building and saving it from its template
     * plus overrides on first use. Later calls return the saved layout, so the
     * user's own edits to this game survive — they are saved per game, under
     * `game_<id>`, by the layout editor like every other layout.
     */
    fun ensureGameLayout(entry: GameEntry): Layout {
        val profileId = gameLayoutProfileId(entry.id)
        listLayouts(profileId).firstOrNull()?.let { return it }
        // The controller is always landscape, even if the phone is still portrait right now.
        val metrics = context.resources.displayMetrics
        val built = buildGameLayout(
            entry,
            widthPx = maxOf(metrics.widthPixels, metrics.heightPixels).toFloat(),
            heightPx = minOf(metrics.widthPixels, metrics.heightPixels).toFloat(),
            density = metrics.density,
        )
        save(built)
        return built
    }

    /** True once a library game has been opened (and therefore has a saved layout). */
    fun hasGameLayout(gameId: String): Boolean =
        listLayouts(gameLayoutProfileId(gameId)).isNotEmpty()

    private fun profileDir(profileId: String): File {
        val dir = File(File(context.filesDir, "layouts"), sanitize(profileId))
        dir.mkdirs()
        return dir
    }

    private fun sanitize(s: String): String = s.replace(Regex("[^A-Za-z0-9_.-]"), "_")

    fun listLayouts(profileId: String): List<Layout> =
        profileDir(profileId).listFiles { f -> f.extension == "json" }
            ?.mapNotNull { layoutFromJson(it.readText()) }
            ?.sortedBy { it.name }
            ?: emptyList()

    fun loadLayout(profileId: String, layoutId: String): Layout? =
        listLayouts(profileId).find { it.id == layoutId }

    fun save(layout: Layout) {
        val file = File(profileDir(layout.profileId), "${sanitize(layout.id)}.json")
        file.writeText(layout.toJson())
    }

    fun delete(layout: Layout) {
        File(profileDir(layout.profileId), "${sanitize(layout.id)}.json").delete()
    }

    fun importFrom(json: String): Layout? {
        val layout = layoutFromJson(json) ?: return null
        save(layout)
        return layout
    }

    fun exportFile(layout: Layout): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "${sanitize(layout.name)}.json")
        file.writeText(layout.toJson())
        return file
    }

    /** The saved layout for this profile, or a new one built from the profile's own actions. */
    fun defaultLayoutFor(profileId: String, actions: List<ActionSummary>): Layout {
        val existing = listLayouts(profileId).firstOrNull()
        // The user's own controller is theirs, however it looks (even empty).
        if (existing != null && isCustom(profileId)) return existing
        // A library game's saved layout is the user's edits to that game; keep it as-is.
        if (existing != null && gameIdFromProfileId(profileId) != null) return existing
        if (existing != null && (profileId.startsWith("pad_") || !isUnusable(existing, actions))) return existing
        existing?.let { delete(it) }

        // The controller is always landscape, even if the phone is still portrait right now.
        val metrics = context.resources.displayMetrics
        // Rebuild a library game from its template plus overrides (first use, or
        // after the editor's Reset deleted the saved copy).
        val libraryGameId = gameIdFromProfileId(profileId)
        if (libraryGameId != null) {
            val entry = gameCatalog().find { it.id == libraryGameId }
            if (entry != null) {
                val built = buildGameLayout(
                    entry,
                    widthPx = maxOf(metrics.widthPixels, metrics.heightPixels).toFloat(),
                    heightPx = minOf(metrics.widthPixels, metrics.heightPixels).toFloat(),
                    density = metrics.density,
                )
                save(built)
                return built
            }
        }
        val preset = if (profileId.startsWith("pad_")) padPreset(profileId.removePrefix("pad_")) else null
        if (preset != null) {
            val built = newLayout(profileId, preset.name).copy(
                controls = presetControls(
                    preset,
                    widthPx = maxOf(metrics.widthPixels, metrics.heightPixels).toFloat(),
                    heightPx = minOf(metrics.widthPixels, metrics.heightPixels).toFloat(),
                    density = metrics.density,
                ),
            )
            save(built)
            return built
        }
        val layout = newLayout(profileId, "Default").copy(
            controls = defaultControls(
                actions,
                widthPx = maxOf(metrics.widthPixels, metrics.heightPixels).toFloat(),
                heightPx = minOf(metrics.widthPixels, metrics.heightPixels).toFloat(),
                density = metrics.density,
            )
        )
        // Don't persist an empty layout when the PC hasn't reported the actions yet.
        if (actions.isNotEmpty()) save(layout)
        return layout
    }

    /** True for layouts where no button or stick matches anything in the profile (older
     *  versions saved a fixed MOVE/JUMP/FIRE/AIM layout for every game). */
    private fun isUnusable(layout: Layout, actions: List<ActionSummary>): Boolean {
        if (actions.isEmpty()) return false
        val oldDefault = setOf("MOVE" to 600f, "JUMP" to 700f, "FIRE" to 600f, "AIM" to 500f)
        val placed = layout.controls.mapNotNull {
            when (it) {
                is Control.ButtonControl -> it.action to it.style.y
                is Control.StickControl -> it.action to it.style.y
                else -> null
            }
        }.toSet()
        return placed == oldDefault
    }
}
