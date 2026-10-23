package com.xnotes.core.util

import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConflatedWorkTest {
    private class ManualExecutor : Executor {
        val tasks = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) { tasks.addLast(command) }
        fun runNext() { tasks.removeFirst().run() }
    }

    @Test fun pointerBurstRunsOnlyLatestLayoutOffTheSubmittingThread() {
        val executor = ManualExecutor()
        val rendered = mutableListOf<Int>()
        val worker = ConflatedWork<Int>(executor) { rendered.add(it) }
        repeat(1000) { worker.submit(it) }
        assertTrue(rendered.isEmpty())
        assertEquals(1, executor.tasks.size)
        executor.runNext()
        assertEquals(listOf(999), rendered)
    }

    @Test fun currentPreviewFinishesAndThenLatestPendingLayoutRuns() {
        val executor = ManualExecutor()
        val rendered = mutableListOf<Int>()
        lateinit var worker: ConflatedWork<Int>
        worker = ConflatedWork(executor) { value ->
            if (value == 0) for (next in 1..100) worker.submit(next)
            rendered.add(value)
        }
        worker.submit(0)
        executor.runNext()
        assertEquals(listOf(0, 100), rendered)
        worker.submit(200)
        executor.runNext()
        assertEquals(listOf(0, 100, 200), rendered)
    }

    @Test fun removingAnItemDropsPendingLayouts() {
        val executor = ManualExecutor()
        val rendered = mutableListOf<Int>()
        val worker = ConflatedWork<Int>(executor) { rendered.add(it) }
        worker.submit(1)
        worker.clear()
        executor.runNext()
        assertTrue(rendered.isEmpty())
        worker.submit(2)
        executor.runNext()
        assertEquals(listOf(2), rendered)
    }
}
