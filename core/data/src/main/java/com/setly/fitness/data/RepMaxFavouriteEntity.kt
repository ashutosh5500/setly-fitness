package com.setly.fitness.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.setly.fitness.domain.RepMaxFavourite
import org.json.JSONArray
import org.json.JSONTokener

@Entity(tableName = "rep_max_favourites")
data class RepMaxFavouriteEntity(
    @PrimaryKey val id: String,
    val name: String,
    val exerciseIdsJson: String,
    val repCountsJson: String,
    val isDefault: Boolean,
    val position: Int
) {
    fun toDomain() = RepMaxFavourite(
        id, name, readArray(exerciseIdsJson).map { it as? String ?: error("Invalid exercise ID") },
        readArray(repCountsJson).map { it as? Int ?: error("Invalid rep count") }, isDefault
    )

    companion object {
        fun from(favourite: RepMaxFavourite, position: Int = 0) = RepMaxFavouriteEntity(
            favourite.id, favourite.name, JSONArray(favourite.exerciseIds.distinct()).toString(),
            JSONArray(favourite.repCounts.distinct().sorted()).toString(), favourite.isDefault, position
        )
    }
}

private fun readArray(text: String): List<Any> {
    val parser = JSONTokener(text)
    val array = parser.nextValue() as? JSONArray ?: error("Invalid favourite list")
    check(parser.nextClean() == '\u0000') { "Invalid favourite list" }
    return List(array.length()) { array.get(it) }
}
