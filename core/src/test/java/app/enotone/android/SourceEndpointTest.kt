package app.enotone.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SourceEndpointTest {
    @Test fun defaultSourceMatchesTheHistoricFlatMailruLibrary() {
        val endpoint = SourceEndpoint.MAILRU_ALL_MUSIC
        assertEquals("https://webdav.cloud.mail.ru", endpoint.origin)
        assertEquals("/AllMusic", endpoint.rootFolder)
        assertEquals("/AllMusic/", endpoint.rootPath)
        assertEquals("https://webdav.cloud.mail.ru/AllMusic/", endpoint.rootUrl)
        assertEquals("webdav.cloud.mail.ru", endpoint.authority)
    }

    @Test fun userFolderIsPercentEncodedOnceAndKeepsNestedSegments() {
        val endpoint = SourceEndpoint.ofUserFolder("https://webdav.cloud.mail.ru", "MP3/Моя музыка")
        assertEquals("/MP3/%D0%9C%D0%BE%D1%8F%20%D0%BC%D1%83%D0%B7%D1%8B%D0%BA%D0%B0", endpoint.rootFolder)
        assertEquals("https://webdav.cloud.mail.ru/MP3/%D0%9C%D0%BE%D1%8F%20%D0%BC%D1%83%D0%B7%D1%8B%D0%BA%D0%B0/",
            endpoint.rootUrl)
    }

    @Test fun rejectsInsecureOriginRelativeFolderAndEncodedSeparators() {
        val origin = "https://webdav.cloud.mail.ru"
        assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint("http://webdav.cloud.mail.ru", "/AllMusic")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint(origin, "AllMusic")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint(origin, "/AllMusic/")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint(origin, "/a/../b")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint(origin, "/a%2Fb")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint("https://user:pass@webdav.cloud.mail.ru", "/AllMusic")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint("$origin?x=1", "/AllMusic")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint.ofUserFolder(origin, "   ")
        }
    }

    @Test fun loopbackHttpIsAllowedOnlyForExplicitTests() {
        val loopback = SourceEndpoint("http://localhost:8080", "/AllMusic", allowLoopbackHttpForTests = true)
        assertEquals("http://localhost:8080/AllMusic/", loopback.rootUrl)
        assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint("http://localhost:8080", "/AllMusic")
        }
    }

    /**
     * The URL adapter fails closed on a query or fragment: a source URL must be a
     * plain origin+path, matching the production constructor's guards.
     */
    @Test fun urlAdapterRejectsQueryAndFragment() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint.ofUrl("https://host.example/Music?x=1")
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            SourceEndpoint.ofUrl("https://host.example/Music#frag")
        }
        val clean = SourceEndpoint.ofUrl("https://host.example/Music")
        assertEquals("https://host.example", clean.origin)
        assertEquals("/Music", clean.rootFolder)
        assertEquals("https://host.example/Music/", clean.rootUrl)
    }

    /**
     * A `%2F` typed into a folder is treated as literal text, not a separator:
     * the single-encoding pass encodes the `%` too, so decoding once returns the
     * literal `%2F` and the segment guard still sees no encoded separator.
     */
    @Test fun userFolderEncodesAManualPercentSeparatorSoItStaysLiteralText() {
        val endpoint = SourceEndpoint.ofUserFolder("https://host.example", "Music%2FPrivate")
        assertEquals("/Music%252FPrivate", endpoint.rootFolder)
        assertEquals("Music%2FPrivate", java.net.URLDecoder.decode(
            endpoint.rootFolder.removePrefix("/"), Charsets.UTF_8.name()))
    }
}
