package dev.mediasaver

import java.net.URI

private val urlPattern = Regex("""https?://\S+""")
private val hosts = listOf("youtube.com", "youtu.be")

/** Finds a YouTube link inside pasted or shared text, or returns null. */
fun findVideoLink(text: String): String? =
    urlPattern.findAll(text).map { it.value }.firstOrNull { url ->
        val host = runCatching { URI(url).host }.getOrNull()?.lowercase()
        host != null && hosts.any { host == it || host.endsWith(".$it") }
    }
