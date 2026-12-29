package com.aura.ai.core.i18n

/**
 * The interface languages Odin ships. Adding one (e.g. Japanese) means: one entry here, one
 * `tools/i18n/<code>.txt` + `LANGS` entry in tools/gen_strings.py, and `locales_config.xml` / `localeFilters`.
 * [nativeName] is always written in the language's own script so it is readable by someone who cannot read English.
 */
data class AppLanguage(
    /** BCP-47 tag handed to AppCompatDelegate.setApplicationLocales. */
    val tag: String,
    val nativeName: String,
    val englishName: String,
    val rtl: Boolean,
    /** A short greeting in that language, used for the picker's direction preview. */
    val sample: String,
) { val code: String get() = tag.substringBefore('-') }

object AppLanguages {
    val all: List<AppLanguage> = listOf(
        AppLanguage("fa", "فارسی", "Persian", true, "سلام! به آئورا خوش آمدید."),
        AppLanguage("en", "English", "English", false, "Hello! Welcome to AURA."),
        AppLanguage("ru", "Русский", "Russian", false, "Здравствуйте! Добро пожаловать в AURA."),
        AppLanguage("zh-CN", "简体中文", "Chinese (Simplified)", false, "你好！欢迎使用 AURA。"),
        AppLanguage("fr", "Français", "French", false, "Bonjour ! Bienvenue sur AURA."),
        AppLanguage("ar", "العربية", "Arabic", true, "مرحبًا! أهلًا بك في AURA."),
    )
    val default: AppLanguage = all.first { it.code == "en" }

    private val RTL_CODES = setOf("fa", "ar", "he", "ur", "ps", "ckb")
    fun isRtl(languageCode: String): Boolean = languageCode.substringBefore('-').lowercase() in RTL_CODES

    /** Finds the supported language for any BCP-47 tag ("zh-Hans-CN", "fr_CA", "ar-EG"); null when unsupported. */
    fun find(tag: String): AppLanguage? {
        val code = tag.trim().replace('_', '-').substringBefore('-').lowercase()
        return all.firstOrNull { it.code == code }
    }

    /**
     * The language the UI is actually in. [appLocaleTags] is AppCompatDelegate.getApplicationLocales().toLanguageTags()
     * ("" = follow the system); [deviceLanguage] is the system language code. Unsupported system languages fall back to English.
     */
    fun resolve(appLocaleTags: String, deviceLanguage: String): AppLanguage {
        val first = appLocaleTags.split(',').map { it.trim() }.firstOrNull { it.isNotEmpty() }
        return (first?.let(::find)) ?: find(deviceLanguage) ?: default
    }
}
