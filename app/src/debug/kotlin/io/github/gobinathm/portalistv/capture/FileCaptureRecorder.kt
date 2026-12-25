package io.github.gobinathm.portalistv.capture

import io.github.gobinathm.portalistv.core.stalker.CaptureRedaction
import io.github.gobinathm.portalistv.core.stalker.Exchange
import io.github.gobinathm.portalistv.core.stalker.ExchangeRecorder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything a screen loads fits; a portal's whole channel list, megabytes long, doesn't. */
private const val MAX_BODY_CHARS = 512 * 1024

/**
 * Appends each exchange to one file per app run, after [CaptureRedaction]. Debug builds only;
 * the files stay on the device until pulled with adb, and are reviewed before any of their
 * content is committed as a fixture. Very long replies leave only their size: redacting one takes a TV
 * half a minute, while every other reply waits. tools/portal-check captures those.
 */
internal class FileCaptureRecorder(private val dir: File) : ExchangeRecorder {
    private val file by lazy {
        dir.mkdirs()
        File(dir, "capture-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.txt")
    }

    @Synchronized
    override fun record(exchange: Exchange) {
        val query = exchange.query.joinToString("&") { (name, value) -> CaptureRedaction.redact("$name=$value") }
        val body = if (exchange.body.length > MAX_BODY_CHARS) {
            "(${exchange.body.length} characters, not kept)"
        } else {
            CaptureRedaction.redact(exchange.body)
        }
        file.appendText("### ${exchange.label} HTTP ${exchange.httpCode}\n$query\n$body\n\n")
    }
}
