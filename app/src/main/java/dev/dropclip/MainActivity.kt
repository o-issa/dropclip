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
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.TextView
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var link: EditText
    private lateinit var format: RadioGroup
    private lateinit var quality: RadioGroup
    private lateinit var action: Button
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView

    private val mainThread = Handler(Looper.getMainLooper())
    private val previewLater = Runnable { loadPreviewFor(previewUrl) }
    private var previewUrl: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        link = findViewById(R.id.link)
        format = findViewById(R.id.format)
        quality = findViewById(R.id.quality)
        action = findViewById(R.id.action)
        progress = findViewById(R.id.progress)
        status = findViewById(R.id.status)

        val qualityRow = findViewById<View>(R.id.qualityRow)
        format.setOnCheckedChangeListener { _, id ->
            qualityRow.visibility = if (id == R.id.mp4) View.VISIBLE else View.GONE
        }
        findViewById<Button>(R.id.openYoutube).setOnClickListener { openYoutube() }
        findViewById<Button>(R.id.paste).setOnClickListener { pasteLink() }
        action.setOnClickListener {
            if (DownloadState.busy) DownloadService.cancel(this) else startDownload()
        }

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
        DownloadState.listener = { showState() }
        showState()
    }

    override fun onStop() {
        DownloadState.listener = null
        super.onStop()
    }

    private fun readSharedLink(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        link.setText(findVideoLink(text) ?: text)
    }

    private fun pasteLink() {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0).coerceToText(this).toString()
        link.setText(findVideoLink(text) ?: text)
    }

    private fun linkChanged(text: String) {
        val url = findVideoLink(text)
        if (url == previewUrl) return
        previewUrl = url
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
            status.text = e.localizedMessage
        }
    }

    private fun startDownload() {
        val url = findVideoLink(link.text.toString())
        if (url == null) {
            link.error = getString(R.string.bad_link)
            return
        }
        val audioOnly = format.checkedRadioButtonId == R.id.mp3
        val height = when (quality.checkedRadioButtonId) {
            R.id.q360 -> 360
            R.id.q1080 -> 1080
            else -> 720
        }
        DownloadService.start(this, url, audioOnly, height)
    }

    private fun showState() {
        action.setText(if (DownloadState.busy) R.string.cancel else R.string.download)
        progress.visibility = if (DownloadState.busy) View.VISIBLE else View.GONE
        progress.isIndeterminate = DownloadState.percent == 0
        progress.progress = DownloadState.percent
        status.text = DownloadState.message.ifEmpty { getString(R.string.ready) }
    }
}
