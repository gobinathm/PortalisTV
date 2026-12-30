package io.github.gobinathm.portalistv.core.data.source

import io.github.gobinathm.portalistv.core.model.ContentSource
import io.github.gobinathm.portalistv.core.model.Profile
import io.github.gobinathm.portalistv.core.model.SourceException
import io.github.gobinathm.portalistv.core.network.HttpClients
import io.github.gobinathm.portalistv.core.stalker.ExchangeRecorder
import io.github.gobinathm.portalistv.core.stalker.StalkerClient
import javax.inject.Inject
import javax.inject.Singleton

/** Gives each profile its [ContentSource]. */
fun interface ContentSources {
    /** @throws SourceException with [SourceException.Reason.INVALID_ADDRESS] for an unusable portal URL. */
    fun forProfile(profile: Profile): ContentSource
}

/** Creates the [ContentSource] for a profile, and keeps one per profile so sessions are reused. */
@Singleton
class StalkerContentSources @Inject constructor(
    private val httpClients: HttpClients,
    private val portalConfig: PortalConfig,
    private val recorder: ExchangeRecorder,
    private val logos: BundledLogos,
) : ContentSources {
    private val sources = mutableMapOf<Long, Pair<Profile, ContentSource>>()

    @Synchronized
    override fun forProfile(profile: Profile): ContentSource {
        // An edited profile gets a fresh session with its new settings.
        sources[profile.id]?.let { (cached, source) -> if (cached == profile) return source }
        val http = httpClients.forProfile(portalConfig.proxy(profile))
        val config = portalConfig.stalkerConfig(profile)
        val client = mapErrors { StalkerClient(http, config, recorder = recorder) }
        val source = StalkerContentSource(client, config.identity.userAgent, logos)
        return source.also { sources[profile.id] = profile to it }
    }
}
