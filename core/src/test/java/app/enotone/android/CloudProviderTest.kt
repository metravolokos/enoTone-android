package app.enotone.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudProviderTest {
    @Test fun knownOriginsResolveToTheirProviderAndTolerateTrailingSlash() {
        assertEquals(CloudProvider.MAILRU, CloudProvider.fromOrigin("https://webdav.cloud.mail.ru"))
        assertEquals(CloudProvider.YANDEX, CloudProvider.fromOrigin("https://webdav.yandex.ru/"))
        assertEquals(CloudProvider.YANDEX, CloudProvider.fromOrigin(" https://webdav.yandex.ru "))
        assertNull(CloudProvider.fromOrigin("https://example.invalid"))
        assertEquals(CloudProvider.MAILRU, CloudProvider.DEFAULT)
        assertEquals("https://webdav.yandex.ru", CloudProvider.YANDEX.origin)
        assertEquals(AccountKind.LOGIN_OR_EMAIL, CloudProvider.YANDEX.accountKind)
        assertEquals(AccountKind.EMAIL, CloudProvider.MAILRU.accountKind)
    }

    @Test fun providerOriginsAreValidSourceEndpoints() {
        for (provider in CloudProvider.entries) {
            SourceEndpoint(provider.origin, "/Music")
        }
    }

    @Test fun loginWithoutAtEmailAndUnicodeAreNormalized() {
        assertEquals("listener", AccountIdentifier.normalize(" Listener "))
        assertEquals("listener@yandex.ru", AccountIdentifier.normalize("LISTENER@Yandex.RU"))
        assertEquals("пример", AccountIdentifier.normalize("ПРИМЕР"))
        assertTrue(AccountIdentifier.isValid("listener"))
        assertTrue(AccountIdentifier.isValid("listener@yandex.ru"))
        assertEquals(
            AccountIdentifier.normalize("listener@yandex.ru"),
            AccountIdentifier.normalize("  Listener@Yandex.ru  "),
        )
    }

    @Test fun blankWhitespaceColonAndControlCharactersAreRejected() {
        for (invalid in listOf("", "   ", "two words", "a:b", "line\nbreak", "tab\there", "\u0007bell")) {
            assertNull("'$invalid' must be rejected", AccountIdentifier.normalizedOrNull(invalid))
            assertFalse(AccountIdentifier.isValid(invalid))
            assertThrows(IllegalArgumentException::class.java) {
                AccountIdentifier.normalize(invalid)
            }
        }
        assertTrue('@' !in AccountIdentifier.normalize("listener"))
    }

    @Test fun accountKeyKeepsTheHistoricAtValueRuleWhileStrictValidationStays() {
        // Историческое правило принимало любую строку с `@` (trim + lowercase), включая
        // пробелы и `:`: иначе ранее сохранённые ключи перестали бы совпадать.
        assertEquals("odd name@example.test", AccountIdentifier.normalizeAccountKey(" Odd Name@Example.Test "))
        assertEquals("a:b@example.test", AccountIdentifier.normalizeAccountKey("a:b@example.test"))
        assertNull(AccountIdentifier.normalizedOrNull("odd name@example.test"))
        assertNull(AccountIdentifier.normalizedOrNull("a:b@example.test"))
        assertThrows(IllegalArgumentException::class.java) {
            AccountIdentifier.normalize("odd name@example.test")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AccountIdentifier.normalize("a:b@example.test")
        }
    }
}
