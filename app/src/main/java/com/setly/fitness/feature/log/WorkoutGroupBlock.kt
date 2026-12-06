package com.setly.fitness.feature.log

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.setly.fitness.R
import com.setly.fitness.domain.WorkoutGroup
import com.setly.fitness.ui.theme.ScreenEdgePadding

/** Padding used by exercise cards that sit inside a [WorkoutGroupBlock]. */
internal val GroupedCardPadding: Dp = 8.dp

/**
 * Exercises the user grouped (for example a superset) are drawn as one block: a tinted, outlined
 * container in the group's colour with a header (colour dot, name, exercise count, edit icon),
 * and the member exercise cards inside it. Ungrouped exercises stay plain cards outside any block.
 */
@Composable
internal fun WorkoutGroupBlock(
    group: WorkoutGroup,
    exerciseCount: Int,
    enabled: Boolean,
    onEdit: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val accent = group.colourArgb?.let(::Color) ?: MaterialTheme.colorScheme.primary
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(2.dp, accent.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenEdgePadding - GroupedCardPadding, vertical = 6.dp)
    ) {
        Column(Modifier.padding(bottom = GroupedCardPadding), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = enabled, onClick = onEdit)
                    .padding(start = 16.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(12.dp).background(accent, CircleShape))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(group.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(pluralStringResource(R.plurals.today_exercises, exerciseCount, exerciseCount),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.workout_group_edit),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            content()
        }
    }
}
