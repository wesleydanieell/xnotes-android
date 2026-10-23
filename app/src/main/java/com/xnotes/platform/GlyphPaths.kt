package com.xnotes.platform

import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PathIterator
import android.os.Build
import androidx.annotation.RequiresApi
import com.xnotes.core.geometry.Pt
import com.xnotes.core.vector.PathFlattener
import com.xnotes.core.vector.VectorContour
import com.xnotes.core.vector.VectorSeg

/**
 * Glyph outlines read directly as curve verbs on Android 14+. Older releases and unsupported
 * rational conics use PathMeasure sampling and decimation. Both preserve contour boundaries,
 * which the renderer needs to distinguish letter strokes from their counters.
 */
internal object GlyphPaths {

    /** Every contour of [source], text [size] px tall, as a closed polyline. */
    fun contours(source: Path, size: Double): List<VectorContour> {
        if (Build.VERSION.SDK_INT >= 34) directContours(source)?.let { return it }
        return sampledContours(source, size)
    }

    /** Android 14 exposes the original curve verbs, avoiding thousands of PathMeasure samples. */
    @RequiresApi(34)
    private fun directContours(source: Path): List<VectorContour>? {
        val iterator = source.pathIterator
        val points = FloatArray(8)
        val out = ArrayList<VectorContour>()
        var start: Pt? = null
        var segments = ArrayList<VectorSeg>()
        fun flush(closed: Boolean) {
            val first = start
            if (first != null && segments.isNotEmpty()) out.add(VectorContour(first, segments, closed))
            start = null
            segments = ArrayList()
        }
        fun point(index: Int) = Pt(points[index].toDouble(), points[index + 1].toDouble())
        while (iterator.hasNext()) {
            when (iterator.next(points, 0)) {
                PathIterator.VERB_MOVE -> { flush(false); start = point(0) }
                PathIterator.VERB_LINE -> segments.add(VectorSeg.Line(point(2)))
                PathIterator.VERB_QUAD -> {
                    val from = point(0)
                    val control = point(2)
                    val end = point(4)
                    segments.add(VectorSeg.Cubic(from + (control - from) * (2.0 / 3.0),
                        end + (control - end) * (2.0 / 3.0), end))
                }
                PathIterator.VERB_CUBIC -> segments.add(VectorSeg.Cubic(point(2), point(4), point(6)))
                // Rational conics are not represented by VectorSeg. Keep the existing precise
                // sampler for these uncommon paths instead of approximating them incorrectly.
                PathIterator.VERB_CONIC -> return null
                PathIterator.VERB_CLOSE -> flush(true)
                PathIterator.VERB_DONE -> break
            }
        }
        flush(false)
        return out
    }

    /** Compatible contour reader for older Android releases and rational conic paths. */
    internal fun sampledContours(source: Path, size: Double): List<VectorContour> {
        val step = size / SAMPLES_PER_EM
        val tolerance = size / DECIMATE_DENOMINATOR
        val measure = PathMeasure(source, false)
        val out = ArrayList<VectorContour>()
        val at = FloatArray(2)
        var guard = MAX_CONTOURS
        do {
            val length = measure.length
            if (length > 1e-4) {
                val count = kotlin.math.ceil(length / step).toInt().coerceIn(2, MAX_SAMPLES)
                val pts = ArrayList<Pt>(count + 1)
                for (i in 0..count) {
                    val d = length * i / count
                    if (measure.getPosTan(d, at, null)) pts.add(Pt(at[0].toDouble(), at[1].toDouble()))
                }
                val thinned = PathFlattener.decimate(pts, tolerance)
                if (thinned.size >= 3) out.add(contourOf(thinned))
            }
        } while (measure.nextContour() && guard-- > 0)
        return out
    }

    private fun contourOf(points: List<Pt>): VectorContour {
        // A closed glyph contour comes back with its last point on its first; drop the repeat.
        val last = points.size - 1
        val ring = if (near(points[0], points[last])) points.subList(0, last) else points
        return VectorContour(ring[0], ring.drop(1).map { VectorSeg.Line(it) }, closed = true)
    }

    private fun near(a: Pt, b: Pt) = kotlin.math.abs(a.x - b.x) < 1e-4 && kotlin.math.abs(a.y - b.y) < 1e-4

    /** How finely a contour is walked, in samples per em of arc length. */
    private const val SAMPLES_PER_EM = 64.0

    /** Decimation tolerance as a fraction of the em: well under a pixel at any real zoom. */
    private const val DECIMATE_DENOMINATOR = 2000.0

    private const val MAX_SAMPLES = 4096
    private const val MAX_CONTOURS = 4096
}
