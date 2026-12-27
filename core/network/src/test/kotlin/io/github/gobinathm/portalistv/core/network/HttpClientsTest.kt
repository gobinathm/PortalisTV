package io.github.gobinathm.portalistv.core.network

import com.google.common.truth.Truth.assertThat
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Test
import java.net.InetSocketAddress

class HttpClientsTest {
    @Test
    fun `profiles without a proxy reuse the base client`() {
        val base = OkHttpClient()
        assertThat(HttpClients(base).forProfile(null)).isSameInstanceAs(base)
    }

    @Test
    fun `proxy clients keep shared resources and configure an unresolved address`() {
        val base = OkHttpClient()
        val client = HttpClients(base).forProfile(ProxyConfig("proxy.invalid", 8080))
        val address = client.proxy!!.address() as InetSocketAddress

        assertThat(address.isUnresolved).isTrue()
        assertThat(address.hostString).isEqualTo("proxy.invalid")
        assertThat(address.port).isEqualTo(8080)
        assertThat(client.connectionPool).isSameInstanceAs(base.connectionPool)
        assertThat(client.dispatcher).isSameInstanceAs(base.dispatcher)
        assertThat(client.proxyAuthenticator).isSameInstanceAs(okhttp3.Authenticator.NONE)
    }

    @Test
    fun `proxy credentials are retried once and never added to an origin request`() {
        val client = HttpClients().forProfile(ProxyConfig("proxy.invalid", 8080, "user", "secret"))
        val request = Request.Builder().url("https://example.invalid/").build()
        val challenge = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(407).message("Proxy Authentication Required").build()

        assertThat(request.header("Proxy-Authorization")).isNull()
        val retry = client.proxyAuthenticator.authenticate(null, challenge)
        assertThat(retry!!.header("Proxy-Authorization")).isEqualTo("Basic dXNlcjpzZWNyZXQ=")
        val repeated = challenge.newBuilder().request(retry).build()
        assertThat(client.proxyAuthenticator.authenticate(null, repeated)).isNull()
    }

    @Test
    fun `default client refuses secure to insecure redirects`() {
        assertThat(HttpClients.defaultClient().followSslRedirects).isFalse()
    }
}
