package com.xnotes.core.workspace

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceItemClipboardTest {
    @Test fun clearingClipboardResetsCutStateForNextDocument() {
        WorkspaceItemClipboard.fromCut = true
        WorkspaceItemClipboard.clear()
        assertTrue(WorkspaceItemClipboard.items.isEmpty())
        assertFalse(WorkspaceItemClipboard.fromCut)
    }
}
