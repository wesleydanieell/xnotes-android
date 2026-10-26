package com.xnotes.core.workspace

import com.xnotes.core.model.CanvasItem

/**
 * In-process clipboard for drawable items shared by paged notes and infinite canvases.
 * The source editor owns the undoable removal; the destination owns the undoable insertion.
 * Copies stored here are detached snapshots, never live items owned by a document.
 */
object WorkspaceItemClipboard {
    val items: MutableList<CanvasItem> = ArrayList()

    /** Cutting is a one-shot transfer: its first successful paste consumes the snapshot. */
    var fromCut: Boolean = false

    fun clear() {
        items.clear()
        fromCut = false
    }
}
