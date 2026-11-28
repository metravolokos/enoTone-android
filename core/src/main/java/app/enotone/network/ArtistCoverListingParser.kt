package app.enotone.network

import app.enotone.android.SourceEndpoint
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.ext.DefaultHandler2
import java.io.InputStream
import java.net.URI
import java.net.URLDecoder
import java.text.Normalizer
import java.util.Locale
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory

/** A direct image file inside `<root>/ArtistCover`. Never print names or paths. */
data class RemoteArtistCoverFile(
    /** File name without its extension: the performer name as stored on the server. */
    val artistName: String,
    val fileName: String,
    val encodedPath: String,
    val etag: String?,
    val sizeBytes: Long?,
    val lastModified: String?,
)

/** Counts are safe to export; names and remote paths are private. */
data class ArtistCoverListing(
    val files: List<RemoteArtistCoverFile>,
    val skippedDirectories: Int,
    val skippedNested: Int,
    val skippedNonImage: Int,
    val invalidEntries: Int,
) {
    companion object {
        /** A missing `<root>/ArtistCover` folder is not an error: the registry is empty. */
        val EMPTY = ArtistCoverListing(emptyList(), 0, 0, 0, 0)
    }
}

/**
 * Streaming, namespace-aware parser for ONE Depth:1 PROPFIND of `<root>/ArtistCover`.
 * Only direct child image files are accepted; nested folders are ignored silently.
 * No network requests, no logging, and no input values in exception messages.
 */
class ArtistCoverListingParser(
    endpoint: SourceEndpoint = SourceEndpoint.MAILRU_ALL_MUSIC,
) {
    /** String-URL constructor kept for tests. */
    constructor(rootUrl: String) : this(SourceEndpoint.ofUrl(rootUrl, allowLoopbackHttpForTests = true))

    private val root: URI = URI(endpoint.rootUrl).also {
        require(it.isAbsolute && it.host != null && it.userInfo == null &&
            it.query == null && it.fragment == null) {
            "Invalid library root URL"
        }
    }
    private val encodedPrefix = root.rawPath.trimEnd('/') + "/" + ARTIST_DIR + "/"

    fun parse(input: InputStream): ArtistCoverListing {
        val handler = Handler()
        try {
            val factory = SAXParserFactory.newInstance().apply {
                isNamespaceAware = true
                isValidating = false
            }
            val reader = factory.newSAXParser().xmlReader
            // Mirror the audio parser: Expat rejects DOCTYPE through the lexical handler.
            if (reader.javaClass.name != "org.apache.harmony.xml.ExpatReader") {
                reader.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                reader.setFeature("http://xml.org/sax/features/external-general-entities", false)
                reader.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            }
            reader.entityResolver = org.xml.sax.EntityResolver { _, _ ->
                throw SAXException("External XML entities are forbidden")
            }
            reader.setProperty("http://xml.org/sax/properties/lexical-handler", handler)
            reader.contentHandler = handler
            reader.parse(InputSource(input))
            return handler.finish()
        } catch (_: Exception) {
            throw IllegalArgumentException("Invalid or insecure WebDAV multistatus")
        }
    }

    private inner class Handler : DefaultHandler2() {
        override fun startDTD(name: String?, publicId: String?, systemId: String?) {
            throw SAXException("DOCTYPE forbidden")
        }

        private var response: MutableResponse? = null
        private var propstat: MutablePropstat? = null
        private var capture: String? = null
        private val content = StringBuilder()
        private val result = LinkedHashMap<String, RemoteArtistCoverFile>()
        private var rootSeen = false
        private var directories = 0
        private var nested = 0
        private var other = 0
        private var invalid = 0

        override fun startElement(uri: String?, localName: String?, qName: String?, attrs: Attributes?) {
            if (uri != DAV) return
            val name = localName ?: return
            if (name == "multistatus") rootSeen = true
            if (name == "response") response = MutableResponse()
            if (name == "propstat" && response != null) propstat = MutablePropstat()
            if (name == "collection" && propstat != null) propstat?.collection = true
            if ((name == "href" && response != null && propstat == null) ||
                (name in PROPERTY_FIELDS && propstat != null)) {
                capture = name
                content.setLength(0)
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (capture == null) return
            if (content.length + length > MAX_FIELD_CHARS) throw SAXException("Oversized DAV field")
            content.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            if (uri != DAV) return
            val name = localName ?: return
            if (name == capture) {
                val value = content.toString().trim()
                if (name == "href") response?.href = value
                if (name == "status") propstat?.status = value
                if (name == "getetag") propstat?.etag = value.takeIf { it.isNotEmpty() }
                if (name == "getlastmodified") propstat?.lastModified = value.takeIf { it.isNotEmpty() }
                if (name == "getcontentlength") propstat?.size = value.toLongOrNull()?.takeIf { it >= 0 }
                capture = null
            }
            if (name == "propstat") {
                propstat?.let { ps ->
                    if (ps.status?.let { STATUS_2XX.containsMatchIn(it) } == true) {
                        response?.apply {
                            validProps = true
                            etag = ps.etag ?: etag
                            size = ps.size ?: size
                            lastModified = ps.lastModified ?: lastModified
                        }
                    }
                }
                propstat = null
            }
            if (name == "response") {
                response?.let { consume(it) }
                response = null
                if (result.size > MAX_FILES) throw SAXException("Too many DAV entries")
            }
        }

        @Suppress("ReturnCount")
        private fun consume(item: MutableResponse) {
            if (!item.validProps || item.href.isNullOrBlank()) {
                invalid++
                return
            }
            val uri = try { root.resolve(URI(item.href!!)) } catch (_: Exception) {
                invalid++
                return
            }
            if (!uri.scheme.equals(root.scheme, ignoreCase = true) ||
                !uri.host.equals(root.host, ignoreCase = true) ||
                effectivePort(uri) != effectivePort(root) || uri.userInfo != null ||
                uri.query != null || uri.fragment != null) {
                invalid++
                return
            }
            val path = uri.rawPath ?: run { invalid++; return }
            if (path.trimEnd('/') == encodedPrefix.trimEnd('/')) return // the folder itself
            if (!path.startsWith(encodedPrefix)) {
                invalid++ // outside ArtistCover, never request or expose
                return
            }
            val segment = path.removePrefix(encodedPrefix)
            // A nested descendant or a direct child collection is ignored silently.
            if (segment.trimEnd('/').contains('/')) {
                nested++
                return
            }
            if (item.collection || segment.endsWith('/')) {
                directories++
                return
            }
            if (segment.isEmpty() || segment.contains("%2f", ignoreCase = true) ||
                segment.contains("%5c", ignoreCase = true)) {
                invalid++
                return
            }
            val decoded = try { URLDecoder.decode(segment.replace("+", "%2B"), "UTF-8") }
                catch (_: Exception) { invalid++; return }
            val filename = Normalizer.normalize(decoded, Normalizer.Form.NFC)
            if (filename in setOf(".", "..") || filename.any { it == '/' || it == '\\' || it.code < 32 }) {
                invalid++
                return
            }
            val extension = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (extension !in EXTENSIONS) {
                other++
                return
            }
            // The rule is explicit: file name without its extension is the performer name.
            val artistName = filename.substringBeforeLast('.').trim()
            if (artistName.isEmpty()) {
                invalid++
                return
            }
            if (!result.containsKey(path) && result.size == MAX_FILES) throw SAXException("Too many files")
            result[path] = RemoteArtistCoverFile(
                artistName = artistName,
                fileName = filename,
                encodedPath = path,
                etag = item.etag,
                sizeBytes = item.size,
                lastModified = item.lastModified,
            )
        }

        fun finish(): ArtistCoverListing {
            if (!rootSeen) throw SAXException("Missing DAV multistatus")
            return ArtistCoverListing(result.values.toList(), directories, nested, other, invalid)
        }
    }

    private fun effectivePort(uri: URI) = if (uri.port != -1) uri.port
        else if (uri.scheme.equals("https", ignoreCase = true)) 443 else 80

    private class MutableResponse(
        var href: String? = null,
        var validProps: Boolean = false,
        var collection: Boolean = false,
        var etag: String? = null,
        var size: Long? = null,
        var lastModified: String? = null,
    )
    private class MutablePropstat(
        var status: String? = null,
        var collection: Boolean = false,
        var etag: String? = null,
        var size: Long? = null,
        var lastModified: String? = null,
    )

    private companion object {
        const val DAV = "DAV:"
        const val ARTIST_DIR = "ArtistCover"
        const val MAX_FIELD_CHARS = 8192
        const val MAX_FILES = 100_000
        val PROPERTY_FIELDS = setOf("status", "getetag", "getcontentlength", "getlastmodified")
        val STATUS_2XX = Regex("""HTTP/\S+\s+2\d\d\b""", RegexOption.IGNORE_CASE)
        val EXTENSIONS = setOf("jpg", "jpeg", "png")
    }
}
