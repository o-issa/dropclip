package dev.mediasaver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/** Runs one download at a time. A service keeps going when the screen is off. */
class DownloadService : Service() {
    @Volatile private var cancelled = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            if (DownloadState.busy) {
                cancelled = true
                thread { YoutubeDL.getInstance().destroyProcessById(PROCESS_ID) }
            } else {
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val url = intent?.getStringExtra(EXTRA_URL)
        if (url == null || DownloadState.busy) return START_NOT_STICKY
        val audioOnly = intent.getBooleanExtra(EXTRA_AUDIO, true)
        val height = intent.getIntExtra(EXTRA_HEIGHT, 720)

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel), NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

        cancelled = false
        DownloadState.set(true, 0, "Preparing…")
        thread {
            val result = try {
                "Saved to Downloads/MediaSaver:\n" + download(url, audioOnly, height)
            } catch (e: Exception) {
                if (cancelled) "Cancelled" else "Failed: " + shortError(e)
            }
            DownloadState.set(false, 0, result)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /** Downloads into a private folder first, then copies the finished file to Downloads. */
    private fun download(url: String, audioOnly: Boolean, height: Int): String {
        val engine = YoutubeDL.getInstance()
        engine.init(applicationContext)
        FFmpeg.getInstance().init(applicationContext)
        updateEngineOnceADay()

        val folder = File(cacheDir, "download")
        folder.deleteRecursively()
        folder.mkdirs()
        try {
            if (cancelled) throw IOException("Cancelled")
            DownloadState.set(true, 0, "Getting the video…")
            engine.execute(request(url, audioOnly, height, folder), PROCESS_ID, false) { percent, _, _ ->
                val p = percent.toInt().coerceIn(0, 100)
                DownloadState.set(true, p, if (p < 100) "Downloading… $p%" else "Finishing…")
            }
            if (cancelled) throw IOException("Cancelled")

            val wanted = if (audioOnly) "mp3" else "mp4"
            val file = folder.listFiles()?.firstOrNull { it.extension == wanted }
                ?: throw IOException("No $wanted file was created")
            saveToDownloads(file, if (audioOnly) "audio/mpeg" else "video/mp4")
            return file.name
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun request(url: String, audioOnly: Boolean, height: Int, folder: File) =
        YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("--embed-metadata")
            addOption("-o", "${folder.absolutePath}/%(title).100B.%(ext)s")
            if (audioOnly) {
                addOption("-x")
                addOption("--audio-format", "mp3")
                addOption("--audio-quality", "0")
            } else {
                // Prefer H.264 + AAC, which plays everywhere. Otherwise take what exists.
                addOption(
                    "-f",
                    "bv*[vcodec^=avc1][height<=$height]+ba[ext=m4a]/" +
                        "bv*[height<=$height]+ba/b[height<=$height]"
                )
                addOption("--merge-output-format", "mp4")
                addOption("--remux-video", "mp4")
            }
        }

    /** YouTube changes often, so an old yt-dlp stops working. */
    private fun updateEngineOnceADay() {
        val prefs = getSharedPreferences("engine", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("updated", 0) < 24 * 60 * 60 * 1000L) return
        DownloadState.set(true, 0, "Updating the download engine…")
        try {
            YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.STABLE)
            prefs.edit().putLong("updated", now).apply()
        } catch (e: Exception) {
            // Not fatal: try with the version we already have.
        }
    }

    private fun saveToDownloads(file: File, mimeType: String) {
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MediaSaver")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(collection, values) ?: throw IOException("Could not create the file")
        try {
            val output = contentResolver.openOutputStream(uri) ?: throw IOException("Could not write the file")
            output.use { out -> file.inputStream().use { it.copyTo(out) } }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, done, null, null)
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null) // don't leave a half-written file
            throw e
        }
    }

    private fun shortError(e: Exception): String {
        val text = e.message ?: return e.javaClass.simpleName
        return text.lines().lastOrNull { it.startsWith("ERROR:") } ?: text.takeLast(300)
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Downloading…")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val NOTIFICATION_ID = 1
        private const val PROCESS_ID = "download"
        private const val ACTION_CANCEL = "cancel"
        private const val EXTRA_URL = "url"
        private const val EXTRA_AUDIO = "audio"
        private const val EXTRA_HEIGHT = "height"

        fun start(context: Context, url: String, audioOnly: Boolean, height: Int) {
            context.startForegroundService(
                Intent(context, DownloadService::class.java)
                    .putExtra(EXTRA_URL, url)
                    .putExtra(EXTRA_AUDIO, audioOnly)
                    .putExtra(EXTRA_HEIGHT, height)
            )
        }

        fun cancel(context: Context) {
            context.startService(Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL))
        }
    }
}
