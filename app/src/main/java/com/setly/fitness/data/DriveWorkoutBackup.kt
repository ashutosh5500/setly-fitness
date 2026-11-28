package com.setly.fitness.data

import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.time.Instant

private const val FILES = "https://www.googleapis.com/drive/v3/files"
private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
private const val BACKUP_NAME = "setly-workout-backup.json"
internal const val DRIVE_BACKUP_SCOPE = "https://www.googleapis.com/auth/drive.appdata"

internal data class DriveBackupVersion(val id: String, val modifiedTime: Instant?, val bytes: Long?)

internal class DriveHttpException(val status: Int) : IOException("Drive request failed with status $status")

internal class DriveWorkoutBackup(
    private val token: String,
    private val openConnection: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection }
) {
    suspend fun upload(backup: WorkoutBackup, rollingFileId: String? = null): String {
        val payload = ByteArrayOutputStream()
        backup.export { payload }
        if (rollingFileId != null) {
            val file = Uri.encode(rollingFileId)
            request("$FILES/$file?fields=id,name") { connection ->
                connection.requireSuccess()
                val metadata = connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
                check(metadata.optString("name") == BACKUP_NAME)
            }
            request("$UPLOAD/$file?uploadType=media&fields=id") { connection ->
                connection.requestMethod = "PATCH"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(payload.size())
                connection.outputStream.use { payload.writeTo(it) }
                connection.requireSuccess()
            }
            return rollingFileId
        }
        val boundary = UUID.randomUUID().toString()
        val metadata = JSONObject().put("name", BACKUP_NAME).put("parents", org.json.JSONArray().put("appDataFolder"))
        val header = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n" +
            "--$boundary\r\nContent-Type: application/json\r\n\r\n"
        val prefix = header.toByteArray(Charsets.UTF_8)
        val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        return request("$UPLOAD?uploadType=multipart&fields=id") { connection ->
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            connection.setFixedLengthStreamingMode(prefix.size + payload.size() + suffix.size)
            connection.outputStream.use {
                it.write(prefix)
                payload.writeTo(it)
                it.write(suffix)
            }
            connection.requireSuccess()
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()).getString("id") }
        }
    }

    fun listVersions(): List<DriveBackupVersion> {
        val query = "name = '$BACKUP_NAME' and trashed = false"
        val listUrl = "$FILES?spaces=appDataFolder&orderBy=modifiedTime%20desc&pageSize=100" +
            "&fields=nextPageToken,files(id,modifiedTime,size)&q=${Uri.encode(query)}"
        val versions = linkedMapOf<String, DriveBackupVersion>()
        val visited = mutableSetOf<String>()
        var pageToken: String? = null
        do {
            val page = request(listUrl + (pageToken?.let { "&pageToken=${Uri.encode(it)}" }.orEmpty())) { connection ->
                connection.requireSuccess()
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            }
            val files = page.getJSONArray("files")
            for (index in 0 until files.length()) {
                val file = files.getJSONObject(index)
                val id = file.getString("id")
                if (id.isBlank()) continue
                val modified = runCatching { Instant.parse(file.getString("modifiedTime")) }.getOrNull()
                versions.putIfAbsent(id, DriveBackupVersion(id, modified, file.optString("size").toLongOrNull()))
            }
            pageToken = page.optString("nextPageToken").takeIf { it.isNotBlank() }
            check(pageToken == null || visited.add(pageToken)) { "Google Drive returned a repeated backup page." }
        } while (pageToken != null)
        return versions.values.toList()
    }

    suspend fun download(fileId: String, backup: WorkoutBackup): PreparedWorkoutBackup {
        return backup.inspect {
            val connection = connect("$FILES/${Uri.encode(fileId)}?alt=media")
            try {
                connection.requireSuccess()
                object : java.io.FilterInputStream(connection.inputStream) {
                    override fun close() {
                        try { super.close() } finally { connection.disconnect() }
                    }
                }
            } catch (failure: Exception) {
                connection.disconnect()
                throw failure
            }
        }
    }

    private fun connect(url: String): HttpURLConnection = openConnection(url).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = false
        setRequestProperty("Authorization", "Bearer $token")
    }

    private inline fun <T> request(url: String, block: (HttpURLConnection) -> T): T {
        val connection = connect(url)
        try { return block(connection) } finally { connection.disconnect() }
    }

    private fun HttpURLConnection.requireSuccess() {
        val status = responseCode
        if (status !in 200..299) throw DriveHttpException(status)
    }
}
