package com.magma.player.locale

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

internal object MagmaLocales {
    val choices = listOf("", "it", "en", "es")

    fun selection(context: Context): String =
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales[0]?.language.orEmpty()
        } else preferences(context).getString("language", "").orEmpty()

    fun select(context: Context, language: String) {
        require(language in choices)
        preferences(context).edit().putString("language", language).apply()
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language)
        }
    }

    fun apply(context: Context): Context {
        val language = selection(context)
        if (language.isEmpty()) return context
        val locale = Locale.forLanguageTag(language)
        return context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocales(LocaleList(locale))
        })
    }

    private fun preferences(context: Context) = context.getSharedPreferences("magma-language", Context.MODE_PRIVATE)
}

