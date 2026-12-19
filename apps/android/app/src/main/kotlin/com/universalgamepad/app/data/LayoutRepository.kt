package com.universalgamepad.app.data

import android.content.Context
import com.universalgamepad.app.layout.Layout
import com.universalgamepad.app.layout.layoutFromJson
import com.universalgamepad.app.layout.newButton
import com.universalgamepad.app.layout.newLayout
import com.universalgamepad.app.layout.newStick
import com.universalgamepad.app.layout.toJson
import java.io.File

/**
 * Layouts live as individual JSON files under filesDir/layouts/<profileId>/<layoutId>.json
 * — "layouts saved as JSON files" per the spec, and trivially shareable through
 * the share sheet (ACTION_SEND with a file Uri) since they're just plain files.
 */
class LayoutRepository(private val context: Context) {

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

    /** First-run convenience: a basic layout so Controller isn't empty before the user edits one. */
    fun defaultLayoutFor(profileId: String): Layout {
        val existing = listLayouts(profileId)
        if (existing.isNotEmpty()) return existing.first()
        val layout = newLayout(profileId, "Default").copy(
            controls = listOf(
                newStick("MOVE", x = 40f, y = 600f),
                newButton("JUMP", x = 900f, y = 700f),
                newButton("FIRE", x = 1000f, y = 600f),
                newButton("AIM", x = 900f, y = 500f),
            )
        )
        save(layout)
        return layout
    }
}
