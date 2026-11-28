package app.enotone.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

class AccountKeyTest {
    @Test fun nonEmailLoginIsAcceptedAndCaseInsensitive() {
        assertEquals(
            LibrarySnapshotPlanner.accountKey("Listener"),
            LibrarySnapshotPlanner.accountKey("  listener "),
        )
        assertNotEquals(
            LibrarySnapshotPlanner.accountKey("listener"),
            LibrarySnapshotPlanner.accountKey("other_login"),
        )
    }

    @Test fun normalizedEmailProducesTheHistoricKey() {
        // Нормализация не изменилась: trim + lowercase дают тот же ключ, что и раньше.
        assertEquals(
            LibrarySnapshotPlanner.accountKey("Example@Mail.test"),
            LibrarySnapshotPlanner.accountKey("  EXAMPLE@mail.test "),
        )
        // Независимый вектор: исторический алгоритм переписан здесь заново, без вызова
        // AccountIdentifier, чтобы равенство ключей не проверялось через тот же код.
        assertEquals(
            historicAccountKey("Example@Mail.test"),
            LibrarySnapshotPlanner.accountKey("Example@Mail.test"),
        )
        assertEquals(
            historicAccountKey("  Odd Name@Example.Test "),
            LibrarySnapshotPlanner.accountKey("Odd Name@Example.Test"),
        )
    }

    @Test fun legacyOddValueWithAtIsStillAccepted() {
        // Историческое правило принимало любое значение с `@`; ключ должен совпадать.
        assertEquals(
            historicAccountKey("odd name@example.test"),
            LibrarySnapshotPlanner.accountKey("odd name@example.test"),
        )
        assertNotEquals(
            LibrarySnapshotPlanner.accountKey("odd name@example.test"),
            LibrarySnapshotPlanner.accountKey("oddname@example.test"),
        )
    }

    @Test fun blankWhitespaceAndColonAreRejected() {
        for (invalid in listOf("", "   ", "two words", "login:password")) {
            assertThrows("'$invalid' must be rejected", IllegalArgumentException::class.java) {
                LibrarySnapshotPlanner.accountKey(invalid)
            }
        }
    }

    /** Историческое правило: SHA-256 от `trim().lowercase(Locale.ROOT)`. */
    private fun historicAccountKey(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.trim().lowercase(Locale.ROOT).toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
