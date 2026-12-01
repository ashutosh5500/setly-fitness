package com.setly.fitness

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.DriveHttpException
import com.setly.fitness.data.DriveWorkoutBackup
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutBackup
import com.setly.fitness.data.WorkoutDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

class DriveWorkoutBackupTest {
    @Test fun rotatesOnlyScheduledBackupsFromTheAuthorizedSeries() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            LocalWorkoutRepository(database.workoutDao()).initialize()
            val source = WorkoutBackup(database)
            val today = LocalDate.of(2026, 1, 8)
            val attempts = mutableListOf<FakeConnection>()
            val versions = org.json.JSONArray()
            repeat(6) { index ->
                versions.put(org.json.JSONObject().put("id", "scheduled-$index").put(
                    "appProperties", org.json.JSONObject()
                        .put("daily-series", "bound-file").put("backup-day", today.minusDays(index + 1L).toString())
                ))
            }
            versions.put(org.json.JSONObject().put("id", "manual"))
            versions.put(org.json.JSONObject().put("id", "other-device").put(
                "appProperties", org.json.JSONObject().put("daily-series", "other-device-anchor")
                    .put("backup-day", today.minusDays(10).toString())
            ))
            val drive = DriveWorkoutBackup("test-token") { url ->
                val response = when {
                    "fields=id,name" in url -> """{"name":"setly-workout-backup.json"}"""
                    "spaces=appDataFolder" in url -> org.json.JSONObject().put("files", versions).toString()
                    "uploadType=multipart" in url -> """{"id":"newest"}"""
                    else -> ""
                }
                FakeConnection(url, 200, response).also(attempts::add)
            }
            val failedAttempts = mutableListOf<FakeConnection>()
            val failedUpload = DriveWorkoutBackup("test-token") { url ->
                val uploading = "uploadType=multipart" in url
                val body = when {
                    "fields=id,name" in url -> """{"name":"setly-workout-backup.json"}"""
                    else -> org.json.JSONObject().put("files", versions).toString()
                }
                FakeConnection(url, if (uploading) 503 else 200, body).also(failedAttempts::add)
            }
            val uploadFailure = runCatching { failedUpload.rotateDaily(source, "bound-file", today) }.exceptionOrNull()
            assertTrue(uploadFailure is DriveHttpException && uploadFailure.status == 503)
            assertEquals(listOf("GET", "GET", "POST"), failedAttempts.map { it.requestMethod })

            drive.rotateDaily(source, "bound-file", today)
            assertEquals(listOf("GET", "GET", "POST", "DELETE", "DELETE"), attempts.map { it.requestMethod })
            assertTrue(attempts[2].sent.toString("UTF-8").contains("daily-series"))
            assertEquals(listOf("/drive/v3/files/scheduled-4", "/drive/v3/files/scheduled-5"),
                attempts.takeLast(2).map { it.url.path })

            repeat(2) { versions.remove(versions.length() - 1) }
            versions.remove(5)
            versions.remove(4)
            versions.put(org.json.JSONObject().put("id", "newest").put(
                "appProperties", org.json.JSONObject().put("daily-series", "bound-file").put("backup-day", today.toString())
            ))
            attempts.clear()
            drive.rotateDaily(source, "bound-file", today)
            assertEquals(listOf("GET", "GET"), attempts.map { it.requestMethod })

            var requests = 0
            val unavailable = DriveWorkoutBackup("different-account") { url ->
                requests++
                FakeConnection(url, 404, "")
            }
            val failure = runCatching { unavailable.rotateDaily(source, "bound-file", today) }.exceptionOrNull()
            assertTrue(failure is DriveHttpException && failure.status == 404)
            assertEquals(1, requests)
        } finally {
            database.close()
        }
    }

    @Test fun roundTripsSnapshotThroughDriveListingAndRestorePreview() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val repository = LocalWorkoutRepository(database.workoutDao())
            repository.initialize()
            val date = LocalDate.of(2026, 1, 8)
            repository.saveWorkoutComment(date, "From the backup")
            val backup = WorkoutBackup(database)
            val create = FakeConnection("https://www.googleapis.com/upload/drive/v3/files", 200, """{"id":"saved"}""")
            assertEquals("saved", DriveWorkoutBackup("test-token") { create }.upload(backup))
            assertEquals("POST", create.requestMethod)
            val multipart = create.sent.toString("UTF-8")
            assertTrue(multipart.contains("appDataFolder"))
            val payload = multipart.substringAfter("Content-Type: application/json\r\n\r\n")
                .substringBeforeLast("\r\n--")

            repository.saveWorkoutComment(date, "Current device data")
            val listing = mutableListOf<String>()
            val cloud = DriveWorkoutBackup("test-token") { url ->
                listing.add(url)
                val response = when {
                    "alt=media" in url -> payload
                    "pageToken=second" in url -> """{"files":[{"id":"saved","modifiedTime":"2026-01-08T10:00:00Z","size":"123"}]}"""
                    else -> """{"files":[{"id":"newer","modifiedTime":"2026-01-09T10:00:00Z","size":"345"}],"nextPageToken":"second"}"""
                }
                FakeConnection(url, 200, response)
            }
            val versions = cloud.listVersions()
            assertEquals(listOf("newer", "saved"), versions.map { it.id })
            assertEquals(123L, versions.last().bytes)
            val preview = cloud.download(versions.last().id, backup)
            assertEquals("Current device data", repository.workoutComment(date).first())
            assertTrue(listing.last().endsWith("/saved?alt=media"))
            backup.restore(preview)
            assertEquals("From the backup", repository.workoutComment(date).first())
        } finally {
            database.close()
        }
    }

    @Test fun downloadsAndDeletesOnlyTheSelectedVersion() {
        val requests = mutableListOf<FakeConnection>()
        val cloud = DriveWorkoutBackup("test-token") { url ->
            val download = "alt=media" in url
            FakeConnection(url, if (download) 200 else 204, if (download) "backup contents" else "")
                .also(requests::add)
        }
        val destination = ByteArrayOutputStream()
        cloud.saveCopy("older", open = { destination })
        assertEquals("backup contents", destination.toString("UTF-8"))
        cloud.deleteVersion("older")
        assertEquals(listOf("GET", "DELETE"), requests.map { it.requestMethod })
        assertTrue(requests.all { it.url.path.endsWith("/older") })
        assertEquals("alt=media", requests.first().url.query)
        assertEquals(null, requests.last().url.query)
    }

    private class FakeConnection(url: String, private val status: Int, private val response: String) :
        HttpURLConnection(URL(url)) {
        val sent = ByteArrayOutputStream()
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun setRequestMethod(method: String) { this.method = method }
        override fun getOutputStream() = sent
        override fun getInputStream() = response.byteInputStream()
    }
}
