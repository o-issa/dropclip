package dev.dropclip

import java.net.URI

private val urlPattern = Regex("""https?://\S+""")
private val hosts = listOf("youtube.com", "youtu.be")

/** Finds every YouTube link inside pasted or shared text, without repeats. */
fun findVideoLinks(text: String): List<String> =
    urlPattern.findAll(text).map { it.value }.filter { url ->
        val host = runCatching { URI(url).host }.getOrNull()?.lowercase()
        host != null && hosts.any { host == it || host.endsWith(".$it") }
    }.distinct().toList()
