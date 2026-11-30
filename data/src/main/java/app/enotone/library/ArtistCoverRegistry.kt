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
    fun read(): Map<String, ArtistCoverRecord> = ArtistCoverRegistryCodec.read(registryFile)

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
            ArtistCoverRegistryCodec.write(registryFile, directory, next.values)
        }
        return ArtistCoverRegistryDiff(added, changed, removed, unchanged)
    }

    /** Removes registry rows (the artwork repository itself owns image blobs). */
    fun clear() {
        registryFile.delete()
    }

    private fun sameVersion(old: ArtistCoverRecord, new: ArtistCoverRecord): Boolean =
        sameIdentity(old, new) &&
            !comparableVersionDiffers(old, new) &&
            sameEtagOrStableSizeAndModified(old, new)

    private fun sameIdentity(old: ArtistCoverRecord, new: ArtistCoverRecord): Boolean =
        old.sourceFileName == new.sourceFileName && old.encodedPath == new.encodedPath

    // Same conservative comparison as LibrarySnapshotPlanner.sameRemoteVersion: any
    // comparable size/mtime change invalidates old metadata even with matching ETags.
    private fun comparableVersionDiffers(old: ArtistCoverRecord, new: ArtistCoverRecord): Boolean =
        (old.sizeBytes != null && new.sizeBytes != null && old.sizeBytes != new.sizeBytes) ||
            (old.lastModified != null && new.lastModified != null &&
                old.lastModified != new.lastModified)

    private fun sameEtagOrStableSizeAndModified(old: ArtistCoverRecord, new: ArtistCoverRecord): Boolean =
        if (old.etag != null && new.etag != null) {
            old.etag == new.etag
        } else {
            // With missing ETags we require BOTH stable size and modified time.
            old.sizeBytes != null && new.sizeBytes != null && old.sizeBytes == new.sizeBytes &&
                old.lastModified != null && new.lastModified != null &&
                old.lastModified == new.lastModified
        }

    private companion object {
        const val REGISTRY_FILE = "registry-v1.tsv"
    }
}

/**
 * Encoding for the `registry-v1.tsv` file: tab-separated rows, Base64 for free-text
 * fields, atomic replace on write; a corrupt line is skipped rather than crashing the
 * app. Kept out of [ArtistCoverRegistry] so the registry class stays small.
 */
private object ArtistCoverRegistryCodec {
    private const val FIELDS = 7
    private const val FIELD_KEY = 0
    private const val FIELD_ARTIST = 1
    private const val FIELD_SOURCE_FILE_NAME = 2
    private const val FIELD_ENCODED_PATH = 3
    private const val FIELD_SIZE_BYTES = 4
    private const val FIELD_ETAG = 5
    private const val FIELD_LAST_MODIFIED = 6
    private const val MAX_FILE_BYTES = 8L * 1024 * 1024
    private val HEX = Regex("[0-9a-f]{64}")

    fun read(registryFile: File): Map<String, ArtistCoverRecord> {
        if (!registryFile.isFile || registryFile.length() !in 1L..MAX_FILE_BYTES) return emptyMap()
        return try {
            val result = LinkedHashMap<String, ArtistCoverRecord>()
            for (line in registryFile.readLines(Charsets.UTF_8)) {
                parse(line)?.let { result.putIfAbsent(it.registryKey, it) }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /** One registry line as a record, or null if it is blank, malformed or not decodable. */
    private fun parse(line: String): ArtistCoverRecord? {
        val fields = line.split('\t')
        if (fields.size != FIELDS || !HEX.matches(fields[FIELD_KEY])) return null
        val artistName = decode(fields[FIELD_ARTIST])
        val sourceFileName = decode(fields[FIELD_SOURCE_FILE_NAME])
        val encodedPath = decode(fields[FIELD_ENCODED_PATH])
        return if (artistName != null && sourceFileName != null && encodedPath != null) {
            ArtistCoverRecord(
                registryKey = fields[FIELD_KEY],
                artistName = artistName,
                sourceFileName = sourceFileName,
                encodedPath = encodedPath,
                sizeBytes = fields[FIELD_SIZE_BYTES].toLongOrNull(),
                etag = decode(fields[FIELD_ETAG]),
                lastModified = decode(fields[FIELD_LAST_MODIFIED]),
            )
        } else {
            null
        }
    }

    fun write(registryFile: File, directory: File, records: Collection<ArtistCoverRecord>) {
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
}
