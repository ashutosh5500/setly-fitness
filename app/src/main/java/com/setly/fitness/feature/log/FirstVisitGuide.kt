package com.setly.fitness.feature.log

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun FirstVisitGuide(
    visible: Boolean,
    heading: String,
    message: String,
    busy: Boolean,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.medium
        ) {
            Column(Modifier.padding(start = 12.dp, top = 10.dp, end = 12.dp)) {
                Text(heading, style = MaterialTheme.typography.titleSmall)
                Text(message, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onDismiss, enabled = !busy) { Text("Got it") }
            }
        }
    }
}
