package com.local.notiguard

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

enum class Lang(val code: String, val label: String, val displayName: String) {
    VI("vi", "VI", "Tiếng Việt"),
    EN("en", "EN", "English"),
    ZH_CN("zh-CN", "中", "简体中文");

    companion object {
        fun fromLocale(locale: Locale): Lang = when (locale.language) {
            "vi" -> VI
            "zh" -> ZH_CN
            else -> EN
        }
    }
}

/**
 * In-app language, switchable at runtime without recreating the activity.
 *
 * The selected language is Compose snapshot state; texts resolve through an application-scoped
 * configuration context rather than the system locale, including ViewModel and service messages.
 * A saved language takes precedence over the system locale.
 */
object I18n {
    var lang by mutableStateOf(Lang.EN)
        private set

    private lateinit var localizedContexts: Map<Lang, Context>

    fun init(context: Context) {
        val appContext = context.applicationContext
        localizedContexts = Lang.entries.associateWith { language ->
            val config = Configuration(appContext.resources.configuration)
            config.setLocale(Locale.forLanguageTag(language.code))
            appContext.createConfigurationContext(config)
        }
        val saved = prefs(context).getString(KEY_LANG, null)
        lang = Lang.entries.firstOrNull { it.code == saved }
            ?: Lang.fromLocale(Locale.getDefault())
    }

    fun set(context: Context, value: Lang) {
        lang = value
        prefs(context).edit().putString(KEY_LANG, value.code).apply()
    }

    fun text(@StringRes id: Int, vararg args: Any?): String {
        val resources = localizedContexts.getValue(lang).resources
        return if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("notiguard_ui", Context.MODE_PRIVATE)

    private const val KEY_LANG = "lang"
}

fun tr(@StringRes id: Int, vararg args: Any?): String = I18n.text(id, *args)

/** Catalog text is resolved when shown, so it follows [I18n.lang]. */
data class Txt(@StringRes val id: Int) {
    val text get() = tr(id)
    override fun toString() = text
}
