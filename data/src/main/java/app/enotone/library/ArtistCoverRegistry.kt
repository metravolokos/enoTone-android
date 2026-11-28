package app.enotone.library

import app.enotone.network.RemoteArtistCoverFile
import app.enotone.playback.AtomicFileReplace
import java.io.File
import java.util.Base64

/** One registry row. Local only: hashed file names, no Room, no logging. */
data class ArtistCoverRecord(
    val registryKey: String,
    val artistName: String,
    val sourceFileName: String,
    val encodedPath: String,
    val sizeBytes: Long?,
    val etag: String?,
    val lastModified: String?,
)

data class ArtistCoverRegistryDiff(
    val added: Int,
    val changed: Int,
    val removed: Int,
    val unchanged: Int,
) {
    val totalChanges: Int get() = added + changed + removed
}

/**
 * File-based `ArtistCover` registry (ADR-0107, ADR-0092). One atomic text file
 * holds `sha256(normalized name) -> source file/version`. Rebuilt from each
 * successful listing; removed files disappear. Never stored in Room, and file
 * names are never written to logs.
 */
class ArtistCoverRegistry(private val directory: File) {
    private val registryFile = File(directory, REGISTRY_FILE)

    /** Current rows keyed by sha256(normalized name). Corrupt data never crashes the app. */
    fun read(): Map<String, ArtistCoverRecord> {
        if (!registryFile.isFile || registryFile.length() !in 1L..MAX_FILE_BYTES) return emptyMap()
        return try {
            val result = LinkedHashMap<String, ArtistCoverRecord>()
            for (line in registryFile.readLines(Charsets.UTF_8)) {
                if (line.isBlank()) continue
                val fields = line.split('\t')
                if (fields.size != FIELDS) continue
                val key = fields[0]
                if (!HEX.matches(key)) continue
                val record = ArtistCoverRecord(
                    registryKey = key,
                    artistName = decode(fields[1]) ?: continue,
                    sourceFileName = decode(fields[2]) ?: continue,
                    encodedPath = decode(fields[3]) ?: continue,
                    sizeBytes = fields[4].toLongOrNull(),
                    etag = decode(fields[5]),
                    lastModified = decode(fields[6]),
                )
                result.putIfAbsent(key, record)
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun find(rawName: String?): ArtistCoverRecord? {
        val rows = read()
        for (key in ArtistCoverNames.registryKeys(rawName)) {
            rows[key]?.let { return it }
        }
        return null
    }

    fun artistNames(): List<String> = read().values.map { it.artistName }

    fun artistCoverFiles(): List<String> = read().values.map { it.sourceFileName }

    /**
     * Replaces the registry with [files] in one atomic write. Versions are compared
     * by size/ETag/lastModified (same conservative rules as the audio snapshot):
     * any comparable difference marks the row changed, and a removed server file
     * disappears from the registry.
     */
    fun reconcile(files: List<RemoteArtistCoverFile>): ArtistCoverRegistryDiff {
        val previous = read()
        val next = LinkedHashMap<String, ArtistCoverRecord>()
        for (file in files) {
            val normalized = ArtistCoverNames.normalize(file.artistName) ?: continue
            val key = ArtistCoverNames.registryKey(normalized)
            next.putIfAbsent(
                key,
                ArtistCoverRecord(
                    registryKey = key,
                    artistName = file.artistName,
                    sourceFileName = file.fileName,
                    encodedPath = file.encodedPath,
                    sizeBytes = file.sizeBytes,
                    etag = file.etag,
                    lastModified = file.lastModified,
                ),
            )
        }
        var added = 0
        var changed = 0
        var unchanged = 0
        for ((key, record) in next) {
            val old = previous[key]
            when {
                old == null -> added++
                sameVersion(old, record) -> unchanged++
                else -> changed++
            }
        }
        val removed = previous.keys.count { it !in next }
        if (added != 0 || changed != 0 || removed != 0) {
            write(next.values)
        }
        return ArtistCoverRegistryDiff(added, changed, removed, unchanged)
    }

    /** Removes registry rows (the artwork repository itself owns image blobs). */
    fun clear() {
        registryFile.delete()
    }

    private fun sameVersion(old: ArtistCoverRecord, new: ArtistCoverRecord): Boolean {
        if (old.sourceFileName != new.sourceFileName) return false
        if (old.encodedPath != new.encodedPath) return false
        // Same conservative comparison as LibrarySnapshotPlanner.sameRemoteVersion.
        if (old.sizeBytes != null && new.sizeBytes != null &&
            old.sizeBytes != new.sizeBytes) return false
        if (old.lastModified != null && new.lastModified != null &&
            old.lastModified != new.lastModified) return false
        if (old.etag != null && new.etag != null) return old.etag == new.etag
        return old.sizeBytes != null && new.sizeBytes != null &&
            old.lastModified != null && new.lastModified != null &&
            old.sizeBytes == new.sizeBytes && old.lastModified == new.lastModified
    }

    private fun write(records: Collection<ArtistCoverRecord>) {
        if (!directory.exists() && !directory.mkdirs()) return
        val text = buildString {
            for (record in records) {
                append(record.registryKey)
                append('\t').append(encode(record.artistName))
                append('\t').append(encode(record.sourceFileName))
                append('\t').append(encode(record.encodedPath))
                append('\t').append(record.sizeBytes?.toString().orEmpty())
                append('\t').append(encode(record.etag))
                append('\t').append(encode(record.lastModified))
                append('\n')
            }
        }
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size !in 1..MAX_FILE_BYTES) return
        var temp: File? = null
        try {
            temp = File.createTempFile("registry-", ".tmp", directory)
            temp.outputStream().use { it.write(bytes) }
            AtomicFileReplace.replace(temp, registryFile)
        } catch (_: Exception) {
            // A failed registry write keeps the previous atomic file intact.
        } finally {
            temp?.let { if (it.exists()) it.delete() }
        }
    }

    private fun encode(value: String?): String =
        if (value == null) "" else Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun decode(value: String): String? {
        if (value.isEmpty()) return null
        return try {
            String(Base64.getDecoder().decode(value), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val REGISTRY_FILE = "registry-v1.tsv"
        const val FIELDS = 7
        const val MAX_FILE_BYTES = 8L * 1024 * 1024
        val HEX = Regex("[0-9a-f]{64}")
    }
}
