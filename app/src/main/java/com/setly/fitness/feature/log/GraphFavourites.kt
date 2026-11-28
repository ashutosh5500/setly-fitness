package com.setly.fitness.feature.log

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

internal data class GraphFavourite(
    val name: String, val metric: String, val period: String, val grouping: String,
    val from: String, val to: String, val reps: String, val axisZero: Boolean, val points: Boolean, val trend: Boolean
) {
    fun encode() = JSONObject().put("name", name).put("metric", metric).put("period", period).put("grouping", grouping)
        .put("from", from).put("to", to).put("reps", reps).put("axisZero", axisZero).put("points", points).put("trend", trend)

    companion object {
        fun decode(json: JSONObject) = GraphFavourite(json.getString("name"), json.getString("metric"),
            json.getString("period"), json.getString("grouping"), json.getString("from"), json.getString("to"),
            json.getString("reps"), json.getBoolean("axisZero"), json.getBoolean("points"), json.getBoolean("trend"))
    }
}

@Composable
internal fun GraphFavourites(exerciseId: String, current: GraphFavourite, valid: Boolean,
    onApply: (GraphFavourite) -> Unit) {
    val app = LocalContext.current.applicationContext
    val preferences = remember(app) { app.getSharedPreferences("exercise_graph_favourites", Context.MODE_PRIVATE) }
    var entries by remember(exerciseId) {
        mutableStateOf(runCatching {
            val json = JSONArray(preferences.getString(exerciseId, "[]"))
            (0 until json.length()).map { GraphFavourite.decode(json.getJSONObject(it)) }
        }.getOrDefault(emptyList()))
    }
    var dialog by rememberSaveable(exerciseId) { mutableStateOf<String?>(null) }
    fun update(updated: List<GraphFavourite>) {
        entries = updated
        val json = JSONArray()
        entries.forEach { json.put(it.encode()) }
        preferences.edit { putString(exerciseId, json.toString()) }
    }
    Row {
        TextButton(onClick = { dialog = "list" }) { Text("Graph favourites") }
        TextButton(enabled = valid && entries.size < 20, onClick = { dialog = "save" }) { Text("Save favourite") }
    }
    when (dialog) {
        "save" -> {
            var name by rememberSaveable { mutableStateOf("") }
            val trimmed = name.trim()
            val canSave = trimmed.isNotEmpty() && entries.none { it.name.equals(trimmed, ignoreCase = true) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Save graph favourite") },
                text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text("Name") }, singleLine = true) },
                confirmButton = { TextButton(enabled = canSave, onClick = {
                    update(entries + current.copy(name = trimmed))
                    dialog = null
                }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
            )
        }
        "list" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Graph favourites") },
            text = {
                if (entries.isEmpty()) Text("No saved graph favourites for this exercise.")
                else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(entries, key = { it.name }) { item ->
                        Row(Modifier.fillMaxWidth()) {
                            TextButton(onClick = {
                                onApply(item)
                                dialog = null
                            }, modifier = Modifier.weight(1f)) { Text(item.name) }
                            TextButton(onClick = { update(entries - item) }) { Text("Remove") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } }
        )
    }
}
