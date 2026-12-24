package dev.mediasaver

import android.os.Handler
import android.os.Looper

/** What the download is doing now. The service writes it, the screen shows it. */
object DownloadState {
    @Volatile var busy = false
        private set
    @Volatile var percent = 0
        private set
    @Volatile var message = ""
        private set

    /** Called on the main thread after every change. */
    var listener: (() -> Unit)? = null

    private val mainThread = Handler(Looper.getMainLooper())

    fun set(busy: Boolean, percent: Int, message: String) {
        this.busy = busy
        this.percent = percent
        this.message = message
        mainThread.post { listener?.invoke() }
    }
}
