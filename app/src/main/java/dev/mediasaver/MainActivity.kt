package dev.mediasaver

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView

class MainActivity : Activity() {
    private val heights = listOf(360, 720, 1080)

    private lateinit var link: EditText
    private lateinit var format: RadioGroup
    private lateinit var quality: Spinner
    private lateinit var action: Button
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        link = findViewById(R.id.link)
        format = findViewById(R.id.format)
        quality = findViewById(R.id.quality)
        action = findViewById(R.id.action)
        progress = findViewById(R.id.progress)
        status = findViewById(R.id.status)

        quality.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, heights.map { "${it}p" }
        )
        quality.setSelection(heights.indexOf(720))

        val qualityRow = findViewById<View>(R.id.qualityRow)
        format.setOnCheckedChangeListener { _, id ->
            qualityRow.visibility = if (id == R.id.mp4) View.VISIBLE else View.GONE
        }
        findViewById<Button>(R.id.openYoutube).setOnClickListener { openYoutube() }
        action.setOnClickListener {
            if (DownloadState.busy) DownloadService.cancel(this) else startDownload()
        }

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
        DownloadService.start(this, url, audioOnly, heights[quality.selectedItemPosition])
    }

    private fun showState() {
        action.setText(if (DownloadState.busy) R.string.cancel else R.string.download)
        progress.visibility = if (DownloadState.busy) View.VISIBLE else View.INVISIBLE
        progress.isIndeterminate = DownloadState.percent == 0
        progress.progress = DownloadState.percent
        status.text = DownloadState.message.ifEmpty { getString(R.string.ready) }
    }
}
