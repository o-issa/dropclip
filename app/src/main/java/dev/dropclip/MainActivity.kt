package dev.dropclip

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var link: EditText
    private lateinit var format: RadioGroup
    private lateinit var quality: RadioGroup
    private lateinit var action: Button
    private lateinit var queueList: LinearLayout

    private val mainThread = Handler(Looper.getMainLooper())
    private val previewLater = Runnable { loadPreviewFor(previewUrl) }
    private var previewUrl: String? = null
    private var previewTitle: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        link = findViewById(R.id.link)
        format = findViewById(R.id.format)
        quality = findViewById(R.id.quality)
        action = findViewById(R.id.action)
        queueList = findViewById(R.id.queueList)

        val qualityRow = findViewById<View>(R.id.qualityRow)
        format.setOnCheckedChangeListener { _, id ->
            qualityRow.visibility = if (id == R.id.mp4) View.VISIBLE else View.GONE
        }
        findViewById<Button>(R.id.openYoutube).setOnClickListener { openYoutube() }
        findViewById<Button>(R.id.paste).setOnClickListener { pasteLink() }
        action.setOnClickListener { addToQueue() }
        findViewById<Button>(R.id.clearFinished).setOnClickListener { DownloadQueue.clearFinished() }

        link.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = linkChanged(s.toString())
        })

        // Only a new share fills in the link, not a screen rotation.
        if (savedInstanceState == null) readSharedLink(intent)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readSharedLink(intent)
    }

    override fun onStart() {
        super.onStart()
        DownloadQueue.listener = { showQueue() }
        showQueue()
    }

    override fun onStop() {
        DownloadQueue.listener = null
        super.onStop()
    }

    private fun readSharedLink(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        fillLinks(text)
    }

    private fun pasteLink() {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0).coerceToText(this).toString()
        fillLinks(text)
    }

    /** Keeps only the links when the text has some, so "Watch this: https://…" becomes the link. */
    private fun fillLinks(text: String) {
        link.setText(findVideoLinks(text).joinToString(" ").ifEmpty { text })
    }

    private fun linkChanged(text: String) {
        val urls = findVideoLinks(text)
        if (urls.size > 1) {
            previewUrl = null
            previewTitle = null
            mainThread.removeCallbacks(previewLater)
            showPreview(getString(R.string.many_links, urls.size), "", null)
            return
        }
        val url = urls.firstOrNull()
        if (url != null && url == previewUrl) return
        previewUrl = url
        previewTitle = null
        mainThread.removeCallbacks(previewLater)
        if (url == null) {
            findViewById<View>(R.id.preview).visibility = View.GONE
            return
        }
        showPreview(getString(R.string.preview_loading), "", null)
        mainThread.postDelayed(previewLater, 400) // wait until typing stops
    }

    private fun loadPreviewFor(url: String?) {
        if (url == null) return
        thread {
            val preview = runCatching { loadPreview(url) }.getOrNull()
            mainThread.post {
                // Ignore the answer if the link changed meanwhile, so the name always matches it.
                if (url != previewUrl || isDestroyed) return@post
                if (preview == null) {
                    showPreview(getString(R.string.preview_failed), "", null)
                } else {
                    previewTitle = preview.title
                    showPreview(preview.title, preview.channel, preview.picture)
                }
            }
        }
    }

    private fun showPreview(title: String, channel: String, picture: Bitmap?) {
        findViewById<View>(R.id.preview).visibility = View.VISIBLE
        findViewById<TextView>(R.id.previewTitle).text = title
        findViewById<TextView>(R.id.previewChannel).text = channel
        val pictureView = findViewById<ImageView>(R.id.previewPicture)
        pictureView.setImageBitmap(picture)
        pictureView.visibility = if (picture == null) View.GONE else View.VISIBLE
    }

    private fun openYoutube() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, e.localizedMessage, Toast.LENGTH_LONG).show()
        }
    }

    private fun addToQueue() {
        val urls = findVideoLinks(link.text.toString())
        if (urls.isEmpty()) {
            link.error = getString(R.string.bad_link)
            return
        }
        val audioOnly = format.checkedRadioButtonId == R.id.mp3
        val height = when (quality.checkedRadioButtonId) {
            R.id.q360 -> 360
            R.id.q1080 -> 1080
            else -> 720
        }
        val knownTitle = if (urls.size == 1) previewTitle else null
        urls.forEach { DownloadQueue.add(it, audioOnly, height, knownTitle) }
        DownloadService.start(this)
        link.setText("") // ready for the next link
    }

    private fun showQueue() {
        val items = DownloadQueue.snapshot()
        // Rebuild the rows only when the list itself changed, not on every percent.
        val shown = (0 until queueList.childCount).map { queueList.getChildAt(it).tag }
        if (shown != items.map { it.id }) {
            queueList.removeAllViews()
            items.forEach {
                val row = layoutInflater.inflate(R.layout.queue_item, queueList, false)
                row.tag = it.id
                queueList.addView(row)
            }
        }
        items.forEachIndexed { index, item -> showItem(queueList.getChildAt(index), item) }

        val finished = items.any { it.status != Status.WAITING && it.status != Status.RUNNING }
        findViewById<View>(R.id.clearFinished).visibility = if (finished) View.VISIBLE else View.GONE
        findViewById<View>(R.id.emptyQueue).visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showItem(row: View, item: QueueItem) {
        val status = item.status
        val kind = if (item.audioOnly) "MP3" else "MP4 ${item.height}p"
        val state = when (status) {
            Status.WAITING -> getString(R.string.waiting)
            Status.RUNNING -> item.detail
            Status.DONE -> getString(R.string.saved)
            Status.FAILED -> getString(R.string.failed, item.detail)
            Status.CANCELLED -> getString(R.string.cancelled)
        }
        row.findViewById<TextView>(R.id.itemTitle).text = item.title
        row.findViewById<TextView>(R.id.itemStatus).text = "$kind · $state"

        val progress = row.findViewById<ProgressBar>(R.id.itemProgress)
        progress.visibility = if (status == Status.RUNNING) View.VISIBLE else View.GONE
        progress.isIndeterminate = item.percent == 0
        progress.progress = item.percent

        val button = row.findViewById<Button>(R.id.itemButton)
        button.visibility = if (status == Status.DONE) View.GONE else View.VISIBLE
        when (status) {
            Status.WAITING, Status.RUNNING -> {
                button.setText(if (status == Status.WAITING) R.string.remove else R.string.cancel)
                button.setOnClickListener { DownloadQueue.cancel(item) }
            }
            else -> {
                button.setText(R.string.retry)
                button.setOnClickListener {
                    DownloadQueue.retry(item)
                    DownloadService.start(this)
                }
            }
        }
    }
}
