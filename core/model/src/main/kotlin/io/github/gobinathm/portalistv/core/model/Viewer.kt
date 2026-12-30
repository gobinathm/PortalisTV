package io.github.gobinathm.portalistv.core.model

/**
 * A person who uses the app. Everyone shares the portal ([Profile]); each viewer has their own
 * history, My list and favorites.
 */
data class Viewer(
    /** Local row id; 0 until saved. */
    val id: Long = 0,
    /** Stable across devices, for backups. */
    val uuid: String,
    val name: String,
    val avatar: ViewerAvatar = ViewerAvatar.FOX,
    /** Never sees adult content, and leaving this viewer needs the parental PIN when one is set. */
    val kids: Boolean = false,
    val createdAtMillis: Long,
)

/** The pictures to choose from. Stored by name, so entries may be added but not renamed. */
enum class ViewerAvatar { FOX, PANDA, LION, OWL, UNICORN, DINOSAUR, OCTOPUS, ROBOT, ROCKET, FOOTBALL, GUITAR, STAR }
