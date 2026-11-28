package app.enotone.network

import app.enotone.android.SourceEndpoint
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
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
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
) : Closeable {
    private val target: URI
    private var credentials: ByteArray? = (email.trim() + ":" + appPassword)
        .toByteArray(StandardCharsets.UTF_8)

    init {
        require(maxBytes in 1L..DEFAULT_MAX_BYTES) { "Invalid image byte limit" }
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
            name.none { it == '/' || it == '\\' || it.code < 32 }) { "Invalid artist-cover name" }
        target = URI(root.scheme + "://" + root.rawAuthority + encodedPath)
        require(target.rawPath == encodedPath && target.query == null &&
            target.fragment == null && target.host == root.host) { "Invalid artist-cover path" }
    }

    @Suppress("ReturnCount", "TooGenericExceptionCaught")
    fun download(): ArtistCoverFetchResult {
        val secret = credentials ?: return ArtistCoverFetchResult.Failed
        if (fileSize != null) {
            if (fileSize <= 0L) return ArtistCoverFetchResult.Failed
            // A known oversize file is never requested.
            if (fileSize > maxBytes) return ArtistCoverFetchResult.TooLarge
        }
        val auth = try {
            "Basic " + Base64.getEncoder().encodeToString(secret)
        } finally {
            // Base64 output is a header value; the credential array is reused only here.
        }
        val conn = try { target.toURL().openConnection() as HttpURLConnection }
        catch (_: Exception) { return ArtistCoverFetchResult.Failed }
        try {
            conn.instanceFollowRedirects = false
            conn.requestMethod = "GET"
            conn.connectTimeout = 8_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Authorization", auth)
            conn.setRequestProperty("Accept-Encoding", "identity")
            strongEtag(etag)?.let { conn.setRequestProperty("If-Match", it) }
            val status = conn.responseCode
            if (status == HttpURLConnection.HTTP_NOT_FOUND ||
                status == HttpURLConnection.HTTP_GONE) {
                return ArtistCoverFetchResult.Absent
            }
            if (status != HttpURLConnection.HTTP_OK) return ArtistCoverFetchResult.Failed
            val encoding = conn.getHeaderField("Content-Encoding")
            if (encoding != null && !encoding.equals("identity", ignoreCase = true)) {
                return ArtistCoverFetchResult.Failed
            }
            val declared = conn.contentLengthLong
            if (declared > maxBytes) return ArtistCoverFetchResult.TooLarge
            val output = ByteArrayOutputStream()
            var total = 0L
            conn.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    total += count
                    if (total > maxBytes) {
                        buffer.fill(0)
                        output.reset()
                        return ArtistCoverFetchResult.TooLarge
                    }
                    output.write(buffer, 0, count)
                }
                buffer.fill(0)
            }
            if (declared >= 0L && total != declared) return ArtistCoverFetchResult.Failed
            if (total == 0L) return ArtistCoverFetchResult.Failed
            return ArtistCoverFetchResult.Downloaded(output.toByteArray())
        } catch (_: IOException) {
            return ArtistCoverFetchResult.Failed
        } catch (_: Exception) {
            return ArtistCoverFetchResult.Failed
        } finally {
            conn.disconnect()
        }
    }

    override fun close() {
        credentials?.fill(0)
        credentials = null
    }

    private fun strongEtag(value: String?): String? {
        val trimmed = value?.trim() ?: return null
        if (trimmed.length !in 2..256 || !trimmed.startsWith('"') || !trimmed.endsWith('"')) {
            return null
        }
        if (trimmed.drop(1).dropLast(1).any { it.code !in 32..126 }) return null
        return trimmed
    }

    private companion object {
        const val DEFAULT_MAX_BYTES = 16L * 1024 * 1024
        const val ARTIST_FOLDER = "ArtistCover"
    }
}
