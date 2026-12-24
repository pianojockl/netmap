package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

internal suspend fun <T> scanPortsConcurrently(
    ports: List<Int>,
    concurrency: Int,
    onProgress: (scanned: Int, total: Int) -> Unit,
    worker: suspend (Int) -> T?,
    onResult: (T) -> Unit,
): List<T> = coroutineScope {
    val total = ports.size
    if (total == 0) return@coroutineScope emptyList()

    val scanned = AtomicInteger(0)
    val results = Collections.synchronizedList(mutableListOf<T>())
    val queue = Channel<Int>(Channel.UNLIMITED)
    ports.forEach { queue.trySend(it) }
    queue.close()

    val lastProgressNanos = AtomicLong(0L)
    fun report(done: Int) {
        if (done == total) {
            lastProgressNanos.set(System.nanoTime())
            onProgress(done, total)
            return
        }
        val now = System.nanoTime()
        val last = lastProgressNanos.get()
        if (now - last >= PROGRESS_INTERVAL_NANOS &&
            lastProgressNanos.compareAndSet(last, now)
        ) {
            onProgress(done, total)
        }
    }

    val workerCount = minOf(concurrency.coerceAtLeast(1), total)
    val jobs = List(workerCount) {
        launch(Dispatchers.IO) {
            for (port in queue) {
                ensureActive()
                val result = worker(port)
                ensureActive()
                if (result != null) {
                    results.add(result)
                    onResult(result)
                }
                report(scanned.incrementAndGet())
            }
        }
    }
    jobs.forEach { it.join() }
    results.toList()
}

private const val PROGRESS_INTERVAL_NANOS = 50_000_000L
