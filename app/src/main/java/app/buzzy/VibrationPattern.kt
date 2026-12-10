package app.buzzy

data class PatternStep(
    val intensity: Float,
    val durationMillis: Long,
)

enum class PatternId(val title: String, val description: String) {
    OFF("Off", "Do not react to notifications"),
    PULSE("Pulse", "Short, evenly spaced pulses"),
    EARTHQUAKE("Earthquake", "An irregular, rolling sequence"),
}

object PatternCatalog {
    private val patterns = mapOf(
        PatternId.PULSE to listOf(
            PatternStep(0.75f, 260),
            PatternStep(0f, 180),
            PatternStep(0.75f, 260),
            PatternStep(0f, 180),
            PatternStep(0.75f, 260),
            PatternStep(0f, 180),
            PatternStep(0.75f, 260),
            PatternStep(0f, 180),
        ),
        PatternId.EARTHQUAKE to listOf(
            PatternStep(0.9f, 120),
            PatternStep(0.18f, 90),
            PatternStep(0.72f, 140),
            PatternStep(0f, 180),
            PatternStep(0.82f, 110),
            PatternStep(0.24f, 90),
            PatternStep(0.68f, 150),
            PatternStep(0f, 200),
            PatternStep(0.9f, 120),
            PatternStep(0.16f, 90),
            PatternStep(0.75f, 140),
            PatternStep(0f, 180),
        ),
    )

    fun steps(pattern: PatternId): List<PatternStep> = patterns[pattern].orEmpty()

    fun totalDurationMillis(pattern: PatternId): Long =
        steps(pattern).sumOf(PatternStep::durationMillis)
}