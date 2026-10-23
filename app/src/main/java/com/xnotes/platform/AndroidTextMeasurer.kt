package com.xnotes.platform

import android.graphics.Path
import android.graphics.Typeface
import android.os.Build
import android.os.LocaleList
import android.text.Layout
import android.text.PrecomputedText
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.util.LruCache
import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.pal.FontSpec
import com.xnotes.core.pal.LineMetrics
import com.xnotes.core.pal.TextFlags
import com.xnotes.core.pal.TextMeasurer
import com.xnotes.core.pal.TextOutline
import com.xnotes.core.pal.TextOutlineRun
import com.xnotes.core.shapes.FreePath
import com.xnotes.core.vector.VectorContour

/** Shared bounded caches let height, outlines and repeated resize widths reuse native layout. */
class AndroidTextMeasurer : TextMeasurer {
    private data class FontKey(val font: FontSpec, val face: Typeface?, val locales: LocaleList)
    private data class TextKey(val text: String, val font: FontKey)
    private data class LayoutKey(val text: TextKey, val width: Int, val flags: TextFlags)

    private val prepared = object : LruCache<TextKey, CharSequence>(64_000) {
        override fun sizeOf(key: TextKey, value: CharSequence) = key.text.length.coerceAtLeast(1)
    }
    private val layouts = LruCache<LayoutKey, StaticLayout>(8)
    private val lines = object : LruCache<TextKey, TextOutline>(32_000) {
        override fun sizeOf(key: TextKey, value: TextOutline) =
            (key.text.length + value.contours.sumOf { 1 + it.segments.size }).coerceAtLeast(1)
    }

    private fun fontKey(font: FontSpec, paint: TextPaint) = FontKey(font, paint.typeface, paint.textLocales)

    private fun layout(text: String, font: FontSpec, width: Double, flags: TextFlags): Pair<StaticLayout, FontKey> {
        val paint = AndroidText.textPaint(font)
        val fk = fontKey(font, paint)
        val key = TextKey(text, fk)
        val lk = LayoutKey(key, width.toInt().coerceAtLeast(1), flags)
        layouts.get(lk)?.let { return it to fk }
        val sequence = prepared.get(key) ?: (if (Build.VERSION.SDK_INT >= 28) {
            PrecomputedText.create(text, PrecomputedText.Params.Builder(paint)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR).build())
        } else text).also { prepared.put(key, it) }
        val result = StaticLayout.Builder.obtain(sequence, 0, sequence.length, paint, lk.width)
            .setAlignment(if (flags.alignLeft) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_CENTER)
            .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setIncludePad(false).build()
        layouts.put(lk, result)
        return result to fk
    }

    override fun measure(text: String, font: FontSpec, wrapWidth: Double, flags: TextFlags): Rect =
        Rect(0.0, 0.0, wrapWidth, layout(text.ifEmpty { " " }, font, wrapWidth, flags).first.height.toDouble())

    override fun lineHeight(font: FontSpec): Double = AndroidText.lineHeight(font)

    override fun metrics(font: FontSpec): LineMetrics {
        val fm = AndroidText.textPaint(font).fontMetrics
        return LineMetrics(ascent = -fm.ascent.toDouble(), descent = fm.descent.toDouble())
    }

    override fun outlineRuns(text: String, font: FontSpec, wrapWidth: Double, flags: TextFlags): List<TextOutlineRun> {
        if (text.isBlank()) return emptyList()
        val (layout, fk) = layout(text, font, wrapWidth, flags)
        val out = ArrayList<TextOutlineRun>(layout.lineCount)
        for (line in 0 until layout.lineCount) {
            val start = layout.getLineStart(line)
            var end = layout.getLineEnd(line)
            while (end > start && text[end - 1].isWhitespace()) end--
            if (end <= start) continue
            val key = TextKey(text.substring(start, end), fk)
            val geometry = lines.get(key) ?: run {
                val path = Path()
                // Cache the complete shaped line, never individual Unicode characters. This
                // retains ligatures, combining marks and font fallback exactly as before.
                layout.paint.getTextPath(key.text, 0, key.text.length, 0f, 0f, path)
                TextOutline(GlyphPaths.contours(path, layout.paint.textSize.toDouble())).also { lines.put(key, it) }
            }
            out += TextOutlineRun(geometry, Pt(layout.getLineLeft(line).toDouble(), layout.getLineBaseline(line).toDouble()))
        }
        return out
    }

    override fun outline(text: String, font: FontSpec, wrapWidth: Double, flags: TextFlags): List<VectorContour> =
        outlineRuns(text, font, wrapWidth, flags).flatMap { run ->
            FreePath.map(run.outline.contours) { it + run.origin }
        }

    override fun advances(text: String, font: FontSpec): DoubleArray {
        if (text.isEmpty()) return DoubleArray(0)
        val widths = FloatArray(text.length)
        AndroidText.textPaint(font).getTextWidths(text, widths)
        return DoubleArray(text.length) { widths[it].toDouble() }
    }
}
