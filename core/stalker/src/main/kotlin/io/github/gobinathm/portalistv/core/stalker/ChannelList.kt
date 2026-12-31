package io.github.gobinathm.portalistv.core.stalker

/** What [parseChannel] looks at. */
private val CHANNEL_FIELDS = setOf(
    "id",
    "name",
    "number",
    "cmd",
    "logo",
    "tv_genre_id",
    "censored",
    "enable_tv_archive",
    "tv_archive_duration",
)

/** Channels are the objects this deep in `{"js":{"data":[{...}]}}`, also where data is keyed by index. */
private const val CHANNEL_DEPTH = 4

/** The fields kept are a small part of the list. */
private const val EXPECTED_SHARE = 4

/**
 * The reply with every channel, without the fields the app doesn't use. Portals send megabytes of them,
 * and parsing those takes a TV box many seconds, even with a parser that is told to skip them.
 *
 * A body that isn't well-formed comes back as it is, for the parser to deal with.
 */
internal fun slimChannelList(body: String): String = try {
    ChannelListSlimmer(body).slim()
} catch (_: UnexpectedTextException) {
    body
}

private class UnexpectedTextException : Exception()

/** Walks through [text] once, jumping from quote to quote inside strings. */
private class ChannelListSlimmer(private val text: String) {
    private val out = StringBuilder(text.length / EXPECTED_SHARE)
    private var pos = 0

    fun slim(): String {
        var depth = 0
        var copied = 0
        while (pos < text.length) {
            when (text[pos]) {
                '"' -> skipString()
                '{', '[' -> {
                    depth++
                    pos++
                    if (depth == CHANNEL_DEPTH && text[pos - 1] == '{') {
                        out.append(text, copied, pos)
                        copyChannelFields()
                        copied = pos
                    }
                }
                '}', ']' -> {
                    depth--
                    pos++
                }
                else -> pos++
            }
        }
        return out.append(text, copied, text.length).toString()
    }

    /** From after a channel's opening brace to its closing one. */
    private fun copyChannelFields() {
        var first = true
        while (next() != '}') {
            val start = pos
            expect('"')
            skipString()
            val name = text.substring(start + 1, pos - 1)
            next()
            expect(':')
            pos++
            next()
            skipValue()
            if (name in CHANNEL_FIELDS) {
                if (!first) out.append(',')
                out.append(text, start, pos)
                first = false
            }
            if (next() == ',') pos++ else expect('}')
        }
    }

    /** Moves to the next character that isn't white space, and returns it. */
    private fun next(): Char {
        while (pos < text.length && text[pos].isWhitespace()) pos++
        if (pos == text.length) throw UnexpectedTextException()
        return text[pos]
    }

    private fun expect(char: Char) {
        if (text[pos] != char) throw UnexpectedTextException()
    }

    private fun skipValue() {
        when (text[pos]) {
            '"' -> skipString()
            '{', '[' -> skipNested()
            else -> while (pos < text.length && text[pos] != ',' && text[pos] != '}') pos++
        }
    }

    private fun skipNested() {
        var depth = 0
        do {
            when (next()) {
                '"' -> skipString()
                '{', '[' -> {
                    depth++
                    pos++
                }
                '}', ']' -> {
                    depth--
                    pos++
                }
                else -> pos++
            }
        } while (depth > 0)
    }

    /** From a string's opening quote to after its closing one. */
    private fun skipString() {
        var end = pos
        do {
            end = text.indexOf('"', end + 1)
            if (end < 0) throw UnexpectedTextException()
        } while (isEscaped(end))
        pos = end + 1
    }

    /** Whether an odd number of backslashes comes before [index]. */
    private fun isEscaped(index: Int): Boolean {
        var start = index
        while (text[start - 1] == '\\') start--
        return (index - start) % 2 == 1
    }
}
