package de.franzsw.ststutor.settings.domain

data class LanguageOption(
    val code: String,
    val displayName: String,
)

object LanguagePresets {
    val all: List<LanguageOption> = listOf(
        LanguageOption(code = "en", displayName = "English"),
        LanguageOption(code = "hu", displayName = "Hungarian"),
        LanguageOption(code = "es", displayName = "Spanish"),
        LanguageOption(code = "fr", displayName = "French"),
        LanguageOption(code = "de", displayName = "German"),
    )

    fun findByCodeOrName(value: String): LanguageOption? {
        val normalized = value.trim()
        return all.firstOrNull {
            it.code.equals(normalized, ignoreCase = true) ||
                it.displayName.equals(normalized, ignoreCase = true)
        }
    }
}
