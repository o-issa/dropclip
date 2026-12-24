package dev.dropclip

import android.os.Handler
import android.os.Looper
import com.yausername.youtubedl_android.YoutubeDL
import java.util.concurrent.Executors
import kotlin.concurrent.thread

enum class Status { WAITING, RUNNING, DONE, FAILED, CANCELLED }

class QueueItem(val id: Int, val url: String, val audioOnly: Boolean, val height: Int, title: String?) {
    @Volatile var title: String = title ?: url
    @Volatile var status = Status.WAITING
    @Volatile var percent = 0
    @Volatile var detail = "" // what it is doing now, or why it failed
    @Volatile var cancelRequested = false
    val processId get() = "download-$id"
}

/** The list of downloads. The service works through it, the screen shows it. Kept in memory only. */
object DownloadQueue {
    private val items = mutableListOf<QueueItem>()
    private var nextId = 1
    private var workerActive = false

    /** Called on the main thread after every change. */
    var listener: (() -> Unit)? = null

    private val mainThread = Handler(Looper.getMainLooper())
    private val titleLoader = Executors.newSingleThreadExecutor()

    @Synchronized fun snapshot(): List<QueueItem> = items.toList()

    @Synchronized fun isWorkerActive() = workerActive

    /** [title] is null when we don't know it yet; then it is looked up in the background. */
    fun add(url: String, audioOnly: Boolean, height: Int, title: String?) {
        val item = synchronized(this) {
            QueueItem(nextId++, url, audioOnly, height, title).also { items.add(it) }
        }
        changed()
        if (title == null) titleLoader.execute {
            runCatching { loadPreview(url).title }.onSuccess {
                item.title = it
                changed()
            }
        }
    }

    /** True for the one caller that should start working through the queue. */
    @Synchronized fun claimWorker(): Boolean {
        if (workerActive) return false
        workerActive = true
        return true
    }

    /** The next download, or null when nothing is waiting. After null the worker must stop. */
    @Synchronized fun nextOrRelease(): QueueItem? {
        val next = items.firstOrNull { it.status == Status.WAITING }
        if (next == null) workerActive = false else next.status = Status.RUNNING
        return next
    }

    /** Removes a waiting download, or stops the running one. */
    fun cancel(item: QueueItem) {
        val running = synchronized(this) {
            if (item.status == Status.WAITING) items.remove(item)
            item.status == Status.RUNNING
        }
        if (running) {
            item.cancelRequested = true
            thread { YoutubeDL.getInstance().destroyProcessById(item.processId) }
        }
        changed()
    }

    fun retry(item: QueueItem) {
        synchronized(this) {
            item.cancelRequested = false
            item.percent = 0
            item.detail = ""
            item.status = Status.WAITING
        }
        changed()
    }

    fun clearFinished() {
        synchronized(this) {
            items.removeAll { it.status != Status.WAITING && it.status != Status.RUNNING }
        }
        changed()
    }

    fun changed() {
        mainThread.post { listener?.invoke() }
    }
}
