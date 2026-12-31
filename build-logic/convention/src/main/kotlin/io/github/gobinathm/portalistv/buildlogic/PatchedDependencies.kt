package io.github.gobinathm.portalistv.buildlogic

import org.gradle.api.Project

/**
 * Uses the versions in the catalog's "patched" bundle wherever a module's build tools or tests ask for
 * an older one. It adds nothing that wasn't there.
 */
internal fun Project.configurePatchedDependencies() {
    val patched = libs.findBundle("patched").get().get().map { "${it.module}:${it.version}" }
    configurations.configureEach { resolutionStrategy.force(patched) }
}
