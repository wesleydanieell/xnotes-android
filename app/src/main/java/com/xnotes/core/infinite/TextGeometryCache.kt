package com.xnotes.core.infinite

import com.xnotes.core.pal.TextOutline

/** Bounded geometry cache. TextOutline has identity equality and owns immutable contours. */
internal class TextGeometryCache(private val maxVertices: Int = 128_000, private val maxEntries: Int = 256) {
    private val entries = LinkedHashMap<TextOutline, MeshData?>(16, 0.75f, true)
    private var vertices = 0

    @Synchronized
    fun get(outline: TextOutline, build: () -> MeshData?): MeshData? {
        if (entries.containsKey(outline)) return entries[outline]
        val mesh = build()
        val cost = mesh?.vertexCount ?: 0
        if (cost > maxVertices) return mesh
        entries[outline] = mesh
        vertices += cost
        val iterator = entries.entries.iterator()
        while (vertices > maxVertices || entries.size > maxEntries) {
            val entry = iterator.next()
            vertices -= entry.value?.vertexCount ?: 0
            iterator.remove()
        }
        return mesh
    }
}
