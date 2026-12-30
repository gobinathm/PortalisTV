package io.github.gobinathm.portalistv.player.vlc

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.URI

class RecordingTest {
    private val base = URI("http://streams.example.invalid/101/index.m3u8?token=t")
    private val text = """
        #EXTM3U
        #EXT-X-TARGETDURATION:8
        #EXT-X-MEDIA-SEQUENCE:40
        #EXTINF:6.5,
        a/1.ts?token=t
        #EXT-X-DISCONTINUITY
        #EXT-X-KEY:METHOD=AES-128,URI="key.bin"
        #EXTINF:5,
        a/2.ts
        #EXTINF:8,
        http://other.example.invalid/3.ts
        #EXT-X-ENDLIST
    """.trimIndent()

    @Test
    fun `cuts the list at the segment nearest to a position`() {
        val (startMs, list) = checkNotNull(Recording.parse(base, text)).from(8_000)

        assertThat(startMs).isEqualTo(6_500)
        assertThat(list.trim().lines()).containsExactly(
            "#EXTM3U",
            "#EXT-X-TARGETDURATION:8",
            "#EXT-X-MEDIA-SEQUENCE:41",
            "#EXT-X-DISCONTINUITY",
            "#EXT-X-KEY:METHOD=AES-128,URI=\"http://streams.example.invalid/101/key.bin\"",
            "#EXTINF:5,",
            "http://streams.example.invalid/101/a/2.ts",
            "#EXTINF:8,",
            "http://other.example.invalid/3.ts",
            "#EXT-X-ENDLIST",
        ).inOrder()
    }

    @Test
    fun `stays within the recording`() {
        val recording = checkNotNull(Recording.parse(base, text))
        assertThat(recording.from(0).first).isEqualTo(0)
        assertThat(recording.from(999_000).first).isEqualTo(11_500)
    }

    @Test
    fun `keeps the key set by a segment that was cut`() {
        val (_, list) = checkNotNull(Recording.parse(base, text)).from(11_500)
        assertThat(list).contains("key.bin")
        assertThat(list).doesNotContain("2.ts")
    }

    @Test
    fun `leaves recordings without breaks, and unfinished ones, to libVLC`() {
        assertThat(Recording.parse(base, text.replace("#EXT-X-DISCONTINUITY\n", ""))).isNull()
        assertThat(Recording.parse(base, text.replace("#EXT-X-ENDLIST", ""))).isNull()
    }

    @Test
    fun `refuses a list that points at local files`() {
        assertThrows(IllegalArgumentException::class.java) {
            Recording.parse(base, text.replace("a/2.ts", "file:///data/secret"))
        }
    }

    @Test
    fun `picks the best variant of a master playlist`() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=9000,BANDWIDTH=1000
            low.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=5000,RESOLUTION=1920x1080
            high.m3u8
        """.trimIndent()
        assertThat(Recording.variantOf(master)).isEqualTo("high.m3u8")
        assertThat(Recording.variantOf(text)).isNull()
    }
}
