package com.setly.fitness

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.DriveHttpException
import com.setly.fitness.data.DriveWorkoutBackup
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutBackup
import com.setly.fitness.data.WorkoutDatabase
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

class DriveWorkoutBackupTest {
    @Test fun updatesOnlyThePreviouslyAuthorizedSnapshot() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            LocalWorkoutRepository(database.workoutDao()).initialize()
            val source = WorkoutBackup(database)
            val attempts = mutableListOf<FakeConnection>()
            val drive = DriveWorkoutBackup("test-token") { url ->
                FakeConnection(url, 200, """{"name":"setly-workout-backup.json"}""").also(attempts::add)
            }
            assertEquals("bound-file", drive.upload(source, "bound-file"))
            assertEquals(listOf("GET", "PATCH"), attempts.map { it.requestMethod })
            assertTrue(attempts.all { it.url.path.endsWith("/bound-file") })
            assertTrue(attempts.last().sent.toString("UTF-8").contains("setly-backup"))
            val platform = URL("https://www.googleapis.com").openConnection() as HttpURLConnection
            try { platform.requestMethod = "PATCH" } finally { platform.disconnect() }

            var requests = 0
            val unavailable = DriveWorkoutBackup("different-account") { url ->
                requests++
                FakeConnection(url, 404, "")
            }
            val failure = runCatching { unavailable.upload(source, "bound-file") }.exceptionOrNull()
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
