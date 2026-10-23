package com.xnotes.platform

import android.app.Activity
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Path
import android.os.Bundle
import android.os.SystemClock
import com.xnotes.core.geometry.Pt
import com.xnotes.core.infinite.ShapeTessellator
import com.xnotes.core.model.Rgba
import com.xnotes.core.pal.FontFace
import com.xnotes.core.pal.FontSpec
import com.xnotes.core.pal.TextFlags
import com.xnotes.core.vector.VectorContour

class GlyphOutlineBenchmark : Instrumentation() {
    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }
    override fun onStart() {
        val result = Bundle()
        try {
            check(android.os.Build.VERSION.SDK_INT >= 34) { "Native path iteration requires API 34" }
            validatePaths()
            val text = ("O texto deve continuar nítido, com acentuação e linhas bem distribuídas. " +
                "Redimensionar a caixa não deve reconstruir cada curva das letras. ").repeat(15)
            val font = FontSpec(18.0, FontFace.SANS)
            val paint = AndroidText.textPaint(font)
            val widths = listOf(300, 450, 600, 750, 500, 650, 350, 550)
            fun run(sampled: Boolean): Pair<Double, Int> {
                var vertices = 0
                val started = SystemClock.elapsedRealtimeNanos()
                for (width in widths) {
                    val layout = AndroidText.layout(text, width, paint, TextFlags())
                    val contours = ArrayList<VectorContour>()
                    val path = Path()
                    for (line in 0 until layout.lineCount) {
                        val first = layout.getLineStart(line)
                        var last = layout.getLineEnd(line)
                        while (last > first && text[last - 1].isWhitespace()) last--
                        if (first == last) continue
                        path.reset()
                        paint.getTextPath(text, first, last, layout.getLineLeft(line), layout.getLineBaseline(line).toFloat(), path)
                        contours += if (sampled) GlyphPaths.sampledContours(path, paint.textSize.toDouble())
                                    else GlyphPaths.contours(path, paint.textSize.toDouble())
                    }
                    val mesh = ShapeTessellator.textPart(contours, Rgba(0, 0, 0)) { it + Pt.ZERO }
                    check(mesh != null && mesh.mesh.triangleCount > 0)
                    vertices += mesh.mesh.vertexCount
                }
                return (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0 / widths.size to vertices
            }
            run(false); run(true)
            val fast = (1..3).map { run(false).first }.sorted()[1]
            val legacy = (1..3).map { run(true).first }.sorted()[1]
            val measurer = AndroidTextMeasurer()
            fun cachedVector(): Double {
                val started = SystemClock.elapsedRealtimeNanos()
                for (width in widths) {
                    val height = measurer.measure(text, font, width.toDouble()).h
                    check(height > 0)
                    val runs = measurer.outlineRuns(text, font, width.toDouble(), TextFlags())
                    val part = ShapeTessellator.textRunsPart(runs, Rgba(0, 0, 0))
                    check(part != null && part.mesh.triangleCount > 0)
                }
                return (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0 / widths.size
            }
            // A software bitmap is a CPU-only prototype, not the production GL surface.
            // Allocate outside the timed section; include layout and actual native painting.
            val bitmap = Bitmap.createBitmap(widths.max(),
                widths.maxOf { AndroidText.layout(text, it, paint, TextFlags()).height }, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            fun nativeBitmap(): Double {
                val started = SystemClock.elapsedRealtimeNanos()
                for (width in widths) {
                    canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    AndroidText.layout(text, width, paint, TextFlags()).draw(canvas)
                }
                return (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0 / widths.size
            }
            val cachedCold = cachedVector()
            nativeBitmap()
            val cachedWarm = (1..3).map { cachedVector() }.sorted()[1]
            val bitmapNative = (1..3).map { nativeBitmap() }.sorted()[1]
            bitmap.recycle()
            result.putString("stream", "curve_checks=passed; chars=${text.length}; layouts=${widths.size}; native_ms=$fast; sampled_ms=$legacy; speedup=${legacy / fast}; cached_cold_ms=$cachedCold; cached_warm_ms=$cachedWarm; native_bitmap_ms=$bitmapNative\n")
            finish(Activity.RESULT_OK, result)
        } catch (error: Throwable) {
            result.putString("stream", android.util.Log.getStackTraceString(error))
            finish(Activity.RESULT_CANCELED, result)
        }
    }

    private fun validatePaths() {
        val path = Path().apply {
            moveTo(1f, 2f)
            lineTo(3f, 4f)
            quadTo(6f, 10f, 9f, 4f)
            cubicTo(11f, 5f, 12f, 6f, 13f, 7f)
            close()
            addRect(20f, 20f, 30f, 30f, Path.Direction.CCW)
        }
        val contours = GlyphPaths.contours(path, 24.0)
        check(contours.size == 2 && contours.all { it.closed })
        val segments = contours.first().segments
        check(segments[0] is com.xnotes.core.vector.VectorSeg.Line)
        val quad = segments[1] as com.xnotes.core.vector.VectorSeg.Cubic
        check(quad.c1 == Pt(5.0, 8.0) && quad.c2 == Pt(7.0, 8.0) && quad.end == Pt(9.0, 4.0))
        val cubic = segments[2] as com.xnotes.core.vector.VectorSeg.Cubic
        check(cubic.c1 == Pt(11.0, 5.0) && cubic.c2 == Pt(12.0, 6.0) && cubic.end == Pt(13.0, 7.0))
        check(GlyphPaths.contours(Path(), 24.0).isEmpty())
        val conic = Path().apply { moveTo(0f, 0f); conicTo(10f, 20f, 20f, 0f, 0.5f); close() }
        val fallback = GlyphPaths.contours(conic, 24.0)
        val sampled = GlyphPaths.sampledContours(conic, 24.0)
        check(fallback.size == sampled.size)
        check(fallback.zip(sampled).all { (a, b) ->
            a.start == b.start && a.closed == b.closed && a.segments.map { it.end } == b.segments.map { it.end }
        })
    }

}
