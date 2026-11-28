package de.franzsw.ststutor.settings.domain

enum class CefrLevel(
    val code: String,
    val label: String,
) {
    A1(code = "A1", label = "Beginner"),
    A2(code = "A2", label = "Elementary"),
    B1(code = "B1", label = "Intermediate"),
    B2(code = "B2", label = "Upper Intermediate"),
    C1(code = "C1", label = "Advanced"),
    C2(code = "C2", label = "Proficient"),
    ;

    companion object {
        fun fromCode(code: String?): CefrLevel =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: B1
    }
}
