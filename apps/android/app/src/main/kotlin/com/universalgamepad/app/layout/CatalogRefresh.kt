package com.universalgamepad.app.layout

import java.security.MessageDigest

/**
 * A library layout carries a fingerprint of what the catalog built. While the
 * saved copy still matches its own fingerprint the user has not edited it, so
 * it is safe to replace it when the catalog's defaults change.
 */

/** Everything the user can change, ignoring the random ids. */
private fun Layout.fingerprint(): String {
    val content = copy(
        id = "",
        catalogStamp = null,
        controls = controls.map {
            when (it) {
                is Control.ButtonControl -> it.copy(id = "")
                is Control.StickControl -> it.copy(id = "")
                is Control.DpadControl -> it.copy(id = "")
                is Control.TriggerControl -> it.copy(id = "")
            }
        },
    )
    return MessageDigest.getInstance("SHA-256").digest(content.toJson().toByteArray())
        .joinToString("") { "%02x".format(it) }
}

fun Layout.stamped(): Layout = copy(catalogStamp = fingerprint())

/**
 * [fresh] (under the saved layout's id) when [saved] was never edited and the
 * catalog has changed since; otherwise [saved] itself. A layout without a
 * fingerprint may hold edits, so it is kept.
 */
fun refreshedGameLayout(saved: Layout, fresh: Layout): Layout = when {
    saved.catalogStamp == null || saved.catalogStamp == fresh.catalogStamp -> saved
    saved.catalogStamp != saved.fingerprint() -> saved
    else -> fresh.copy(id = saved.id)
}
