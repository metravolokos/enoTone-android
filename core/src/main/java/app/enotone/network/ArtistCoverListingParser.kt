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

/** One response element resolved against the `<root>/ArtistCover` prefix. */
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

/** What one `<d:response>` means for the registry. */
private sealed interface EntryDecision {
    /** The `<root>/ArtistCover` folder itself: expected, no counter. */
    data object FolderIgnore : EntryDecision
    data object Nested : EntryDecision
    data object Directory : EntryDecision
    data object NonImage : EntryDecision
    data object Rejected : EntryDecision
    data class Accepted(val file: RemoteArtistCoverFile) : EntryDecision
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
    private val classifier = CoverEntryClassifier(root, encodedPrefix)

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
            val bareHref = name == "href" && response != null && propstat == null
            val propField = name in PROPERTY_FIELDS && propstat != null
            if (bareHref || propField) {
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
            if (name == capture) applyCapture(name, content.toString().trim())
            if (name == "propstat") completePropstat()
            if (name == "response") completeResponse()
        }

        /** Stores one captured element; the only place a value is assigned to the response. */
        private fun applyCapture(name: String, value: String) {
            when (name) {
                "href" -> response?.href = value
                "status" -> propstat?.status = value
                "getetag" -> propstat?.etag = value.takeIf { it.isNotEmpty() }
                "getlastmodified" -> propstat?.lastModified = value.takeIf { it.isNotEmpty() }
                "getcontentlength" -> propstat?.size = value.toLongOrNull()?.takeIf { it >= 0 }
            }
            capture = null
        }

        private fun completePropstat() {
            val ps = propstat
            if (ps != null && ps.status?.let { STATUS_2XX.containsMatchIn(it) } == true) {
                response?.apply {
                    validProps = true
                    etag = ps.etag ?: etag
                    size = ps.size ?: size
                    lastModified = ps.lastModified ?: lastModified
                }
            }
            propstat = null
        }

        private fun completeResponse() {
            response?.let { applyDecision(classifier.decide(it)) }
            response = null
            if (result.size > MAX_FILES) throw SAXException("Too many DAV entries")
        }

        private fun applyDecision(decision: EntryDecision) {
            when (decision) {
                EntryDecision.FolderIgnore -> Unit
                EntryDecision.Nested -> nested++
                EntryDecision.Directory -> directories++
                EntryDecision.NonImage -> other++
                EntryDecision.Rejected -> invalid++
                is EntryDecision.Accepted -> store(decision.file)
            }
        }

        private fun store(file: RemoteArtistCoverFile) {
            if (!result.containsKey(file.encodedPath) && result.size == MAX_FILES) {
                throw SAXException("Too many files")
            }
            result[file.encodedPath] = file
        }

        fun finish(): ArtistCoverListing {
            if (!rootSeen) throw SAXException("Missing DAV multistatus")
            return ArtistCoverListing(result.values.toList(), directories, nested, other, invalid)
        }
    }

    private companion object {
        const val DAV = "DAV:"
        const val ARTIST_DIR = "ArtistCover"
        const val MAX_FIELD_CHARS = 8192
        const val MAX_FILES = 100_000
        val PROPERTY_FIELDS = setOf("status", "getetag", "getcontentlength", "getlastmodified")
        val STATUS_2XX = Regex("""HTTP/\S+\s+2\d\d\b""", RegexOption.IGNORE_CASE)
    }
}

/**
 * Classifies one `<root>/ArtistCover` PROPFIND response against same-origin and flat-child
 * rules. Pure with respect to the registry: it only decides, the caller counts and stores.
 */
private class CoverEntryClassifier(
    private val root: URI,
    private val encodedPrefix: String,
) {
    private val prefixTrimmed = encodedPrefix.trimEnd('/')

    fun decide(item: MutableResponse): EntryDecision {
        val path = coverUri(item)?.takeIf(::sameOrigin)?.rawPath
        return when {
            path == null -> EntryDecision.Rejected
            path.trimEnd('/') == prefixTrimmed -> EntryDecision.FolderIgnore // the folder itself
            !path.startsWith(encodedPrefix) -> EntryDecision.Rejected // outside ArtistCover
            else -> classifySegment(item, path, path.removePrefix(encodedPrefix))
        }
    }

    private fun classifySegment(item: MutableResponse, path: String, segment: String): EntryDecision = when {
        // A nested descendant or a direct child collection is ignored silently.
        segment.trimEnd('/').contains('/') -> EntryDecision.Nested
        item.collection || segment.endsWith('/') -> EntryDecision.Directory
        else -> classifyFile(item, path, segment)
    }

    private fun classifyFile(item: MutableResponse, path: String, segment: String): EntryDecision {
        val filename = decodeSegment(segment)?.let {
            Normalizer.normalize(it, Normalizer.Form.NFC)
        }
        val safeName = filename?.takeIf(::isSafeFileName)
        val extension = safeName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
        val artistName = safeName?.substringBeforeLast('.')?.trim()
        return when {
            safeName == null -> EntryDecision.Rejected
            extension !in EXTENSIONS -> EntryDecision.NonImage
            artistName.isNullOrEmpty() -> EntryDecision.Rejected
            else -> EntryDecision.Accepted(
                RemoteArtistCoverFile(
                    artistName = artistName,
                    fileName = safeName,
                    encodedPath = path,
                    etag = item.etag,
                    sizeBytes = item.size,
                    lastModified = item.lastModified,
                ),
            )
        }
    }

    /** Resolves a response `href`, or null when it is missing or unparsable. */
    private fun coverUri(item: MutableResponse): URI? =
        if (item.validProps && !item.href.isNullOrBlank()) {
            try {
                root.resolve(URI(item.href!!))
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

    private fun sameOrigin(uri: URI): Boolean = sameAuthority(uri) && noExtras(uri)

    private fun sameAuthority(uri: URI): Boolean =
        uri.scheme.equals(root.scheme, ignoreCase = true) &&
            uri.host.equals(root.host, ignoreCase = true) &&
            effectivePort(uri) == effectivePort(root)

    private fun noExtras(uri: URI): Boolean =
        uri.userInfo == null && uri.query == null && uri.fragment == null

    private fun decodeSegment(segment: String): String? {
        if (segment.isEmpty() || segment.contains("%2f", ignoreCase = true) ||
            segment.contains("%5c", ignoreCase = true)) {
            return null
        }
        return try {
            URLDecoder.decode(segment.replace("+", "%2B"), "UTF-8")
        } catch (_: Exception) {
            null
        }
    }

    private fun isSafeFileName(filename: String): Boolean =
        filename !in DOT_NAMES &&
            filename.none { it == '/' || it == '\\' || it.code < CONTROL_CHAR_LIMIT }

    private fun effectivePort(uri: URI) = if (uri.port != -1) uri.port
        else if (uri.scheme.equals("https", ignoreCase = true)) HTTPS_PORT else HTTP_PORT

    private companion object {
        const val HTTPS_PORT = 443
        const val HTTP_PORT = 80
        const val CONTROL_CHAR_LIMIT = 32
        val EXTENSIONS = setOf("jpg", "jpeg", "png")
        val DOT_NAMES = setOf(".", "..")
    }
}
