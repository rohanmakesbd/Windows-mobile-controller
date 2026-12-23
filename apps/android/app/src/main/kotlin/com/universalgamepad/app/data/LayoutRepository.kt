package com.universalgamepad.app.data

import android.content.Context
import com.universalgamepad.app.layout.Control
import com.universalgamepad.app.layout.Layout
import com.universalgamepad.app.layout.defaultControls
import com.universalgamepad.app.layout.layoutFromJson
import com.universalgamepad.app.layout.newLayout
import com.universalgamepad.app.layout.padPreset
import com.universalgamepad.app.layout.presetControls
import com.universalgamepad.app.layout.toJson
import com.universalgamepad.app.net.ActionSummary
import java.io.File

/**
 * Layouts live as individual JSON files under filesDir/layouts/<profileId>/<layoutId>.json
 * — "layouts saved as JSON files" per the spec, and trivially shareable through
 * the share sheet (ACTION_SEND with a file Uri) since they're just plain files.
 */
class LayoutRepository(private val context: Context) {

    /** The ready-made controller picked on the Games screen; null plays with the game's own layout. */
    var presetId: String? = null

    private val remembered by lazy { context.getSharedPreferences("game_controllers", Context.MODE_PRIVATE) }

    fun rememberPreset(gameProfileId: String, preset: String?) {
        remembered.edit().putString(gameProfileId, preset).apply()
    }

    /** Switches to the controller last picked for this game; null is the game's own layout. */
    fun restorePreset(gameProfileId: String) {
        presetId = remembered.getString(gameProfileId, null)
    }

    /** Each ready-made controller keeps its own saved layout, so edits to one stay with it. */
    fun layoutProfileId(gameProfileId: String): String = presetId?.let { "pad_$it" } ?: gameProfileId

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
        if (existing != null && (profileId.startsWith("pad_") || !isUnusable(existing, actions))) return existing
        existing?.let { delete(it) }

        // The controller is always landscape, even if the phone is still portrait right now.
        val metrics = context.resources.displayMetrics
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
