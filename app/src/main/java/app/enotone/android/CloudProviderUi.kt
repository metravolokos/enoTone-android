package app.enotone.android

import androidx.annotation.StringRes

/** Подпись провайдера в настройках; логотип пока отсутствует в design/ (design-needed). */
@StringRes
internal fun CloudProvider.labelRes(): Int = when (this) {
    CloudProvider.MAILRU -> R.string.provider_mailru
    CloudProvider.YANDEX -> R.string.provider_yandex
}
