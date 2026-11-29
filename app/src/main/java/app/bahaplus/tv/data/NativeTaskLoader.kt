package app.bahaplus.tv.data

import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One replaceable operation over a closeable transport. Cancellation also retires queued UI callbacks. */
internal class NativeTaskLoader(private val deliver: (() -> Unit) -> Unit) {
    private class Request(val resource: AutoCloseable) { var future: Future<*>? = null }
    private val executor = ThreadPoolExecutor(2, 2, 10, TimeUnit.SECONDS, LinkedBlockingQueue()).apply {
        allowCoreThreadTimeOut(true)
    }
    @Volatile private var current: Request? = null
    @Volatile private var closed = false

    fun <C : AutoCloseable, T> load(resource: C, operation: (C) -> T, done: (Result<T>) -> Unit) {
        cancel()
        if (closed) { resource.close(); return }
        val request = Request(resource)
        current = request
        request.future = executor.submit {
            val result = try { runCatching { operation(resource) } } finally { resource.close() }
            if (!closed && current === request) deliver {
                if (!closed && current === request) { current = null; done(result) }
            }
        }
    }

    fun cancel() {
        val previous = current
        current = null
        previous?.resource?.close()
        previous?.future?.cancel(true)
        executor.purge()
    }

    fun destroy() { closed = true; cancel(); executor.shutdownNow() }
}
