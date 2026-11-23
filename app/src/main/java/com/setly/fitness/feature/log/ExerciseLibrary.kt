package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.Exercise

@Composable
internal fun ExerciseLibrary(
    exercises: List<Exercise>,
    category: String,
    search: String,
    onSearchChange: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    browseCategories: Boolean = true,
    onEditCategory: ((String) -> Unit)? = null,
    onEditExercise: ((Exercise) -> Unit)? = null,
    onArchiveExercise: ((Exercise) -> Unit)? = null,
    onExerciseSelected: (Exercise) -> Unit
) {
    val categories = remember(exercises) {
        exercises.groupingBy { it.category }.eachCount().toSortedMap()
    }
    val query = search.trim()
    val browsingCategories = browseCategories && category.isEmpty() && query.isEmpty()
    val matches = remember(exercises, category, query) {
        exercises.filter { exercise ->
            (category.isEmpty() || exercise.category == category) &&
                (exercise.name.contains(query, ignoreCase = true) ||
                    exercise.category.contains(query, ignoreCase = true))
        }
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            singleLine = true,
            label = { Text("Search exercises") },
            shape = RoundedCornerShape(16.dp),
            trailingIcon = {
                if (search.isNotEmpty()) {
                    TextButton(onClick = { onSearchChange("") }) { Text("Clear") }
                }
            }
        )
        if (matches.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (query.isEmpty()) "No exercises yet" else "No exercises match your search",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (browsingCategories) {
                    items(categories.entries.toList(), key = { it.key }) { (name, count) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                LibraryRow(name, if (count == 1) "1 exercise" else "$count exercises") {
                                    onCategorySelected(name)
                                }
                            }
                            if (onEditCategory != null) {
                                TextButton(
                                    onClick = { onEditCategory(name) },
                                    modifier = Modifier.semantics { contentDescription = "Rename $name category" }
                                ) { Text("Rename") }
                            }
                        }
                    }
                } else {
                    items(matches, key = { it.id }) { exercise ->
                        val detail = if (category.isEmpty()) "${exercise.category} · ${exercise.type.title}" else exercise.type.title
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                LibraryRow(exercise.name, detail, enabled = !exercise.archived) { onExerciseSelected(exercise) }
                            }
                            if (onArchiveExercise != null || (!exercise.archived && onEditExercise != null)) {
                                LibraryExerciseMenu(exercise, onEditExercise, onArchiveExercise)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(title: String, detail: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}


@Composable
private fun LibraryExerciseMenu(
    exercise: Exercise,
    onEdit: ((Exercise) -> Unit)?,
    onArchive: ((Exercise) -> Unit)?
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.semantics { contentDescription = "Actions for ${exercise.name}" }
        ) {
            ReferenceActionIcon("⋮", MaterialTheme.colorScheme.onSurface)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            if (!exercise.archived && onEdit != null) {
                DropdownMenuItem(text = { Text("Edit exercise") }, onClick = {
                    expanded = false
                    onEdit(exercise)
                })
            }
            if (onArchive != null) {
                DropdownMenuItem(text = { Text(if (exercise.archived) "Restore exercise" else "Hide exercise") }, onClick = {
                    expanded = false
                    onArchive(exercise)
                })
            }
        }
    }
}
