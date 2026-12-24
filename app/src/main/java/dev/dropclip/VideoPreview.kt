package dev.dropclip

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** The name, channel and picture of a video, shown before downloading. */
class VideoPreview(val title: String, val channel: String, val picture: Bitmap?)

/** Asks YouTube for the video's details. Uses the network, so never call it on the main thread. */
fun loadPreview(videoUrl: String): VideoPreview {
    val address = "https://www.youtube.com/oembed?format=json&url=" + Uri.encode(videoUrl)
    val json = JSONObject(String(readBytes(address)))
    // A missing picture is fine: the name is what matters.
    val picture = runCatching {
        val bytes = readBytes(json.getString("thumbnail_url"))
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
    return VideoPreview(json.getString("title"), json.optString("author_name"), picture)
}

private fun readBytes(address: String): ByteArray {
    val connection = URL(address).openConnection() as HttpURLConnection
    connection.connectTimeout = 10_000
    connection.readTimeout = 10_000
    try {
        return connection.inputStream.use { it.readBytes() }
    } finally {
        connection.disconnect()
    }
}
