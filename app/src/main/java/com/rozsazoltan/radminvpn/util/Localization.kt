package com.rozsazoltan.radminvpn.util

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Returns a context with the selected app language, or [context] for the system language. */
fun localizedContext(context: Context, language: String): Context {
    if (language == "system") return context
    val locale = if (language == "zh") Locale.SIMPLIFIED_CHINESE else Locale(language)
    val configuration = Configuration(context.resources.configuration).apply { setLocale(locale) }
    return context.createConfigurationContext(configuration)
}
