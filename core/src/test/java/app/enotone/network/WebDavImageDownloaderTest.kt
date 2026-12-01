package app.enotone.network

import app.enotone.android.SourceEndpoint
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Behaviour of one bounded artist-cover GET (ADR-0107): the Absent/TooLarge/Failed/
 * Downloaded mapping, the preflight size guard, and the If-Match header. Uses loopback
 * HTTP only, as [SourceEndpoint.allowLoopbackHttpForTests] permits.
 */
class WebDavImageDownloaderTest {
    private val bytes = ByteArray(64) { (it * 7 + 3).toByte() }

    private fun endpoint(server: MockWebServer) =
        SourceEndpoint.ofUrl(server.url("/AllMusic/").toString(), allowLoopbackHttpForTests = true)

    private fun downloader(
        server: MockWebServer,
        fileSize: Long? = null,
        etag: String? = null,
    ) = WebDavImageDownloader(
        endpoint = endpoint(server),
        encodedPath = "/AllMusic/ArtistCover/Band.jpg",
        fileSize = fileSize,
        email = "user@example.test",
        appPassword = "SECRET_password",
        etag = etag,
    )

    @Test fun downloadsBytesOnOk() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(bytes)).build())
            val result = downloader(server).use { it.download() }
            assertTrue(result is ArtistCoverFetchResult.Downloaded)
            assertArrayEquals(bytes, (result as ArtistCoverFetchResult.Downloaded).bytes)
            assertEquals("GET", server.takeRequest().method)
        } finally {
            server.close()
        }
    }

    @Test fun absentOnNotFoundAndGone() {
        for (status in listOf(404, 410)) {
            val server = MockWebServer()
            server.start()
            try {
                server.enqueue(MockResponse.Builder().code(status).build())
                assertEquals(ArtistCoverFetchResult.Absent, downloader(server).use { it.download() })
            } finally {
                server.close()
            }
        }
    }

    @Test fun failedOnServerError() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(500).build())
            assertEquals(ArtistCoverFetchResult.Failed, downloader(server).use { it.download() })
        } finally {
            server.close()
        }
    }

    @Test fun failedOnEmptyBody() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(200).body(Buffer()).build())
            assertEquals(ArtistCoverFetchResult.Failed, downloader(server).use { it.download() })
        } finally {
            server.close()
        }
    }

    @Test fun knownOversizeFileIsNeverRequested() {
        val server = MockWebServer()
        server.start()
        try {
            val result = downloader(server, fileSize = 17L * 1024 * 1024).use { it.download() }
            assertEquals(ArtistCoverFetchResult.TooLarge, result)
            assertEquals(0, server.requestCount)
        } finally {
            server.close()
        }
    }

    @Test fun nonPositiveKnownSizeFailsWithoutARequest() {
        val server = MockWebServer()
        server.start()
        try {
            val result = downloader(server, fileSize = 0L).use { it.download() }
            assertEquals(ArtistCoverFetchResult.Failed, result)
            assertEquals(0, server.requestCount)
        } finally {
            server.close()
        }
    }

    @Test fun sendsIfMatchOnlyForStrongEtag() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(bytes)).build())
            downloader(server, etag = "\"v1\"").use { it.download() }
            assertEquals("\"v1\"", server.takeRequest().headers["If-Match"])
        } finally {
            server.close()
        }
    }

    @Test fun rejectsWeakAndMalformedEtag() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(bytes)).build())
            // W/"v1" is weak: not a strong validator, so no If-Match is sent.
            downloader(server, etag = "W/\"v1\"").use { it.download() }
            assertEquals(null, server.takeRequest().headers["If-Match"])
        } finally {
            server.close()
        }
    }
}
