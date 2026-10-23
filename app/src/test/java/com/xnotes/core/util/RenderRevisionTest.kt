package com.xnotes.core.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RenderRevisionTest {
    @Test fun previewsRemainVisibleWhileNewerWorkIsPending() {
        val gate = RenderRevision()
        val first = gate.request()
        gate.request()
        assertTrue(gate.accept(first))
    }

    @Test fun releaseRejectsOlderResultsUntilFinalRevisionArrives() {
        val gate = RenderRevision()
        val old = gate.request()
        val final = gate.request()
        gate.settle()
        assertFalse(gate.accept(old))
        assertTrue(gate.accept(final))
        assertFalse(gate.accept(old))
        assertFalse(gate.accept(final))
    }

    @Test fun newGestureCanPublishAfterPreviousReleaseWithoutAnOldCompletionWinning() {
        val gate = RenderRevision()
        val previous = gate.request()
        gate.settle()
        val next = gate.request()
        assertTrue(gate.accept(next))
        assertFalse(gate.accept(previous))
        assertFalse(gate.accept(next + 1))
    }
}
