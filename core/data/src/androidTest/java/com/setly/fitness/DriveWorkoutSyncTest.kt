package com.setly.fitness

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.DriveSyncChoice
import com.setly.fitness.data.DriveSyncProgress
import com.setly.fitness.data.DriveSyncResult
import com.setly.fitness.data.DriveSyncStage
import com.setly.fitness.data.DriveSyncState
import com.setly.fitness.data.DriveWorkoutBackup
import com.setly.fitness.data.DriveWorkoutSync
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutBackup
import com.setly.fitness.data.WorkoutDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

class DriveWorkoutSyncTest {
    @Test fun syncsTwoDatabasesAndPreservesBothCopiesOnConflict() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbA = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        val dbB = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val a = LocalWorkoutRepository(dbA.workoutDao())
            val b = LocalWorkoutRepository(dbB.workoutDao())
            a.initialize()
            b.initialize()
            val files = FakeDrive()
            val syncA = DriveWorkoutSync(DriveWorkoutBackup("test", files::open), WorkoutBackup(dbA))
            val syncB = DriveWorkoutSync(DriveWorkoutBackup("test", files::open), WorkoutBackup(dbB))
            val disconnected = DriveSyncState(null, null, null)
            val upload = mutableListOf<DriveSyncProgress>()
            var stateA =
                (syncA.sync(disconnected, onProgress = upload::add) as DriveSyncResult.Synced).state
            assertTrue(upload.any { it.stage == DriveSyncStage.Uploading && it.percent > 30 })
            assertTrue(upload.zipWithNext().all { (first, next) -> next.percent >= first.percent })
            var stateB = (syncB.sync(disconnected) as DriveSyncResult.Synced).state
            assertEquals(stateA.revision, stateB.revision)

            val day = LocalDate.of(2026, 11, 29)
            a.saveWorkoutComment(day, "From A")
            stateA = (syncA.sync(stateA) as DriveSyncResult.Synced).state
            val download = mutableListOf<DriveSyncProgress>()
            stateB =
                (syncB.sync(stateB, onProgress = download::add) as DriveSyncResult.Synced).state
            assertEquals(
                listOf(35),
                download.filter { it.stage == DriveSyncStage.Downloading }.map { it.percent })
            assertTrue(download.any { it.stage == DriveSyncStage.Applying })
            assertEquals("From A", b.workoutComment(day).first())

            b.saveWorkoutComment(day, "B edited offline")
            a.saveWorkoutComment(day, "A also edited")
            stateA = (syncA.sync(stateA) as DriveSyncResult.Synced).state
            val conflictProgress = mutableListOf<DriveSyncProgress>()
            val conflict =
                syncB.sync(stateB, onProgress = conflictProgress::add) as DriveSyncResult.Conflict
            assertTrue(conflictProgress.all { it.percent < 100 })
            assertEquals("B edited offline", b.workoutComment(day).first())
            assertEquals("A also edited", a.workoutComment(day).first())
            assertTrue(files.backups.isEmpty())

            files.reportDownloadSize = true
            val resolution = mutableListOf<DriveSyncProgress>()
            stateB = (syncB.sync(
                stateB,
                DriveSyncChoice.UseNewestDrive,
                conflict,
                resolution::add
            ) as DriveSyncResult.Synced).state
            assertTrue(resolution.any { it.stage == DriveSyncStage.Downloading && it.percent > 40 })
            assertTrue(
                resolution.zipWithNext().all { (first, next) -> next.percent >= first.percent })
            assertEquals("A also edited", b.workoutComment(day).first())
            assertTrue(files.backups.any { "B edited offline" in it })
            assertTrue(files.backups.any { "A also edited" in it })

            b.saveWorkoutComment(day, "")
            stateB = (syncB.sync(stateB) as DriveSyncResult.Synced).state
            stateA = (syncA.sync(stateA) as DriveSyncResult.Synced).state
            assertEquals("", a.workoutComment(day).first())
            assertEquals(stateB.revision, stateA.revision)
        } finally {
            dbA.close()
            dbB.close()
        }
    }

    private class FakeDrive {
        private data class File(val id: String, val description: String, val payload: String)
        private val revisions = mutableListOf<File>()
        val backups = mutableListOf<String>()
        var reportDownloadSize = false

        fun open(address: String): HttpURLConnection = object : HttpURLConnection(URL(address)) {
            private val sent = ByteArrayOutputStream()
            private var response = ""
            private var handled = false

            override fun connect() = Unit
            override fun disconnect() = Unit
            override fun usingProxy() = false
            override fun getOutputStream() = sent
            override fun getResponseCode(): Int {
                if (handled) return 200
                handled = true
                val path = url.path
                response = when {
                    "uploadType=multipart" in url.query.orEmpty() -> {
                        val multipart = sent.toString("UTF-8")
                        val metadata = JSONObject(multipart.substringAfter("\r\n\r\n").substringBefore("\r\n--"))
                        val data = multipart.substringAfter("Content-Type: application/json\r\n\r\n")
                            .substringBeforeLast("\r\n--")
                        val id = "snapshot-${revisions.size}-${backups.size}"
                        if (metadata.getString("name") == "setly-sync-snapshot.json") {
                            revisions.add(File(id, metadata.getString("description"), data))
                        } else backups.add(data)
                        JSONObject().put("id", id).toString()
                    }
                    path.endsWith("/copy") -> {
                        backups.add(revisions.single { it.id == path.substringBeforeLast("/").substringAfterLast("/") }.payload)
                        "{}"
                    }
                    "alt=media" in url.query.orEmpty() -> revisions.single { it.id == path.substringAfterLast("/") }.payload
                    "spaces=appDataFolder" in url.query.orEmpty() -> JSONObject().put("files", JSONArray(revisions.map {
                        JSONObject().put("id", it.id).put("description", it.description)
                    })).toString()
                    else -> """{"name":"setly-sync-snapshot.json"}"""
                }
                return 200
            }
            override fun getHeaderField(name: String): String? =
                if (reportDownloadSize && name == "Content-Length") response.toByteArray().size.toString() else null

            override fun getInputStream() = response.byteInputStream()
        }
    }
}
