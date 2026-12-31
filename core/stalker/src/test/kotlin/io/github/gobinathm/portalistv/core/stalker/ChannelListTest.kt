package io.github.gobinathm.portalistv.core.stalker

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Test

class ChannelListTest {
    @Test
    fun `keeps only the fields a channel is made of`() {
        val entry = entries(slimChannelList(LIST)).first()

        assertThat(entry.keys).containsExactly(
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
        assertThat(entry.string("name")).isEqualTo("News \"One\" {HD}, \\")
    }

    @Test
    fun `reads the same channels as the whole list`() {
        val channels = channels(slimChannelList(LIST))

        assertThat(channels).hasSize(4)
        assertThat(channels).isEqualTo(channels(LIST))
        assertThat(channels.first()?.archiveHours).isEqualTo(48)
    }

    @Test
    fun `reads the same channels from lists of another shape`() {
        val entry = """{"x":[1,{"y":"]"}],"id":"1","cmd":"a","z":null}"""
        val others = listOf(
            """{"js":[$entry]}""",
            """{"js":{"data":{"0":$entry,"1":$entry}}}""",
            """{"js":{"data":[$entry,false,{},[]]}}""",
        )

        others.forEach { list ->
            assertThat(channels(list)).contains(Channel("1", "1", null, "a", null, null, censored = false))
            assertThat(channels(slimChannelList(list))).isEqualTo(channels(list))
        }
    }

    @Test
    fun `leaves what it can't follow as it was`() {
        val broken = listOf(
            "Not JSON",
            "",
            """{"js":{"data":[{"id":"1""",
            """{"js":{"data":[{"id" "1"}]}}""",
            "{{{{id:1}}}}",
        )

        assertThat(broken.map(::slimChannelList)).isEqualTo(broken)
    }

    private fun entries(list: String): List<JsonObject> {
        val js: JsonElement? = Json.parseToJsonElement(list).jsonObject["js"]
        return ((js as? JsonObject)?.get("data") ?: js).objects()
    }

    private fun channels(list: String) = entries(list).map { parseChannel(it, null) }

    private companion object {
        /** Numbers, texts, nulls and missing fields, as portals mix them. */
        val LIST = """
            {"js":{"total_items":4,"data":[
              {"xmltv_id":"x","id":"1","name":"News \"One\" {HD}, \\","number":"7","cmd":"ffrt http:\/\/a\/1",
               "logo" : "https://logos.invalid/1.png","tv_genre_id":"3","censored":0,"enable_tv_archive":1,
               "tv_archive_duration":"48","cmds":[{"id":"9","url":"http://a/{1}]"}],"path":"c:\\" },
              {"id":2,"name":null,"number":8,"cmd":"ffrt http://a/2","logo":"","censored":"1","status":true},
              { "status" : false , "id":"3","cmd":"ffrt http://a/3" , "empty":{},"none":[] },
              {"cmd":"\u0053un","id":"4"}
            ]}}
        """.trimIndent()
    }
}
