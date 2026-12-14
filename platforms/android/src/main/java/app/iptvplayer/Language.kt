package app.iptvplayer

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale
import org.json.JSONArray

/*
 * UI-022: the interface language, independent of the metadata language. Android 13+ uses the platform's per-app
 * language (it also shows in the system's app settings; the manifest takes it as a configuration change, so nothing
 * restarts). Older versions use the localized activity context and the website language.
 */

/** What Настройки offer; "" = the system's language (English when the system's isn't translated). */
fun supportedLanguages(ctx: Context): List<String> {
    val languages = JSONArray(ctx.assets.open("locales/languages.json").bufferedReader().use { it.readText() })
    return listOf("") + (0 until languages.length()).map { languages.getJSONObject(it).getString("code") }
}

/** Android 13+: makes [tag] the app's language. Older versions use the website language. */
fun applyLanguage(ctx: Context, tag: String) {
    if (Build.VERSION.SDK_INT < 33) return
    val lm = ctx.getSystemService(LocaleManager::class.java)
    val want = LocaleList.forLanguageTags(tag)
    if (lm.applicationLocales != want) lm.applicationLocales = want
}

/** Android 13+: the language set for the app (maybe in the system's settings), "" = the system's; null before 13. */
fun platformLanguage(ctx: Context): String? {
    if (Build.VERSION.SDK_INT < 33) return null
    val tag = ctx.getSystemService(LocaleManager::class.java).applicationLocales.get(0)?.toLanguageTag().orEmpty()
    return languageFromRegistry(tag, supportedLanguages(ctx))
}

internal fun languageFromRegistry(tag: String, languages: List<String>): String =
    languages.firstOrNull { it.equals(tag, ignoreCase = true) }
        ?: languages.firstOrNull { it.equals(tag.substringBefore('-'), ignoreCase = true) }.orEmpty()

private fun firstLocale(c: Configuration): Locale =
    if (Build.VERSION.SDK_INT >= 24) c.locales[0] else @Suppress("DEPRECATION") c.locale

fun systemLanguageTag(): String = firstLocale(Resources.getSystem().configuration).toLanguageTag()

/** Resources in [tag] ("" = the system's), for a text shown just as the language changes. */
fun Context.inLanguage(tag: String): Context {
    val locale = if (tag.isEmpty()) firstLocale(Resources.getSystem().configuration) else Locale.forLanguageTag(tag)
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocale(locale) })
}
