package com.xnotes.core.pal

import com.xnotes.core.geometry.Pt
import com.xnotes.core.vector.VectorContour

/** Immutable local geometry of a fully shaped text run, shared across widths and placements. */
class TextOutline(val contours: List<VectorContour>)

/** A cached run placed by the platform's layout engine; shaping and bidi stay platform-owned. */
data class TextOutlineRun(val outline: TextOutline, val origin: Pt)
