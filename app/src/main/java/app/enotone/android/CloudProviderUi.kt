package app.enotone.android

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/** Подпись провайдера для доступности и служебных строк. */
@StringRes
internal fun CloudProvider.labelRes(): Int = when (this) {
    CloudProvider.MAILRU -> R.string.provider_mailru
    CloudProvider.YANDEX -> R.string.provider_yandex
}

/** Логотип для карточки «Облако»; источник — design/assets/providers. */
@DrawableRes
internal fun CloudProvider.logoRes(): Int = when (this) {
    CloudProvider.MAILRU -> R.drawable.provider_mailru
    CloudProvider.YANDEX -> R.drawable.provider_yandex
}

/** Внутренняя заливка облака (чуть светлее/темнее фона); у тарелки свои оттенки. */
@DrawableRes
internal fun CloudProvider.logoFillRes(): Int? = when (this) {
    CloudProvider.MAILRU -> R.drawable.provider_mailru_fill
    CloudProvider.YANDEX -> null
}
