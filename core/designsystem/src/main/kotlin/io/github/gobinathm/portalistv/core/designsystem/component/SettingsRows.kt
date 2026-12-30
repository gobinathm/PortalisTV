package io.github.gobinathm.portalistv.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        modifier = modifier.padding(top = Spacing.l, bottom = Spacing.s),
    )
}

/** A setting that shows its current value, and [hint] under it, and opens an editor when clicked. */
@Composable
fun ValueRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    hint: String? = null,
) {
    ListItem(
        selected = false,
        onClick = onClick,
        modifier = modifier.tapToClick(onClick),
        headlineContent = { Text(label) },
        supportingContent = {
            if (error != null) {
                Text(error, color = MaterialTheme.colorScheme.error)
            } else {
                Column {
                    Text(value, maxLines = 1)
                    hint?.let { Text(it) }
                }
            }
        },
    )
}

/** A setting toggled with OK. */
@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    val toggle = { onCheckedChange(!checked) }
    ListItem(
        selected = false,
        onClick = toggle,
        modifier = modifier.tapToClick(toggle),
        headlineContent = { Text(label) },
        supportingContent = hint?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    )
}

/** A one-shot action, such as generating a new identifier. */
@Composable
fun ActionRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, hint: String? = null) {
    ListItem(
        selected = false,
        onClick = onClick,
        modifier = modifier.tapToClick(onClick),
        headlineContent = { Text(label, color = MaterialTheme.colorScheme.primary) },
        supportingContent = hint?.let { { Text(it) } },
    )
}
