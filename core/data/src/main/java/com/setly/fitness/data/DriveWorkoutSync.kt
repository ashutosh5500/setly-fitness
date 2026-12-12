package com.setly.fitness.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

internal fun ByteArray.sha256(): String = MessageDigest.getInstance("SHA-256").digest(this).toHex()

internal data class DriveSyncRevision(
    val fileId: String, val digest: String, val parents: Set<String>, val modified: Instant?
) {
    val key: String = (digest + parents.sorted().joinToString(",")).toByteArray(Charsets.UTF_8).sha256()

    fun description(): String =
        JSONObject().put("digest", digest).put("parents", JSONArray(parents.sorted())).toString()

    companion object {
        private val hash = Regex("[0-9a-f]{64}")

        fun fromFile(file: JSONObject): DriveSyncRevision {
            val description = JSONObject(file.getString("description"))
            val digest = description.getString("digest")
            val parents = description.getJSONArray("parents")
            val parentKeys = (0 until parents.length()).map(parents::getString).toSet()
            require(hash.matches(digest) && parentKeys.all(hash::matches)) { "Invalid Drive sync revision." }
            return DriveSyncRevision(file.getString("id"), digest, parentKeys,
                runCatching { Instant.parse(file.getString("modifiedTime")) }.getOrNull())
        }
    }
}

data class DriveSyncState(val anchorId: String?, val revision: String?, val digest: String?)

enum class DriveSyncStage { Checking, Preparing, Uploading, Downloading, Applying, Finishing, Complete }

data class DriveSyncProgress(val stage: DriveSyncStage, val percent: Int)

enum class DriveSyncChoice { Automatic, KeepDevice, UseNewestDrive }

sealed interface DriveSyncResult {
    data class Synced(val state: DriveSyncState) : DriveSyncResult
    data class Conflict(val anchorId: String, val heads: Set<String>, val localDigest: String) : DriveSyncResult
    data object LocalChanged : DriveSyncResult
}

internal class DriveWorkoutSync(private val drive: DriveWorkoutBackup, private val backup: WorkoutBackup) {
    suspend fun sync(
        state: DriveSyncState, choice: DriveSyncChoice = DriveSyncChoice.Automatic,
        confirmedConflict: DriveSyncResult.Conflict? = null,
        onProgress: (DriveSyncProgress) -> Unit = {}
    ): DriveSyncResult {
        var last = DriveSyncProgress(DriveSyncStage.Checking, 0)
        fun report(stage: DriveSyncStage, percent: Int) {
            val next = DriveSyncProgress(stage, maxOf(last.percent, percent))
            if (next.stage != last.stage || next.percent - last.percent >= 5) {
                last = next
                onProgress(next)
            }
        }

        fun transfer(stage: DriveSyncStage, start: Int, end: Int): (Long, Long) -> Unit =
            { bytes, total ->
                if (total > 0) report(
                    stage,
                    start + ((end - start) * (bytes.toDouble() / total).coerceIn(0.0, 1.0)).toInt()
                )
            }
        onProgress(last)
        state.anchorId?.let(drive::verifySyncAccount)
        val revisions = drive.listSyncSnapshots().associateBy { it.key }
        if (revisions.isEmpty() && state.anchorId != null) {
            error("Drive sync history is temporarily unavailable.")
        }
        val referenced = revisions.values.flatMap { it.parents }.toSet()
        require(referenced.all { it in revisions }) { "Drive sync history is incomplete. Try again later." }
        val heads = revisions.filterKeys { it !in referenced }
        require(revisions.isEmpty() || heads.isNotEmpty()) { "Invalid Drive sync history." }

        report(DriveSyncStage.Preparing, 15)
        val local = backup.syncPayload()
        report(DriveSyncStage.Preparing, 30)
        val digest = local.sha256()
        val anchor = state.anchorId ?: heads.values.firstOrNull()?.fileId
        fun publish(bytes: ByteArray, contentDigest: String, parents: Set<String>): DriveSyncResult.Synced {
            val revision = DriveSyncRevision("", contentDigest, parents, null)
            val start = last.percent
            report(DriveSyncStage.Uploading, start)
            val file = drive.uploadSyncSnapshot(
                bytes,
                revision.description(),
                transfer(DriveSyncStage.Uploading, start, 90)
            )
            report(DriveSyncStage.Finishing, 95)
            return DriveSyncResult.Synced(DriveSyncState(anchor ?: file, revision.key, contentDigest))
        }

        if (heads.isEmpty()) return publish(local, digest, emptySet())

        val head = heads.values.singleOrNull()
        val existingAnchor = requireNotNull(anchor)
        val conflict = DriveSyncResult.Conflict(existingAnchor, heads.keys.toSet(), digest)
        if (choice != DriveSyncChoice.Automatic) {
            // The choices were made after seeing these particular local and remote revisions.
            if (confirmedConflict != conflict) return conflict
            report(DriveSyncStage.Preparing, 35)
            for (revision in heads.values) drive.archiveSyncSnapshot(revision.fileId)
            if (choice == DriveSyncChoice.KeepDevice) return publish(local, digest, heads.keys)
            val newest = heads.values.maxWith(compareBy<DriveSyncRevision> { it.modified }.thenBy { it.key })
            report(DriveSyncStage.Downloading, 40)
            val snapshot = drive.download(
                newest.fileId,
                backup,
                newest.digest,
                transfer(DriveSyncStage.Downloading, 40, 65)
            )
            report(DriveSyncStage.Applying, 65)
            drive.upload(backup)
            if (!backup.restoreForSync(snapshot, digest)) return DriveSyncResult.LocalChanged
            val restored = backup.syncPayload()
            report(DriveSyncStage.Preparing, 75)
            return publish(restored, restored.sha256(), heads.keys)
        }

        if (head == null) return conflict
        if (head.digest == digest) {
            return DriveSyncResult.Synced(DriveSyncState(existingAnchor, head.key, digest))
        }
        if (state.revision == head.key) return publish(local, digest, setOf(head.key))
        if (state.digest == digest && state.revision in revisions) {
            report(DriveSyncStage.Downloading, 35)
            val snapshot = drive.download(
                head.fileId,
                backup,
                head.digest,
                transfer(DriveSyncStage.Downloading, 35, 80)
            )
            report(DriveSyncStage.Applying, 85)
            if (!backup.restoreForSync(snapshot, digest)) return DriveSyncResult.LocalChanged
            return DriveSyncResult.Synced(DriveSyncState(existingAnchor, head.key, head.digest))
        }
        return conflict
    }
}
