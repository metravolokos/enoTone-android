package app.enotone.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.enotone.library.OfflineLibraryGroup
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress

/**
 * ADR-0106 regression guard for the artwork composables: the `endpoint` parameter must reach
 * `ArtworkPreviewRepository.albumCover`. The guard observes a real endpoint-dependent side
 * effect — a permanent artwork master is written only when the bounded WebDAV Range read of a
 * custom-folder track succeeds. If a composable were reverted to the default `/AllMusic`
 * endpoint, the custom path would be rejected before any request and no master would appear.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp")
class ArtworkEndpointUiTest {
    @get:Rule val rule = createComposeRule()

    private val password = "fixture-password"

    /** A tiny valid PNG embedded in an ID3 APIC frame, so the decode and store path runs. */
    private fun mp3WithPng(): ByteArray {
        val png = ByteArrayOutputStream().also { sink ->
            Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
                .also { it.eraseColor(Color.RED) }
                .compress(Bitmap.CompressFormat.PNG, 100, sink)
        }.toByteArray()
        val apic = byteArrayOf(0) + "image/png".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0, 3, 0) + png
        val frame = "APIC".toByteArray(Charsets.US_ASCII) + int32(apic.size) +
            byteArrayOf(0, 0) + apic
        return "ID3".toByteArray(Charsets.US_ASCII) + byteArrayOf(3, 0, 0) +
            synchsafe(frame.size) + frame + ByteArray(4096)
    }

    private fun synchsafe(value: Int) = byteArrayOf(
        (value ushr 21 and 127).toByte(), (value ushr 14 and 127).toByte(),
        (value ushr 7 and 127).toByte(), (value and 127).toByte(),
    )

    private fun int32(value: Int) = byteArrayOf(
        (value ushr 24).toByte(), (value ushr 16).toByte(),
        (value ushr 8).toByte(), value.toByte(),
    )

    /** Serves strict 206/content-range reads of [fixture] on a loopback HTTP origin. */
    private fun startServer(fixture: ByteArray): HttpServer {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val match = exchange.requestHeaders.getFirst("Range")
                ?.let { Regex("""bytes=(\d+)-(\d+)""").matchEntire(it) }
            if (match == null) {
                exchange.sendResponseHeaders(400, -1)
            } else {
                val start = match.groupValues[1].toInt()
                val end = match.groupValues[2].toInt()
                val length = end - start + 1
                exchange.responseHeaders.add(
                    "Content-Range", "bytes $start-$end/${fixture.size}")
                exchange.responseHeaders.add("Accept-Ranges", "bytes")
                exchange.sendResponseHeaders(206, length.toLong())
                exchange.responseBody.use { it.write(fixture, start, length) }
            }
            exchange.close()
        }
        server.start()
        return server
    }

    private fun artworkDirectory(): File = File(
        ApplicationProvider.getApplicationContext<Context>().filesDir,
        "enotone-artwork-v2",
    ).apply { deleteRecursively() }

    private fun customEndpoint(server: HttpServer) = SourceEndpoint(
        "http://127.0.0.1:${server.address.port}", "/MP3/Collection",
        allowLoopbackHttpForTests = true,
    )

    private fun targetFixture(fixture: ByteArray, path: String) = PlayingArtworkTarget(
        id = path, encodedPath = path,
        remoteSize = fixture.size.toLong(), remoteEtag = null,
    )

    private fun awaitMaster(directory: File) {
        // A durable master is exactly art-<64 hex>.webp; a temp art-*.tmp during an
        // atomic write must not satisfy the gate.
        val master = Regex("""art-[0-9a-f]{64}\.webp""")
        fun present() = directory.listFiles()?.any { master.matches(it.name) } == true
        rule.waitUntil(timeoutMillis = 10_000) { present() }
        assertTrue("master must be fetched under the custom endpoint", present())
    }

    @Test fun trackThumbnailFetchesArtworkUnderTheConfiguredFolderEndpoint() {
        val fixture = mp3WithPng()
        val server = startServer(fixture)
        try {
            val custom = customEndpoint(server)
            val directory = artworkDirectory()
            val target = targetFixture(fixture, "/MP3/Collection/thumb-cover.mp3")
            val group = AlbumArtworkGroup("album:cover", listOf(target))

            rule.setContent {
                val context = LocalContext.current
                EnoToneTheme {
                    Box(Modifier.fillMaxSize()) {
                        TrackArtworkThumbnail(
                            trackId = target.id,
                            artworkGroup = group,
                            repository = remember(context) { ArtworkPreviewRepository(context) },
                            accountEmail = "thumb@example.test",
                            appPassword = password,
                            allowNetwork = true,
                            endpoint = custom,
                        )
                    }
                }
            }
            awaitMaster(directory)
        } finally {
            server.stop(0)
        }
    }

    @Test fun albumTileFetchesArtworkUnderTheConfiguredFolderEndpoint() {
        val fixture = mp3WithPng()
        val server = startServer(fixture)
        try {
            val custom = customEndpoint(server)
            val directory = artworkDirectory()
            val target = targetFixture(fixture, "/MP3/Collection/tile-cover.mp3")
            val group = AlbumArtworkGroup("album:cover", listOf(target))

            rule.setContent {
                val context = LocalContext.current
                EnoToneTheme {
                    Box(Modifier.fillMaxSize()) {
                        AlbumArtworkTile(
                            group = OfflineLibraryGroup(
                                key = "album:cover", name = "Album", subtitle = null,
                                trackIds = setOf(target.id),
                            ),
                            artworkGroup = group,
                            repository = remember(context) { ArtworkPreviewRepository(context) },
                            accountEmail = "tile@example.test",
                            appPassword = password,
                            onOpen = {},
                            endpoint = custom,
                        )
                    }
                }
            }
            awaitMaster(directory)
        } finally {
            server.stop(0)
        }
    }
}
