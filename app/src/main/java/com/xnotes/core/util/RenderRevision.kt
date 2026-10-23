package com.xnotes.core.util

/** Main-thread revision gate: allow progressive previews, then reject pre-release results. */
class RenderRevision {
    var requested = 0L
        private set
    private var minimum = 0L
    private var published = 0L

    fun request(): Long = ++requested
    fun settle() { minimum = requested }
    fun accept(revision: Long): Boolean {
        if (revision < minimum || revision <= published || revision > requested) return false
        published = revision
        return true
    }
}
