package app.enotone.network

import app.enotone.android.SourceEndpoint
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

/** Outcome of one bounded artist-cover GET. Never carries remote paths or headers. */
sealed interface ArtistCoverFetchResult {
    /** Definitive absence: the registry entry exists but the server returns 404. */
    data object Absent : ArtistCoverFetchResult

    /** The remote file or Content-Length exceeds the hard per-file limit. */
    data object TooLarge : ArtistCoverFetchResult

    /** Auth, network, redirect or any other failure: retryable, never a negative checkpoint. */
    data object Failed : ArtistCoverFetchResult

    class Downloaded(val bytes: ByteArray) : ArtistCoverFetchResult
}

/**
 * ONE bounded GET of a direct image file inside `<root>/ArtistCover` (ADR-0107).
 * No redirects, no recursive paths, hard 16 MiB per-file cap, HTTPS only (except
 * loopback tests). The caller decodes by bytes, so a PNG named `.jpg` is accepted.
 */
class WebDavImageDownloader(
    endpoint: SourceEndpoint,
    encodedPath: String,
    private val fileSize: Long?,
    email: String,
    appPassword: String,
    private val etag: String? = null,
) : Closeable {
    private val target: URI
    private var credentials: ByteArray? = (email.trim() + ":" + appPassword)
        .toByteArray(StandardCharsets.UTF_8)

    init {
        require(email.isNotBlank() && appPassword.isNotBlank()) { "Missing credentials" }
        val root = URI(endpoint.rootUrl)
        val prefix = endpoint.rootPath + ARTIST_FOLDER + "/"
        require(encodedPath.startsWith(prefix)) { "Invalid artist-cover path" }
        val part = encodedPath.removePrefix(prefix)
        require(part.isNotEmpty() && '/' !in part &&
            !part.contains("%2f", ignoreCase = true) &&
            !part.contains("%5c", ignoreCase = true)) { "Invalid artist-cover path" }
        val name = URLDecoder.decode(part.replace("+", "%2B"), "UTF-8")
        require(name.isNotBlank() && name != "." && name != ".." &&
            name.none { it == '/' || it == '\\' || it.code < CONTROL_CHAR_LIMIT }) {
            "Invalid artist-cover name"
        }
        target = URI(root.scheme + "://" + root.rawAuthority + encodedPath)
        require(target.rawPath == encodedPath && target.query == null &&
            target.fragment == null && target.host == root.host) { "Invalid artist-cover path" }
    }

    @Suppress("TooGenericExceptionCaught")
    fun download(): ArtistCoverFetchResult {
        val secret = credentials ?: return ArtistCoverFetchResult.Failed
        // A known non-positive or oversized file is decided before any request.
        val preflight = knownOversize()
        val conn = if (preflight == null) openConnection() else null
        return when {
            preflight != null -> preflight
            conn == null -> ArtistCoverFetchResult.Failed
            else -> exchangeCatching(conn, "Basic " + Base64.getEncoder().encodeToString(secret))
        }
    }

    private fun knownOversize(): ArtistCoverFetchResult? = when {
        fileSize == null -> null
        fileSize <= 0L -> ArtistCoverFetchResult.Failed
        fileSize > DEFAULT_MAX_BYTES -> ArtistCoverFetchResult.TooLarge
        else -> null
    }

    private fun openConnection(): HttpURLConnection? = try {
        target.toURL().openConnection() as HttpURLConnection
    } catch (_: Exception) {
        null
    }

    @Suppress("TooGenericExceptionCaught")
    private fun exchangeCatching(conn: HttpURLConnection, auth: String): ArtistCoverFetchResult = try {
        exchange(conn, auth)
    } catch (_: IOException) {
        ArtistCoverFetchResult.Failed
    } catch (_: Exception) {
        ArtistCoverFetchResult.Failed
    } finally {
        conn.disconnect()
    }

    private fun exchange(conn: HttpURLConnection, auth: String): ArtistCoverFetchResult {
        conn.instanceFollowRedirects = false
        conn.requestMethod = "GET"
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.setRequestProperty("Authorization", auth)
        conn.setRequestProperty("Accept-Encoding", "identity")
        strongEtag(etag)?.let { conn.setRequestProperty("If-Match", it) }
        val status = conn.responseCode
        val declared = conn.contentLengthLong
        return when {
            status == HttpURLConnection.HTTP_NOT_FOUND || status == HttpURLConnection.HTTP_GONE ->
                ArtistCoverFetchResult.Absent
            status != HttpURLConnection.HTTP_OK -> ArtistCoverFetchResult.Failed
            !hasIdentityEncoding(conn) -> ArtistCoverFetchResult.Failed
            declared > DEFAULT_MAX_BYTES -> ArtistCoverFetchResult.TooLarge
            else -> bodyOutcome(conn, declared)
        }
    }

    private fun hasIdentityEncoding(conn: HttpURLConnection): Boolean {
        val encoding = conn.getHeaderField("Content-Encoding") ?: return true
        return encoding.equals("identity", ignoreCase = true)
    }

    private fun bodyOutcome(conn: HttpURLConnection, declared: Long): ArtistCoverFetchResult =
        when (val body = readBoundedBody(conn.inputStream)) {
            DownloaderBodyOutcome.TooLarge -> ArtistCoverFetchResult.TooLarge
            DownloaderBodyOutcome.Failed -> ArtistCoverFetchResult.Failed
            is DownloaderBodyOutcome.Ok ->
                if (body.total == 0L || (declared >= 0L && body.total != declared)) {
                    ArtistCoverFetchResult.Failed
                } else {
                    ArtistCoverFetchResult.Downloaded(body.bytes)
                }
        }

    override fun close() {
        credentials?.fill(0)
        credentials = null
    }

    private fun strongEtag(value: String?): String? {
        val trimmed = value?.trim() ?: return null
        val quoted = trimmed.length in ETAG_MIN_CHARS..ETAG_MAX_CHARS &&
            trimmed.startsWith('"') && trimmed.endsWith('"')
        val printable = trimmed.drop(1).dropLast(1).all { it.code in ETAG_PRINTABLE_ASCII }
        return if (quoted && printable) trimmed else null
    }

    private companion object {
        const val DEFAULT_MAX_BYTES = 16L * 1024 * 1024
        const val ARTIST_FOLDER = "ArtistCover"
        const val CONNECT_TIMEOUT_MS = 8_000
        const val READ_TIMEOUT_MS = 10_000
        const val ETAG_MIN_CHARS = 2
        const val ETAG_MAX_CHARS = 256
        const val CONTROL_CHAR_LIMIT = 32
        val ETAG_PRINTABLE_ASCII = 32..126
    }
}

/** Bounded copy used by [WebDavImageDownloader]: caps memory and nulls the buffer. */
private const val IMAGE_MAX_BYTES = 16L * 1024 * 1024
private const val IMAGE_READ_BUFFER_BYTES = 16 * 1024

private fun readBoundedBody(input: InputStream): DownloaderBodyOutcome = try {
    val output = ByteArrayOutputStream()
    input.use { stream ->
        val total = copyBounded(stream, output)
        if (total == null) DownloaderBodyOutcome.TooLarge
        else DownloaderBodyOutcome.Ok(output.toByteArray(), total)
    }
} catch (_: Exception) {
    DownloaderBodyOutcome.Failed
}

/** Copies at most [IMAGE_MAX_BYTES]; null means the hard cap was exceeded. */
private fun copyBounded(input: InputStream, output: ByteArrayOutputStream): Long? {
    val buffer = ByteArray(IMAGE_READ_BUFFER_BYTES)
    var total = 0L
    try {
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return total
            if (count == 0) continue
            total += count
            if (total > IMAGE_MAX_BYTES) return null
            output.write(buffer, 0, count)
        }
    } finally {
        buffer.fill(0)
    }
}

private sealed interface DownloaderBodyOutcome {
    data class Ok(val bytes: ByteArray, val total: Long) : DownloaderBodyOutcome
    data object TooLarge : DownloaderBodyOutcome
    data object Failed : DownloaderBodyOutcome
}
