package app.enotone.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.VisibleForTesting
import app.enotone.library.ArtistCoverRecord
import app.enotone.library.ArtistCoverRegistry
import app.enotone.network.ArtistCoverFetchResult
import app.enotone.network.WebDavImageDownloader
import app.enotone.playback.AtomicFileReplace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/** Private directory of permanent performer portraits (ADR-0107). */
internal const val ARTIST_ARTWORK_DIRECTORY = "enotone-artist-artwork-v2"

/**
 * Permanent, content-addressed performer portraits from the WebDAV `ArtistCover`
 * folder. The master is a WebP with max side 512 px (never upscaled, quality 88);
 * 96/192/512 variants live only in bounded RAM. The file registry (ADR-0107) owns
 * the source/version identity, so a changed size/ETag/lastModified re-downloads
 * the master on the next view while network failures never become "no cover".
 */
@Suppress("TooManyFunctions") // Один когезивный владелец диска+RAM+сети обложек исполнителей (ADR-0107).
internal class ArtistArtworkRepository(
    context: Context,
    private val credentialsProvider: CredentialsProvider,
    private val registry: ArtistCoverRegistry = ArtistCoverRegistry(
        File(context.applicationContext.filesDir, ARTIST_ARTWORK_DIRECTORY),
    ),
    private val downloader: (StoredWebDavLogin, ArtistCoverRecord) -> ArtistCoverFetchResult =
        ::downloadFromWebDav,
) {
    private val directory = File(context.applicationContext.filesDir, ARTIST_ARTWORK_DIRECTORY)
    private val clearLock = Mutex()

    /**
     * First-frame lookup for Compose. RAM only: never touches disk or the network.
     * A performer name with characters forbidden in file names tries both variants.
     */
    @Suppress("ReturnCount") // Ранние return — читаемые guard-условия RAM-поиска.
    fun peekArtist(name: String?, sidePx: Int): Bitmap? {
        val side = sidePx.coerceIn(1, MAX_SIDE)
        for (key in app.enotone.library.ArtistCoverNames.registryKeys(name)) {
            memoryCache.get(memoryKey(key, side))?.let { return it }
            val sized = reuseSized(key, side)
            if (sized != null) return sized
        }
        return null
    }

    /** Local-only cache lookup. A miss never starts HTTP or creates a registry row. */
    @Suppress("ReturnCount") // Ранние return — читаемые guard-условия локального поиска.
    suspend fun cachedArtistCover(name: String?, sidePx: Int): Bitmap? {
        val side = sidePx.coerceIn(1, MAX_SIDE)
        peekArtist(name, side)?.let { return it }
        val record = withContext(Dispatchers.IO) { registry.find(name) } ?: return null
        return withContext(Dispatchers.IO) {
            val lock = lockFor(record.registryKey)
            lock.lock()
            try {
                cachedLocked(record, side)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } finally {
                lock.unlock()
            }
        }
    }

    /**
     * On-demand loading shared by UI and the background pass. Only definitive
     * absence becomes a negative checkpoint; auth/network failures are retried.
     */
    @Suppress("ReturnCount") // Ранние return — читаемые guard-условия загрузки.
    suspend fun artistCover(name: String?, sidePx: Int): Bitmap? {
        val side = sidePx.coerceIn(1, MAX_SIDE)
        cachedArtistCover(name, side)?.let { return it }
        val record = withContext(Dispatchers.IO) { registry.find(name) } ?: return null
        return ArtworkDownloadSlots.slots.withPermit {
            val lock = lockFor(record.registryKey)
            lock.lock()
            try {
                cachedLocked(record, side)?.let { return@withPermit it }
                // A definitive absence for this exact version is not retried.
                if (withContext(Dispatchers.IO) { readReference(record)?.digest } == NO_ART_DIGEST) {
                    return@withPermit null
                }
                val login = credentialsProvider.credentials() ?: return@withPermit null
                coroutineContext.ensureActive()
                val fetched = withContext(Dispatchers.IO) { downloader(login, record) }
                coroutineContext.ensureActive()
                when (fetched) {
                    ArtistCoverFetchResult.Absent -> {
                        withContext(Dispatchers.IO) { writeNoArt(record) }
                        null
                    }
                    ArtistCoverFetchResult.Failed, ArtistCoverFetchResult.TooLarge -> null
                    is ArtistCoverFetchResult.Downloaded -> withContext(Dispatchers.IO) {
                        storeDownloaded(record, fetched.bytes, side)
                    }
                }
            } finally {
                lock.unlock()
            }
        }
    }

    /** A persisted checkpoint prevents repeat work for a definitive result. */
    suspend fun isArtistIndexed(name: String): Boolean = withContext(Dispatchers.IO) {
        val record = registry.find(name) ?: return@withContext false
        val ref = readReference(record) ?: return@withContext false
        if (ref.digest == NO_ART_DIGEST) return@withContext true
        masterFile(ref.digest).let { it.isFile && it.length() in 1L..MAX_DISK_FILE_BYTES }
    }

    /** True when the current registry has at least one not-yet-prepared performer. */
    suspend fun needsPreparation(): Boolean = withContext(Dispatchers.IO) {
        registry.read().values.any { record ->
            val ref = readReference(record)
            if (ref == null) true
            else if (ref.digest == NO_ART_DIGEST) false
            else !masterFile(ref.digest).let { it.isFile && it.length() in 1L..MAX_DISK_FILE_BYTES }
        }
    }

    /** Performer names from the current registry, in listing order. */
    suspend fun artistNames(): List<String> = withContext(Dispatchers.IO) { registry.artistNames() }

    /** Forget one performer (explicit refresh); shared masters stay for other rows. */
    suspend fun invalidate(name: String?) {
        val keys = app.enotone.library.ArtistCoverNames.registryKeys(name)
        if (keys.isEmpty()) return
        withContext(Dispatchers.IO) {
            for (key in keys) {
                val lock = lockFor(key)
                lock.lock()
                try {
                    referenceFile(key).delete()
                } finally {
                    lock.unlock()
                }
            }
            memoryCache.evictAll()
        }
    }

    /** A changed registry makes resident RAM portraits stale; the next view re-reads disk. */
    fun onRegistryChanged() = memoryCache.evictAll()

    /** User-visible storage usage; includes the hashed registry file only. */
    suspend fun storedBytes(): Long = withContext(Dispatchers.IO) {
        directory.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }

    /** Sign-out / explicit clear removes the whole private catalogue and RAM copies. */
    suspend fun clearAll() {
        clearLock.lock()
        try {
            ArtworkDownloadSlots.slots.withPermit {
                withContext(Dispatchers.IO) {
                    directory.deleteRecursively()
                    memoryCache.evictAll()
                }
            }
        } finally {
            clearLock.unlock()
        }
    }

    @VisibleForTesting
    internal fun directoryForTest(): File = directory

    /** Drops only RAM variants so a test can prove a disk read without HTTP. */
    @VisibleForTesting
    internal fun clearMemoryForTest() = memoryCache.evictAll()

    @Suppress("ReturnCount") // Ранние return — последовательные проверки RAM/референса/потока.
    private suspend fun cachedLocked(record: ArtistCoverRecord, side: Int): Bitmap? {
        val key = record.registryKey
        memoryCache.get(memoryKey(key, side))?.let { return it }
        reuseSized(key, side)?.let { return it }
        val ref = readReference(record) ?: return null
        if (ref.digest == NO_ART_DIGEST) return null
        val file = masterFile(ref.digest)
        if (!file.isFile || file.length() !in 1L..MAX_DISK_FILE_BYTES) return null
        val decoded = decodeFile(file, side) ?: return null
        memoryCache.put(memoryKey(key, side), decoded)
        file.setLastModified(System.currentTimeMillis())
        return decoded
    }

    private suspend fun storeDownloaded(
        record: ArtistCoverRecord,
        bytes: ByteArray,
        side: Int,
    ): Bitmap? {
        try {
            val master = decode(bytes, MAX_SIDE) ?: run {
                // Downloaded but not decodable: deterministic for this version.
                writeNoArt(record)
                return null
            }
            try {
                storeMaster(record, master)
            } finally {
                // Never recycle: the master may be returned directly below.
            }
            return scaleToSide(master, side).also {
                memoryCache.put(memoryKey(record.registryKey, side), it)
            }
        } finally {
            bytes.fill(0)
        }
    }

    @Suppress("ReturnCount") // Ранние return — отказ по каждой причине без вложенности.
    private fun storeMaster(record: ArtistCoverRecord, bitmap: Bitmap) {
        if (!directory.exists() && !directory.mkdirs()) return
        val output = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.WEBP, WEBP_QUALITY, output)) return
        val encoded = output.toByteArray()
        if (encoded.size !in 1..MAX_DISK_FILE_BYTES) return
        try {
            val digest = sha256(encoded)
            val master = masterFile(digest)
            if (!master.isFile && !atomicWrite(master, encoded)) return
            if (master.isFile) {
                atomicWrite(
                    referenceFile(record.registryKey),
                    (signature(record) + ":" + digest).toByteArray(Charsets.US_ASCII),
                )
            }
        } finally {
            encoded.fill(0)
        }
    }

    private fun writeNoArt(record: ArtistCoverRecord) {
        atomicWrite(
            referenceFile(record.registryKey),
            (signature(record) + ":" + NO_ART_DIGEST).toByteArray(Charsets.US_ASCII),
        )
    }

    /** Returns the digest only when the reference still belongs to this registry version. */
    @Suppress("ReturnCount") // Ранние return — валидация формата ссылки один за другим.
    private fun readReference(record: ArtistCoverRecord): Reference? {
        val ref = referenceFile(record.registryKey)
        if (!ref.isFile || ref.length() != REFERENCE_LENGTH) return null
        val text = runCatching { ref.readText(Charsets.US_ASCII) }.getOrNull() ?: return null
        val fields = text.split(':')
        if (fields.size != 2 || fields[0] != signature(record) || !HEX.matches(fields[1])) {
            return null
        }
        return Reference(fields[1])
    }

    private class Reference(val digest: String)

    private fun signature(record: ArtistCoverRecord): String = sha256(
        ("artist-v1|" + record.sourceFileName + "|" + record.encodedPath + "|" +
            record.sizeBytes + "|" + record.etag.orEmpty() + "|" +
            record.lastModified.orEmpty()).toByteArray(Charsets.UTF_8),
    )

    private fun reuseSized(key: String, side: Int): Bitmap? {
        val larger = SIDES.asSequence().filter { it > side }
            .mapNotNull { memoryCache.get(memoryKey(key, it)) }.firstOrNull()
            ?: return null
        return scaleToSide(larger, side).also { memoryCache.put(memoryKey(key, side), it) }
    }

    private fun memoryKey(key: String, side: Int) = "artist-$key|$side"

    private fun decodeFile(file: File, requestedSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        return decodeValidated(bounds, requestedSide) { options ->
            BitmapFactory.decodeFile(file.absolutePath, options)
        }
    }

    private fun decode(raw: ByteArray, requestedSide: Int): Bitmap? {
        if (raw.isEmpty() || raw.size > MAX_SOURCE_BYTES) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        return decodeValidated(bounds, requestedSide) { options ->
            BitmapFactory.decodeByteArray(raw, 0, raw.size, options)
        }
    }

    /** Actual format is decided by the decoder, so a PNG named `.jpg` is accepted. */
    @Suppress("ReturnCount") // Ранние return — проверки границ изображения до декодирования.
    private fun decodeValidated(
        bounds: BitmapFactory.Options,
        requestedSide: Int,
        read: (BitmapFactory.Options) -> Bitmap?,
    ): Bitmap? {
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w !in 1..MAX_DIMENSION || h !in 1..MAX_DIMENSION ||
            w.toLong() * h > MAX_PIXELS) return null
        if (bounds.outMimeType !in MIME_TYPES) return null
        val side = requestedSide.coerceIn(1, MAX_SIDE)
        var sample = 1
        while (maxOf(w, h) / sample > side * 2) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = read(options) ?: return null
        return scaleToSide(decoded, side)
    }

    private fun scaleToSide(bitmap: Bitmap, requestedSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= requestedSide) return bitmap
        val outWidth = maxOf(1, bitmap.width * requestedSide / longest)
        val outHeight = maxOf(1, bitmap.height * requestedSide / longest)
        return Bitmap.createScaledBitmap(bitmap, outWidth, outHeight, true)
    }

    private fun atomicWrite(destination: File, bytes: ByteArray): Boolean {
        if (!directory.exists() && !directory.mkdirs()) return false
        var temp: File? = null
        return try {
            temp = File.createTempFile("art-", ".tmp", directory)
            temp.outputStream().use { it.write(bytes) }
            AtomicFileReplace.replace(temp, destination)
        } catch (_: Exception) {
            false
        } finally {
            temp?.let { if (it.exists()) it.delete() }
        }
    }

    private fun referenceFile(key: String) = File(directory, "ref-$key.txt")
    private fun masterFile(digest: String) = File(directory, "art-$digest.webp")

    private fun lockFor(key: String) =
        sourceLocks[key.substring(0, LOCK_SHARD_HEX_CHARS).toInt(HEX_RADIX) % sourceLocks.size]

    private fun sha256(input: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(input)
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val MAX_SIDE = 512
        const val MAX_SOURCE_BYTES = 16L * 1024 * 1024
        const val MAX_DISK_FILE_BYTES = 4L * 1024 * 1024
        const val MAX_DIMENSION = 8192
        const val MAX_PIXELS = 40_000_000L
        const val REFERENCE_LENGTH = 129L
        const val WEBP_QUALITY = 88
        const val LOCK_SHARD_HEX_CHARS = 2
        const val HEX_RADIX = 16
        const val NO_ART_DIGEST = "0000000000000000000000000000000000000000000000000000000000000000"
        val SIDES = intArrayOf(96, 192, 512)
        val MIME_TYPES = setOf("image/jpeg", "image/png", "image/webp")
        val HEX = Regex("[0-9a-f]{64}")
        val sourceLocks = Array(32) { Mutex() }
        val memoryCache = object : LruCache<String, Bitmap>(24 * 1024) {
            override fun sizeOf(key: String, value: Bitmap): Int =
                maxOf(1, value.byteCount / 1024)
        }
    }
}

/** Default bounded WebDAV GET for one registered artist-cover file. */
private fun downloadFromWebDav(
    login: StoredWebDavLogin,
    record: ArtistCoverRecord,
): ArtistCoverFetchResult = WebDavImageDownloader(
    endpoint = login.endpoint,
    encodedPath = record.encodedPath,
    fileSize = record.sizeBytes,
    email = login.email,
    appPassword = login.password,
    etag = record.etag,
).use { it.download() }
