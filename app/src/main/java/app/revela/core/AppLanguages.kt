package app.revela.core

import java.util.Locale

/**
 * Idiomas en los que esta traducida la app (#499), en el orden del selector de Ajustes.
 *
 * La clave es la etiqueta BCP 47 que se guarda en [AppSettings.language] ("es" y "en" son
 * las de siempre, asi que un ajuste viejo sigue valiendo). El nombre va en su propio idioma
 * y no se traduce: quien no entiende la app en el idioma actual tiene que reconocer el suyo.
 *
 * Si se anade uno: su carpeta `values-*`, una linea en `res/xml/locales_config.xml` y otra
 * aqui. TranslationsTest comprueba que las tres listas coinciden.
 */
object AppLanguages {

    val all: List<Pair<String, String>> = listOf(
        "en" to "English",
        "es" to "Español",
        "de" to "Deutsch",
        "fr" to "Français",
        "it" to "Italiano",
        "pt-BR" to "Português (Brasil)",
        "ca" to "Català",
        "nl" to "Nederlands",
        "pl" to "Polski",
        "ru" to "Русский",
        "uk" to "Українська",
        "tr" to "Türkçe",
        "ja" to "日本語",
        "zh-CN" to "简体中文",
        "ko" to "한국어",
        "id" to "Bahasa Indonesia",
    )

    val tags: List<String> get() = all.map { it.first }

    /**
     * El Locale de [tag]. `Locale(tag)` no sirve: con "pt-BR" o "zh-CN" crea un idioma
     * llamado asi, sin region, y Android no encuentra `values-pt-rBR` ni `values-zh-rCN`.
     */
    fun locale(tag: String): Locale = Locale.forLanguageTag(tag)
}
