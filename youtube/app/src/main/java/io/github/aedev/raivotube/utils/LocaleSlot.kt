package io.github.aedev.raivotube.utils

import java.util.Locale

internal class LocaleSlot<T : Any>(
    private val create: (Locale) -> T,
) {
    private var locale: Locale? = null
    private var value: T? = null

    @Synchronized
    fun <R> use(
        locale: Locale,
        block: (T) -> R,
    ): R {
        val current =
            value?.takeIf { this.locale == locale } ?: create(locale).also {
                this.locale = locale
                value = it
            }
        return block(current)
    }
}
