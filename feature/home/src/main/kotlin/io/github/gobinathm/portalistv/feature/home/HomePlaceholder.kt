package io.github.gobinathm.portalistv.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.gobinathm.portalistv.core.designsystem.component.Placeholder
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing

private const val ROWS = 2
private const val CARDS = 4
private val TitleSize = DpSize(160.dp, 20.dp)

/** Two rows of empty cards while connecting; the header says what is going on. */
@Composable
internal fun HomePlaceholder() {
    Column(
        Modifier.padding(horizontal = Spacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        repeat(ROWS) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
                Placeholder(Modifier.size(TitleSize))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
                    repeat(CARDS) { Placeholder(Modifier.size(CardSize)) }
                }
            }
        }
    }
}
