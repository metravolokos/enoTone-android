package app.enotone.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class ArtistCoverListingParserTest {
    private val parser = ArtistCoverListingParser()

    private fun parse(xml: String): ArtistCoverListing =
        parser.parse(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))

    private fun response(href: String, props: String, status: String = "HTTP/1.1 200 OK") =
        "<d:response><d:href>" + href + "</d:href><d:propstat><d:prop>" + props +
            "</d:prop><d:status>" + status + "</d:status></d:propstat></d:response>"

    private fun doc(body: String) =
        "<?xml version=\"1.0\"?><d:multistatus xmlns:d=\"DAV:\">" + body + "</d:multistatus>"

    private val folder = response(
        "/AllMusic/ArtistCover/",
        "<d:resourcetype><d:collection/></d:resourcetype>",
    )

    @Test fun acceptsJpgJpegAndPngAndDerivesPerformerNames() {
        val items = parse(
            doc(
                folder +
                    response(
                        "/AllMusic/ArtistCover/%D0%81%D0%B6.jpg",
                        "<d:getetag>\"a\"</d:getetag><d:getcontentlength>10</d:getcontentlength>",
                    ) +
                    response("/AllMusic/ArtistCover/Band.JPEG", "<d:getcontentlength>11</d:getcontentlength>") +
                    response("/AllMusic/ArtistCover/Solo.png", "<d:getcontentlength>12</d:getcontentlength>"),
            ),
        )
        assertEquals(3, items.files.size)
        assertEquals(listOf("Ёж", "Band", "Solo"), items.files.map { it.artistName })
        assertEquals("\"a\"", items.files[0].etag)
        assertEquals(11L, items.files[1].sizeBytes)
        assertEquals(0, items.invalidEntries)
    }

    @Test fun silentlySkipsSubfoldersNestedFilesAndNonImageExtensions() {
        val items = parse(
            doc(
                folder +
                    response(
                        "/AllMusic/ArtistCover/Sub/",
                        "<d:resourcetype><d:collection/></d:resourcetype>",
                    ) +
                    response("/AllMusic/ArtistCover/Sub/deep.png", "<d:getcontentlength>5</d:getcontentlength>") +
                    response("/AllMusic/ArtistCover/readme.txt", "<d:getcontentlength>5</d:getcontentlength>") +
                    response("/AllMusic/ArtistCover/art.webp", "<d:getcontentlength>5</d:getcontentlength>"),
            ),
        )
        assertTrue(items.files.isEmpty())
        assertEquals(1, items.skippedDirectories)
        assertEquals(1, items.skippedNested)
        assertEquals(2, items.skippedNonImage)
        assertEquals(0, items.invalidEntries)
    }

    @Test fun rejectsPathsOutsideArtistCoverAndEncodedSeparators() {
        val items = parse(
            doc(
                folder +
                    response("/private/leak.png", "<d:getcontentlength>5</d:getcontentlength>") +
                    response(
                        "/AllMusic/ArtistCover/a%2Fb.png",
                        "<d:getcontentlength>5</d:getcontentlength>",
                    ) +
                    response(
                        "https://evil.example/AllMusic/ArtistCover/x.png",
                        "<d:getcontentlength>5</d:getcontentlength>",
                    ),
            ),
        )
        assertTrue(items.files.isEmpty())
        assertEquals(3, items.invalidEntries)
    }

    @Test fun honorsFailedPropstatWithoutExposingValues() {
        val items = parse(
            doc(
                folder +
                    response(
                        "/AllMusic/ArtistCover/hidden.jpg",
                        "<d:getetag>secret-etag</d:getetag>",
                        "HTTP/1.1 403 Forbidden",
                    ),
            ),
        )
        assertTrue(items.files.isEmpty())
        assertEquals(1, items.invalidEntries)
    }

    @Test fun rejectsDoctypeWithoutLeakingItsContents() {
        val unsafe = "<!DOCTYPE d:multistatus [ <!ENTITY s SYSTEM \"file:///etc/passwd\"> ]>" +
            "<d:multistatus xmlns:d=\"DAV:\"><d:response><d:href>&s;</d:href></d:response></d:multistatus>"
        try {
            parse(unsafe)
            throw AssertionError("Expected parsing failure")
        } catch (e: IllegalArgumentException) {
            assertTrue(!e.message.orEmpty().contains("passwd"))
        }
    }
}
