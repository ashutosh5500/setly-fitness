package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.setly.fitness.R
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

    val catalogue = browseCategories && category.isEmpty()
    val categoryDetail = browseCategories && category.isNotEmpty()
    val singleExercise = if (categoryDetail) matches.singleOrNull()?.takeUnless { it.archived } else null
    val horizontalPadding = if (catalogue || categoryDetail) 22.dp else 16.dp
    Column(Modifier.fillMaxSize()) {
        if (catalogue || categoryDetail) {
            Text(if (categoryDetail) category else stringResource(R.string.today_exercise_catalogue),
                modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp),
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(
            value = search,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 12.dp),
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
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp), contentAlignment = Alignment.Center
            ) {
                Text(
                    if (query.isEmpty()) "No exercises yet" else "No exercises match your search",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = horizontalPadding, end = horizontalPadding, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (browsingCategories) {
                    item(key = "catalogue-intro") { CatalogueOverview() }
                    items(categories.entries.toList(), key = { it.key }) { (name, count) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                LibraryRow(name, pluralStringResource(R.plurals.today_exercises, count, count)) {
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
                    if (categoryDetail && query.isEmpty()) item(key = "category-overview") {
                        CatalogueOverview(
                            label = stringResource(R.string.category_selection),
                            title = singleExercise?.name ?: pluralStringResource(R.plurals.today_exercises, matches.size, matches.size),
                            detail = singleExercise?.type?.title ?: stringResource(R.string.category_select_exercise)
                        )
                    }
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
        if (singleExercise != null) {
            Button(onClick = { onExerciseSelected(singleExercise) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = 8.dp)
                    .heightIn(min = 56.dp),
                shape = MaterialTheme.shapes.large) {
                Text(stringResource(R.string.category_log_exercise), Modifier.weight(1f))
                Text("→")
            }
        }
    }
}

@Composable
private fun CatalogueOverview(
    label: String = stringResource(R.string.catalogue_label),
    title: String = stringResource(R.string.catalogue_training),
    detail: String = stringResource(R.string.catalogue_browse)
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(title,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(detail, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun LibraryRow(title: String, detail: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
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
