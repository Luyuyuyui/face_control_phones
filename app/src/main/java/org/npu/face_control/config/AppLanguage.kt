package org.npu.face_control.config

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    CHINESE("zh-Hans");

    fun localizedContext(context: Context): Context {
        val config = Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(tag))
        return context.createConfigurationContext(config)
    }

    companion object {
        fun fromTag(tag: String): AppLanguage? = entries.firstOrNull { it.tag == tag }

        fun deviceDefault(context: Context): AppLanguage =
            if (context.resources.configuration.locales[0].language == "zh") CHINESE else ENGLISH
    }
}
