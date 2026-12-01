package app.enotone.android

import java.util.Locale

/** What the user may type into the login field for a provider (ADR-0106). */
enum class AccountKind {
    /** Только адрес почты. */
    EMAIL,

    /** Логин Яндекс.ID или адрес почты — оба допустимы. */
    LOGIN_OR_EMAIL,
}

/**
 * Второй (и последующие) WebDAV-провайдер (ADR-0106, фаза B).
 *
 * [origin] — единственное место, где для провайдера задан адрес WebDAV: UI только
 * выбирает значение, а [SourceEndpoint] собирается из него. [accountKind] говорит
 * форме входа, требуется ли `@` в идентификаторе.
 */
enum class CloudProvider(val origin: String, val accountKind: AccountKind) {
    MAILRU("https://webdav.cloud.mail.ru", AccountKind.EMAIL),
    YANDEX("https://webdav.yandex.ru", AccountKind.LOGIN_OR_EMAIL),
    ;

    companion object {
        /** Источник по умолчанию: историческая медиатека Cloud.Mail.ru. */
        val DEFAULT: CloudProvider = MAILRU

        /** Провайдер по адресу WebDAV; хвостовой слэш не делает адрес чужим. */
        fun fromOrigin(origin: String): CloudProvider? {
            val normalized = origin.trim().trimEnd('/')
            return entries.firstOrNull { it.origin == normalized }
        }
    }
}

/**
 * Правило нормализации идентификатора входа (ADR-0106): без него логин Яндекса
 * без `@` не мог бы стать ключом аккаунта. Ключ аккаунта — хэш [normalize].
 */
object AccountIdentifier {
    /**
     * Обрезает пробелы по краям, затем отклоняет пустое значение, `:` (разделитель
     * Basic auth) и любые внутренние пробельные/управляющие символы. `@` не обязателен.
     */
    fun normalizedOrNull(raw: String): String? {
        val trimmed = raw.trim()
        val valid = trimmed.isNotEmpty() &&
            trimmed.none { it == ':' || it.isWhitespace() || it.isISOControl() }
        return if (valid) trimmed.lowercase(Locale.ROOT) else null
    }

    fun isValid(raw: String): Boolean = normalizedOrNull(raw) != null

    /** Как [normalizedOrNull], но недопустимый идентификатор — это ошибка вызывающего. */
    fun normalize(raw: String): String =
        normalizedOrNull(raw) ?: throw IllegalArgumentException("Invalid account identifier")

    /**
     * Ключ аккаунта с обратной совместимостью: значение с `@` нормализуется ровно так,
     * как историческое правило (`trim().lowercase(Locale.ROOT)`) — без дополнительных
     * запретов, иначе ранее сохранённые ключи перестали бы совпадать. Без `@` действует
     * строгая норма [normalizedOrNull], чтобы новые логины не принимали мусор.
     */
    fun accountKeySourceOrNull(raw: String): String? {
        val trimmed = raw.trim()
        return when {
            trimmed.isEmpty() -> null
            trimmed.contains('@') -> trimmed.lowercase(Locale.ROOT)
            else -> normalizedOrNull(trimmed)
        }
    }

    /** Как [accountKeySourceOrNull], но недопустимый ключ — это ошибка вызывающего. */
    fun normalizeAccountKey(raw: String): String =
        accountKeySourceOrNull(raw) ?: throw IllegalArgumentException("Invalid account identifier")
}
