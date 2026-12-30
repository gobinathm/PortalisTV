package io.github.gobinathm.portalistv.core.database.dao

/** Rows of one viewer on one portal; for queries with `viewerId` and `profileId` parameters. */
internal const val OWNED = "viewer_id = :viewerId AND profile_id = :profileId"
