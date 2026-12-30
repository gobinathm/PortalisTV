package io.github.gobinathm.portalistv.player.vlc

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlin.math.abs

private const val TIMEOUT_MS = 10_000
private const val MAX_BYTES = 2 * 1024 * 1024
private const val MILLIS_PER_SECOND = 1000
private const val VARIANT_TAG = "#EXT-X-STREAM-INF"
private const val SEGMENT_TAG = "#EXTINF:"
private const val BREAK_TAG = "#EXT-X-DISCONTINUITY"
private const val END_TAG = "#EXT-X-ENDLIST"
private const val SEQUENCE_TAG = "#EXT-X-MEDIA-SEQUENCE:"
private val lastingTags = listOf("#EXT-X-KEY", "#EXT-X-MAP")
private val webSchemes = setOf("http", "https")
private val uriAttribute = Regex("URI=\"([^\"]*)\"")
private val bandwidth = Regex("[:,]BANDWIDTH=(\\d+)")

/**
 * A finished HLS recording as its list of segments, with absolute addresses.
 *
 * libVLC silently drops a seek while it plays out what it loaded before a break between segments,
 * and catch-up recordings can have a break every few seconds. So a skip in one opens the list again
 * from the segment to skip to ([from]) instead.
 */
internal class Recording private constructor(
    private val header: List<String>,
    private val segments: List<Segment>,
) {
    private class Segment(val startMs: Long, val lines: List<String>)

    /** The list from the segment that starts nearest to [positionMs], and where in the recording that is. */
    fun from(positionMs: Long): Pair<Long, String> {
        val first = segments.indices.minBy { abs(segments[it].startMs - positionMs) }
        val skipped = segments.take(first).flatMap { it.lines }
        // These apply to every segment after them, until the next one.
        val inForce = lastingTags.mapNotNull { tag -> skipped.lastOrNull { it.startsWith(tag) } }
        // Encrypted segments without a key of their own are decrypted by their number.
        val numbered = header.map { line ->
            val number = line.takeIf { it.startsWith(SEQUENCE_TAG) }?.removePrefix(SEQUENCE_TAG)?.trim()?.toLongOrNull()
            if (number == null) line else SEQUENCE_TAG + (number + first)
        }
        val lines = numbered + inForce + segments.drop(first).flatMap { it.lines } + END_TAG
        return segments[first].startMs to lines.joinToString("\n", postfix = "\n")
    }

    companion object {
        /** Loads the recording at [url], or null if it isn't a finished one with breaks: seeking works in those. */
        fun load(url: String, userAgent: String?): Recording? = try {
            var (base, text) = fetch(url, userAgent)
            variantOf(text)?.let { variant ->
                val media = fetch(base.resolve(variant).toString(), userAgent)
                base = media.first
                text = media.second
            }
            parse(base, text)
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null // An address that isn't one.
        }

        /** The best variant a master playlist offers; null for a list of segments. */
        fun variantOf(text: String): String? {
            val lines = text.lines()
            return lines.indices.filter { lines[it].startsWith(VARIANT_TAG) }
                .maxByOrNull { bandwidth.find(lines[it])?.groupValues?.get(1)?.toLongOrNull() ?: 0 }
                ?.let { index -> lines.drop(index + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim() }
        }

        /** @throws IllegalArgumentException if an address is malformed or not on the web. */
        fun parse(base: URI, text: String): Recording? {
            val lines = text.lines().map(String::trim).filter { it.isNotEmpty() && it != END_TAG }
            val headerSize = lines.indexOfFirst { it.startsWith(SEGMENT_TAG) }
            if (BREAK_TAG !in text || END_TAG !in text || headerSize < 0) return null
            val segments = segmentsOf(base, lines.drop(headerSize))
            val header = lines.take(headerSize).map { absoluteTag(base, it) }
            return if (segments.isEmpty()) null else Recording(header, segments)
        }

        private fun segmentsOf(base: URI, lines: List<String>): List<Segment> {
            val segments = mutableListOf<Segment>()
            var pending = mutableListOf<String>()
            var durationMs = 0L
            var startMs = 0L
            for (line in lines) {
                if (line.startsWith("#")) {
                    if (line.startsWith(SEGMENT_TAG)) durationMs = durationOf(line)
                    pending += absoluteTag(base, line)
                } else {
                    pending += absolute(base, line)
                    segments += Segment(startMs, pending)
                    pending = mutableListOf()
                    startMs += durationMs
                }
            }
            return segments
        }

        private fun durationOf(line: String): Long {
            val seconds = line.removePrefix(SEGMENT_TAG).substringBefore(',').trim().toDoubleOrNull() ?: 0.0
            return (seconds * MILLIS_PER_SECOND).toLong()
        }

        private fun absoluteTag(base: URI, tag: String) =
            uriAttribute.replace(tag) { "URI=\"" + absolute(base, it.groupValues[1]) + "\"" }

        /** The list is played from a local file, so it must never point at another local file. */
        private fun absolute(base: URI, address: String): String {
            val resolved = base.resolve(address)
            require(resolved.scheme?.lowercase() in webSchemes) { "Not a web address" }
            return resolved.toString()
        }

        private fun fetch(url: String, userAgent: String?): Pair<URI, String> {
            val connection = URL(url).openConnection() as? HttpURLConnection ?: throw IOException("Not a web address")
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                userAgent?.let { connection.setRequestProperty("User-Agent", httpSafeAgent(it)) }
                val text = connection.inputStream.use { it.readLimited() }
                // After redirects: addresses in the list are relative to where it really came from.
                return URI.create(connection.url.toString()) to text
            } finally {
                connection.disconnect()
            }
        }

        private fun InputStream.readLimited(): String {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = read(buffer)
                if (count < 0) return out.toString("UTF-8")
                out.write(buffer, 0, count)
                if (out.size() > MAX_BYTES) throw IOException("Playlist too long")
            }
        }
    }
}
