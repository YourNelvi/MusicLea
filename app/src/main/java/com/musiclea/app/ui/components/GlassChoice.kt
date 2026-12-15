package com.musiclea.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * One choice between a few values, as the glass chip the home screen uses.
 *
 * The chip is the app's own control, not a Material one: the queue, the home screen and the
 * settings all offer choices, and they have to look like the same instrument wherever they
 * appear. The selected one lights its border, so the choice is visible at a glance and not
 * only to a screen reader.
 *
 * @param label the name of the choice, as it reads.
 * @param selected whether this is the choice in force.
 * @param onClick what happens when the choice is picked.
 */
@Composable
fun GlassChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassContainer(
        modifier = modifier.selectable(
            selected = selected,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        shape = GlassLabelShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
        selected = selected,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}
