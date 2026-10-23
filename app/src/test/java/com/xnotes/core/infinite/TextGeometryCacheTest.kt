package com.xnotes.core.infinite

import com.xnotes.core.geometry.Affine
import com.xnotes.core.geometry.Pt
import com.xnotes.core.model.Rgba
import com.xnotes.core.pal.TextOutline
import com.xnotes.core.pal.TextOutlineRun
import com.xnotes.core.shapes.ShapePath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class TextGeometryCacheTest {
    private fun geometry() = TextOutline(ShapePath.polyline(listOf(
        Pt(0.0, 0.0), Pt(10.0, 0.0), Pt(10.0, 10.0), Pt(0.0, 10.0),
    )).contours)
    private fun mesh() = MeshData(doubleArrayOf(0.0, 0.0, 1.0, 0.0, 0.0, 1.0), DoubleArray(6), intArrayOf(0, 1, 2))

    @Test fun sharedRunIsMeshedOnceAndCacheIsBounded() {
        val cache = TextGeometryCache(maxVertices = 6)
        val first = geometry()
        val second = geometry()
        val third = geometry()
        var builds = 0
        fun get(outline: TextOutline) = cache.get(outline) { builds++; mesh() }
        assertSame(get(first), get(first))
        assertEquals(1, builds)
        get(second)
        get(first) // first is most recently used
        get(third) // second must be evicted
        get(first)
        assertEquals(3, builds)
        get(second)
        assertEquals(4, builds)
    }

    @Test fun emptyRunsAreCachedAndEntryLimitStillApplies() {
        val cache = TextGeometryCache(maxEntries = 1)
        val first = geometry()
        var builds = 0
        repeat(2) { assertNull(cache.get(first) { builds++; null }) }
        assertEquals(1, builds)
        cache.get(geometry()) { null }
        cache.get(first) { builds++; null }
        assertEquals(2, builds)
    }

    @Test fun oversizedGeometryDoesNotEvictUsefulCachedRuns() {
        val cache = TextGeometryCache(maxVertices = 3)
        val small = geometry()
        val known = cache.get(small) { mesh() }
        val large = MeshData(DoubleArray(8), DoubleArray(8), intArrayOf(0, 1, 2))
        assertSame(large, cache.get(geometry()) { large })
        assertSame(known, cache.get(small) { error("small run was evicted") })
    }

    @Test fun reusedLettersKeepTheirSizeWhenLinesMoveAndColorChanges() {
        val outline = geometry()
        val first = ShapeTessellator.textRunsPart(listOf(TextOutlineRun(outline, Pt.ZERO)), Rgba(0, 0, 0))!!
        val next = ShapeTessellator.textRunsPart(listOf(TextOutlineRun(outline, Pt(100.0, 50.0))), Rgba(255, 0, 0))!!
        assertEquals(first.mesh.vertexCount, next.mesh.vertexCount)
        for (v in 0 until first.mesh.vertexCount) {
            assertEquals(100.0, next.mesh.positions[2 * v] - first.mesh.positions[2 * v], 0.0)
            assertEquals(50.0, next.mesh.positions[2 * v + 1] - first.mesh.positions[2 * v + 1], 0.0)
        }
        assertEquals(Rgba(255, 0, 0), next.color)
        assertEquals(InkPass.EVEN_ODD, next.pass)
    }

    @Test fun unchangedLineBreaksReuseTheWholePlacedMesh() {
        val outline = geometry()
        val first = ShapeTessellator.textRunsPart(listOf(TextOutlineRun(outline, Pt(4.0, 20.0))), Rgba(0, 0, 0))!!
        val next = ShapeTessellator.textRunsPart(listOf(TextOutlineRun(outline, Pt(4.0, 20.0))), Rgba(255, 0, 0))!!
        assertSame(first.mesh, next.mesh)
        assertEquals(Rgba(255, 0, 0), next.color)
    }

    @Test fun cachedLineGeometryPreservesRotationAndLargeCanvasCoordinates() {
        val outline = geometry()
        val at = Pt(1_000_000.0, -2_000_000.0)
        val transform = Affine.translateBy(at.x, at.y).compose(Affine.rotateAbout(Pt.ZERO, 0.7))
        val first = ShapeTessellator.textRunsPart(listOf(TextOutlineRun(outline, Pt.ZERO)), Rgba(0, 0, 0))!!
        val turned = ShapeTessellator.textRunsPart(listOf(TextOutlineRun(outline, Pt.ZERO)), Rgba(0, 0, 0), transform)!!
        for (v in 0 until first.mesh.vertexCount) {
            val expected = transform.apply(Pt(first.mesh.positions[v * 2], first.mesh.positions[v * 2 + 1]))
            assertEquals(expected.x, turned.mesh.positions[v * 2], 1e-9)
            assertEquals(expected.y, turned.mesh.positions[v * 2 + 1], 1e-9)
        }
    }

}
