package com.xnotes.core.util

import java.util.concurrent.Executor

/** One active computation and one latest pending input; intermediate pointer samples are replaced. */
class ConflatedWork<T : Any>(private val executor: Executor, private val work: (T) -> Unit) {
    private var pending: T? = null
    private var running = false

    fun submit(value: T) {
        synchronized(this) {
            pending = value
            if (running) return
            running = true
        }
        executor.execute {
            while (true) {
                val next = synchronized(this) {
                    val value = pending
                    pending = null
                    if (value == null) running = false
                    value
                } ?: break
                work(next)
            }
        }
    }

    /** A running computation may finish; its owner decides whether the result is still relevant. */
    fun clear() = synchronized(this) { pending = null }
}
