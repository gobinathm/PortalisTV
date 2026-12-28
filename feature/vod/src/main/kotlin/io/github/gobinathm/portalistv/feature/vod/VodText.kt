package io.github.gobinathm.portalistv.feature.vod

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.component.PosterDetails
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.MY_LIST_CATEGORY
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.VodItem

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

@Composable
internal fun Muted(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

internal const val FACT_GAP = "  ·  "

/** Words in a title's facts, read once per screen rather than per title. */
internal class FactLabels(val series: String, val minutes: String)

@Composable
internal fun factLabels(): FactLabels {
    val series = stringResource(R.string.vod_series)
    val minutes = stringResource(R.string.vod_minutes)
    return remember(series, minutes) { FactLabels(series, minutes) }
}

/** What there is to say about a title in one line: series, year, rating, length and genres. */
internal fun VodItem.facts(labels: FactLabels): String = listOfNotNull(
    labels.series.takeIf { isSeries },
    year,
    rating?.let { "★ $it" },
    durationMinutes?.let { labels.minutes.format(it) },
    genres,
).joinToString(FACT_GAP)

/** What the title's poster says when it opens, or null when the portal says no more than the poster does. */
internal fun VodItem.posterDetails(labels: FactLabels, episode: String? = null): PosterDetails? {
    val more = description?.takeIf { it.isNotBlank() }
    if (listOfNotNull(more, genres, durationMinutes, rating).isEmpty()) return null
    val facts = listOfNotNull(episode, facts(labels).ifEmpty { null }).joinToString(FACT_GAP)
    return PosterDetails(title, facts, more)
}

/** Under a poster's title: the year, and that it's a series when it is, as lists mix them with movies. */
internal fun VodItem.posterSubtitle(series: String): String? =
    listOfNotNull(series.takeIf { isSeries }, year).joinToString(" · ").ifEmpty { null }

internal fun labelsWith(everything: String, myList: String): (VodCategory) -> String = { category ->
    when (category.id) {
        ALL_CATEGORIES -> everything
        MY_LIST_CATEGORY -> myList
        else -> category.title
    }
}

@Composable
internal fun VodCategory.label(): String = when (id) {
    ALL_CATEGORIES -> stringResource(R.string.vod_all)
    MY_LIST_CATEGORY -> stringResource(R.string.vod_my_list)
    else -> title
}

/** 65 000 ms reads "1:05", an hour or more "1:02:05". */
internal fun formatTime(ms: Long): String {
    val seconds = ms / MILLIS
    val hours = seconds / SECONDS_PER_HOUR
    val minutes = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val rest = seconds % SECONDS_PER_MINUTE
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, rest) else "%d:%02d".format(minutes, rest)
}

private const val MILLIS = 1000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3600L
