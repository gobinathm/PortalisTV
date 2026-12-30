package io.github.gobinathm.portalistv.feature.live

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.Programme
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DetailsHeight = 64.dp

/**
 * The category name, the focused programme's details, then the time labels above the timeline,
 * every half hour.
 */
@Composable
internal fun GuideHeader(state: LiveUiState, glide: Glide, timeFormat: DateFormat, focused: Programme?) {
    Column(Modifier.padding(horizontal = Spacing.screenHorizontal)) {
        val category = state.categories.firstOrNull { it.id == state.selectedCategoryId }
        Text(
            stringResource(R.string.guide_title, category?.label().orEmpty()),
            style = MaterialTheme.typography.headlineMedium,
        )
        ProgrammeDetails(focused, timeFormat, state.nowMillis)
        Row(Modifier.fillMaxWidth().padding(top = Spacing.s)) {
            Box(Modifier.width(ChannelColumnWidth))
            BoxWithConstraints(Modifier.weight(1f).height(24.dp).clipToBounds()) {
                val dpPerMs = maxWidth / GUIDE_SPAN_MS.toFloat()
                val pxPerMs = constraints.maxWidth / GUIDE_SPAN_MS.toFloat()
                Box(Modifier.glide(glide, pxPerMs).fillMaxSize()) {
                    val firstLabel = halfHourBefore(glide.target - LAYOUT_MARGIN_MS)
                    for (step in 0..2 * LAYOUT_MARGIN_MS / GUIDE_STEP_MS + GUIDE_SPAN_MS / GUIDE_STEP_MS) {
                        val time = firstLabel + step * GUIDE_STEP_MS
                        Text(
                            timeFormat.format(Date(time)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.offset(x = dpPerMs * (time - glide.target).toFloat()),
                        )
                    }
                }
            }
        }
    }
}

/** The focused programme's time, title and description. Its height is fixed, so the rows below don't move. */
@Composable
private fun ProgrammeDetails(programme: Programme?, timeFormat: DateFormat, nowMillis: Long) {
    Column(Modifier.fillMaxWidth().height(DetailsHeight).padding(top = Spacing.xs)) {
        if (programme == null) return@Column
        Text(
            stringResource(
                R.string.guide_programme_heading,
                startLabel(programme.startMillis, nowMillis, timeFormat),
                timeFormat.format(Date(programme.endMillis)),
                programme.title,
            ),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val hint = when {
            programme.catchupRef != null -> stringResource(R.string.guide_watch_again)
            programme.startMillis > nowMillis -> stringResource(R.string.guide_later)
            else -> null
        }
        listOfNotNull(hint, programme.description).joinToString("  ·  ").takeIf { it.isNotEmpty() }?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The time, with the day in front when it isn't today. */
private fun startLabel(millis: Long, nowMillis: Long, timeFormat: DateFormat): String {
    val time = timeFormat.format(Date(millis))
    if (DateUtils.isToday(millis) || millis > nowMillis) return time
    return SimpleDateFormat("EEE", Locale.getDefault()).format(Date(millis)) + " " + time
}
