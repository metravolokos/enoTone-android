package app.enotone.library

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/**
 * Explicit performer-name matching for the `ArtistCover` folder (ADR-0107).
 * NFC + trimming + case-insensitive. Characters forbidden in file names are
 * also tried as `_`. Composite names ("A & B", "A feat. B") stay one string:
 * never split into participants.
 */
object ArtistCoverNames {
    private const val MAX_FIELD_CHARS = 512
    private const val BYTE_MASK = 0xFF
    private const val HIGH_NIBBLE_SHIFT = 4
    private const val LOW_NIBBLE_MASK = 0x0F
    private val FORBIDDEN = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
    private val FORBIDDEN_SET = FORBIDDEN.toSet()

    /** NFC, control-character cleanup, trimming, lowercase; null/blank becomes null. */
    fun normalize(raw: String?): String? {
        if (raw == null) return null
        return raw.map { c -> if (c.isISOControl()) ' ' else c }.joinToString("").trim()
            .let { Normalizer.normalize(it, Normalizer.Form.NFC) }
            .take(MAX_FIELD_CHARS)
            .trim()
            .lowercase(Locale.ROOT)
            .takeIf { it.isNotEmpty() }
    }

    /**
     * Normalized lookup candidates in order: the plain name, then (only when the
     * name contains a character forbidden in file names) the `_`-substituted form.
     */
    fun variants(raw: String?): List<String> {
        val normalized = normalize(raw)
        if (normalized == null || normalized.none { it in FORBIDDEN_SET }) {
            return listOfNotNull(normalized)
        }
        val substituted = normalized.map { if (it in FORBIDDEN_SET) '_' else it }.joinToString("")
        return if (substituted == normalized) listOf(normalized) else listOf(normalized, substituted)
    }

    /** Registry key: sha256 of the normalized performer name. */
    fun registryKey(normalized: String): String = sha256(normalized)

    fun registryKeys(raw: String?): List<String> = variants(raw).map(::registryKey)

    /** Performer name from an image file name: the name without its extension. */
    fun artistNameFromFile(fileName: String): String? {
        val trimmed = fileName.trim()
        if (trimmed.isEmpty()) return null
        val base = trimmed.substringBeforeLast('.', trimmed).trim()
        return base.takeIf { it.isNotEmpty() }
    }

    fun containsForbidden(raw: String): Boolean = raw.any { it in FORBIDDEN_SET }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
        val alphabet = "0123456789abcdef"
        return buildString(digest.size * 2) {
            for (byte in digest) {
                val unsigned = byte.toInt() and BYTE_MASK
                append(alphabet[unsigned ushr HIGH_NIBBLE_SHIFT])
                append(alphabet[unsigned and LOW_NIBBLE_MASK])
            }
        }
    }
}
