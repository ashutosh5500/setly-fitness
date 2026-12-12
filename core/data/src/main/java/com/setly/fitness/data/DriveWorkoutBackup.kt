package com.setly.fitness.data

import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

private const val FILES = "https://www.googleapis.com/drive/v3/files"
private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
private const val BACKUP_NAME = "setly-workout-backup.json"
private const val SYNC_NAME = "setly-sync-snapshot.json"
private const val DAILY_SERIES = "daily-series"
private const val BACKUP_DAY = "backup-day"
private const val DAILY_BACKUPS_TO_KEEP = 5
const val DRIVE_BACKUP_SCOPE = "https://www.googleapis.com/auth/drive.appdata"

data class DriveBackupVersion(
    val id: String, val modifiedTime: Instant?, val bytes: Long?,
    val dailySeries: String? = null, val backupDay: LocalDate? = null
)

internal class DriveHttpException(val status: Int) : IOException("Drive request failed with status $status")

class DriveWorkoutBackup(
    private val token: String,
    private val openConnection: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection }
) {
    suspend fun upload(backup: WorkoutBackup): String = upload(backup, properties = null)

    internal suspend fun rotateDaily(backup: WorkoutBackup, anchorId: String, day: LocalDate) {
        // A previous upload binds this schedule to the account that authorized it.
        request("$FILES/${Uri.encode(anchorId)}?fields=id,name,trashed") { connection ->
            connection.requireSuccess()
            val anchor = connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            check(anchor.optString("name") == BACKUP_NAME && !anchor.optBoolean("trashed"))
        }
        val previous = listVersions().filter {
            it.id != anchorId && it.dailySeries == anchorId && it.backupDay != null
        }.sortedWith(
            compareByDescending<DriveBackupVersion> { it.backupDay }.thenByDescending { it.modifiedTime }.thenBy { it.id }
        )
        val current = previous.firstOrNull { it.backupDay == day }?.id
            ?: upload(backup, JSONObject().put(DAILY_SERIES, anchorId).put(BACKUP_DAY, day.toString()))
        // Only prune after a successful upload or when a previous attempt saved this day's version.
        for (version in previous.filterNot { it.id == current }.drop(DAILY_BACKUPS_TO_KEEP - 1)) {
            deleteVersion(version.id)
        }
    }

    private suspend fun upload(backup: WorkoutBackup, properties: JSONObject?): String {
        val payload = ByteArrayOutputStream()
        backup.export { payload }
        val metadata = JSONObject().put("name", BACKUP_NAME)
        if (properties != null) metadata.put("appProperties", properties)
        return uploadPayload(payload.toByteArray(), metadata)
    }

    internal fun uploadSyncSnapshot(
        payload: ByteArray,
        description: String,
        onBytes: (Long, Long) -> Unit
    ): String =
        uploadPayload(
            payload,
            JSONObject().put("name", SYNC_NAME).put("description", description),
            onBytes
        )

    private fun uploadPayload(
        payload: ByteArray,
        metadata: JSONObject,
        onBytes: ((Long, Long) -> Unit)? = null
    ): String {
        val boundary = UUID.randomUUID().toString()
        metadata.put("parents", org.json.JSONArray().put("appDataFolder"))
        val header = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n" +
            "--$boundary\r\nContent-Type: application/json\r\n\r\n"
        val prefix = header.toByteArray(Charsets.UTF_8)
        val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        return request("$UPLOAD?uploadType=multipart&fields=id") { connection ->
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            connection.setFixedLengthStreamingMode(prefix.size + payload.size + suffix.size)
            connection.outputStream.use {
                it.write(prefix)
                if (onBytes == null) it.write(payload) else {
                    var written = 0
                    while (written < payload.size) {
                        val length = minOf(64 * 1024, payload.size - written)
                        it.write(payload, written, length)
                        written += length
                        onBytes(written.toLong(), payload.size.toLong())
                    }
                }
                it.write(suffix)
            }
            connection.requireSuccess()
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()).getString("id") }
        }
    }

    fun listVersions(): List<DriveBackupVersion> = listFiles(BACKUP_NAME, "appProperties").map { file ->
        val modified = runCatching { Instant.parse(file.getString("modifiedTime")) }.getOrNull()
        val properties = file.optJSONObject("appProperties")
        val series = properties?.optString(DAILY_SERIES)?.takeIf { it.isNotBlank() }
        val day = properties?.optString(BACKUP_DAY)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        DriveBackupVersion(file.getString("id"), modified, file.optString("size").toLongOrNull(), series, day)
    }

    internal fun listSyncSnapshots(): List<DriveSyncRevision> =
        listFiles(SYNC_NAME, "description").map(DriveSyncRevision::fromFile)

    internal fun verifySyncAccount(anchorId: String) {
        request("$FILES/${Uri.encode(anchorId)}?fields=id,name,trashed") { connection ->
            connection.requireSuccess()
            val file = connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            check(file.optString("name") == SYNC_NAME && !file.optBoolean("trashed"))
        }
    }

    private fun listFiles(name: String, extraFields: String): List<JSONObject> {
        val query = "name = '$name' and trashed = false"
        val listUrl = "$FILES?spaces=appDataFolder&orderBy=modifiedTime%20desc&pageSize=100" +
            "&fields=nextPageToken,incompleteSearch,files(id,modifiedTime,size,$extraFields)&q=${Uri.encode(query)}"
        val versions = linkedMapOf<String, JSONObject>()
        val visited = mutableSetOf<String>()
        var pageToken: String? = null
        do {
            val page = request(listUrl + (pageToken?.let { "&pageToken=${Uri.encode(it)}" }.orEmpty())) { connection ->
                connection.requireSuccess()
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            }
            check(!page.optBoolean("incompleteSearch")) { "Google Drive returned an incomplete backup list." }
            val files = page.getJSONArray("files")
            for (index in 0 until files.length()) {
                val file = files.getJSONObject(index)
                val id = file.getString("id")
                if (id.isNotBlank()) versions.putIfAbsent(id, file)
            }
            pageToken = page.optString("nextPageToken").takeIf { it.isNotBlank() }
            check(pageToken == null || visited.add(pageToken)) { "Google Drive returned a repeated backup page." }
        } while (pageToken != null)
        return versions.values.toList()
    }

    suspend fun download(
        fileId: String, backup: WorkoutBackup, expectedDigest: String? = null,
        onBytes: ((Long, Long) -> Unit)? = null
    ): PreparedWorkoutBackup {
        val digest = expectedDigest?.let { java.security.MessageDigest.getInstance("SHA-256") }
        val snapshot = backup.inspect {
            val connection = connect("$FILES/${Uri.encode(fileId)}?alt=media")
            try {
                connection.requireSuccess()
                val content = connection.inputStream
                val checked = if (digest != null) java.security.DigestInputStream(content, digest) else content
                val total = connection.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
                object : java.io.FilterInputStream(checked) {
                    private var received = 0L

                    override fun read(): Int = super.read().also { if (it >= 0) countBytes(1) }

                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                        super.read(buffer, offset, length).also { if (it > 0) countBytes(it) }

                    private fun countBytes(count: Int) {
                        if (onBytes == null || total <= 0) return
                        received += count
                        onBytes(received, total)
                    }

                    override fun close() {
                        try { super.close() } finally { connection.disconnect() }
                    }
                }
            } catch (failure: Exception) {
                connection.disconnect()
                throw failure
            }
        }
        require(digest == null || digest.digest().toHex() == expectedDigest) { "The Drive snapshot checksum does not match." }
        return snapshot
    }

    internal fun archiveSyncSnapshot(fileId: String) {
        request("$FILES/${Uri.encode(fileId)}/copy?fields=id") { connection ->
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            val metadata = JSONObject().put("name", BACKUP_NAME)
                .put("parents", org.json.JSONArray().put("appDataFolder"))
            connection.outputStream.use { it.write(metadata.toString().toByteArray(Charsets.UTF_8)) }
            connection.requireSuccess()
        }
    }

    fun saveCopy(fileId: String, open: () -> java.io.OutputStream) {
        request("$FILES/${Uri.encode(fileId)}?alt=media") { connection ->
            connection.requireSuccess()
            connection.inputStream.use { source ->
                open().use { destination -> source.copyTo(destination) }
            }
        }
    }

    fun deleteVersion(fileId: String) {
        request("$FILES/${Uri.encode(fileId)}") { connection ->
            connection.requestMethod = "DELETE"
            if (connection.responseCode != 404) connection.requireSuccess()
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
