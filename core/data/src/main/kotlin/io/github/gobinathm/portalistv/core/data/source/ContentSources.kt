package io.github.gobinathm.portalistv.core.data.source

import io.github.gobinathm.portalistv.core.data.ViewerSession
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
    /**
     * The portal's content for whoever is watching; a kids viewer gets it without adult content.
     *
     * @throws SourceException with [SourceException.Reason.INVALID_ADDRESS] for an unusable portal URL.
     */
    suspend fun forProfile(profile: Profile): ContentSource
}

/** Creates the [ContentSource] for a profile, and keeps one per profile so sessions are reused. */
@Singleton
class StalkerContentSources @Inject constructor(
    private val httpClients: HttpClients,
    private val portalConfig: PortalConfig,
    private val recorder: ExchangeRecorder,
    private val logos: BundledLogos,
    private val session: ViewerSession,
) : ContentSources {
    private class Entry(val profile: Profile, val source: ContentSource) {
        val kids: ContentSource = KidsContentSource(source)
    }

    private val sources = mutableMapOf<Long, Entry>()

    override suspend fun forProfile(profile: Profile): ContentSource {
        val kids = session.current()?.kids == true
        val entry = entryFor(profile)
        return if (kids) entry.kids else entry.source
    }

    @Synchronized
    private fun entryFor(profile: Profile): Entry {
        // An edited profile gets a fresh session with its new settings.
        sources[profile.id]?.let { if (it.profile == profile) return it }
        val http = httpClients.forProfile(portalConfig.proxy(profile))
        val config = portalConfig.stalkerConfig(profile)
        val client = mapErrors { StalkerClient(http, config, recorder = recorder) }
        val source = StalkerContentSource(client, config.identity.userAgent, logos)
        return Entry(profile, source).also { sources[profile.id] = it }
    }
}
