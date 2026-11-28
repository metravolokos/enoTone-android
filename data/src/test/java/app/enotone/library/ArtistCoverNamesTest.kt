package app.enotone.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistCoverNamesTest {
    @Test fun normalizesNfcCaseAndEdgeWhitespace() {
        assertEquals("ёж", ArtistCoverNames.normalize("  Ёж  "))
        // "e" + combining acute accent becomes one NFC character.
        assertEquals("é", ArtistCoverNames.normalize(" E\u0301 "))
        assertEquals("band", ArtistCoverNames.normalize("BAND"))
    }

    @Test fun nullAndBlankProduceNoKey() {
        assertNull(ArtistCoverNames.normalize(null))
        assertNull(ArtistCoverNames.normalize("   "))
        assertTrue(ArtistCoverNames.registryKeys(null).isEmpty())
        assertTrue(ArtistCoverNames.registryKeys("  ").isEmpty())
    }

    @Test fun forbiddenCharactersGetAnUnderscoreVariant() {
        assertEquals(
            listOf("ac/dc", "ac_dc"),
            ArtistCoverNames.variants("AC/DC"),
        )
        assertEquals(
            listOf("a:b*c?", "a_b_c_"),
            ArtistCoverNames.variants("A:B*C?"),
        )
    }

    @Test fun namesWithoutForbiddenCharactersHaveOneCandidate() {
        assertEquals(listOf("a & b"), ArtistCoverNames.variants("A & B"))
        assertEquals(listOf("a feat. b"), ArtistCoverNames.variants("A feat. B"))
    }

    @Test fun registryKeyIsStableAndCaseInsensitive() {
        val first = ArtistCoverNames.registryKeys("Band").single()
        val second = ArtistCoverNames.registryKeys("  bAnD ").single()
        assertEquals(first, second)
        assertTrue(first.matches(Regex("[0-9a-f]{64}")))
    }

    @Test fun fileNamesLoseOnlyTheirExtension() {
        assertEquals("Mr. Bungle", ArtistCoverNames.artistNameFromFile("Mr. Bungle.jpg"))
        assertEquals("Band", ArtistCoverNames.artistNameFromFile("Band.PNG"))
        assertNull(ArtistCoverNames.artistNameFromFile("   "))
    }
}
