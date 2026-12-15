package app.buzzy

data class PatternAction(
    val atMillis: Long,
    val position: Int,
)

data class PatternSample(
    val atMillis: Long,
    val position: Float,
)

enum class PatternId(val title: String, val description: String) {
    OFF("Off", "Do not react to notifications"),
    PULSE("Pulse", "Crisp, stepped bursts"),
    WAVE("Wave", "A smooth, rolling curve"),
    FIREWORKS("Fireworks", "A burst with stepped decay"),
    EARTHQUAKE("Earthquake", "A jagged rumble with a descending envelope"),
}

object PatternCatalog {
    const val UPDATE_INTERVAL_MILLIS = 50L

    private val patterns = mapOf(
        PatternId.PULSE to listOf(
            PatternAction(0, 0),
            PatternAction(150, 85),
            PatternAction(650, 85),
            PatternAction(720, 0),
            PatternAction(1200, 0),
            PatternAction(1350, 85),
            PatternAction(1850, 85),
            PatternAction(1920, 0),
            PatternAction(2400, 0),
            PatternAction(2550, 85),
            PatternAction(3050, 85),
            PatternAction(3120, 0),
            PatternAction(4000, 0),
        ),
        PatternId.WAVE to listOf(
            PatternAction(0, 35),
            PatternAction(250, 68),
            PatternAction(500, 85),
            PatternAction(750, 68),
            PatternAction(1000, 35),
            PatternAction(1250, 12),
            PatternAction(1500, 5),
            PatternAction(1750, 12),
            PatternAction(2000, 35),
            PatternAction(2250, 68),
            PatternAction(2500, 85),
            PatternAction(2750, 68),
            PatternAction(3000, 35),
            PatternAction(3250, 12),
            PatternAction(3500, 5),
            PatternAction(3750, 12),
            PatternAction(4000, 35),
        ),
        PatternId.FIREWORKS to listOf(
            PatternAction(0, 10),
            PatternAction(250, 55),
            PatternAction(350, 90),
            PatternAction(750, 90),
            PatternAction(820, 50),
            PatternAction(1150, 50),
            PatternAction(1220, 75),
            PatternAction(1550, 75),
            PatternAction(1620, 30),
            PatternAction(1950, 30),
            PatternAction(2050, 10),
            PatternAction(2250, 55),
            PatternAction(2350, 90),
            PatternAction(2750, 90),
            PatternAction(2820, 50),
            PatternAction(3150, 50),
            PatternAction(3220, 75),
            PatternAction(3550, 75),
            PatternAction(3620, 30),
            PatternAction(3920, 30),
            PatternAction(4000, 10),
        ),
        PatternId.EARTHQUAKE to listOf(
            PatternAction(0, 95),
            PatternAction(120, 88),
            PatternAction(240, 92),
            PatternAction(360, 78),
            PatternAction(480, 84),
            PatternAction(620, 68),
            PatternAction(760, 74),
            PatternAction(920, 56),
            PatternAction(1080, 62),
            PatternAction(1260, 46),
            PatternAction(1440, 52),
            PatternAction(1640, 36),
            PatternAction(1840, 42),
            PatternAction(2060, 28),
            PatternAction(2280, 33),
            PatternAction(2520, 20),
            PatternAction(2780, 25),
            PatternAction(3060, 14),
            PatternAction(3360, 18),
            PatternAction(3680, 8),
            PatternAction(4000, 95),
        ),
    )

    fun actions(pattern: PatternId): List<PatternAction> = patterns[pattern].orEmpty()

    fun totalDurationMillis(pattern: PatternId): Long =
        actions(pattern).lastOrNull()?.atMillis ?: 0L

    fun samples(pattern: PatternId): List<PatternSample> {
        val actions = actions(pattern)
        if (actions.isEmpty()) return emptyList()

        return buildList {
            add(PatternSample(actions.first().atMillis, actions.first().position.toFloat()))
            actions.zipWithNext().forEach { (start, end) ->
                val duration = end.atMillis - start.atMillis
                val segmentCount = (duration + UPDATE_INTERVAL_MILLIS - 1) / UPDATE_INTERVAL_MILLIS
                for (segment in 1..segmentCount.toInt()) {
                    val atMillis = start.atMillis + duration * segment / segmentCount
                    add(PatternSample(atMillis, positionAt(pattern, atMillis)))
                }
            }
        }
    }

    fun positionAt(pattern: PatternId, atMillis: Long): Float {
        val actions = actions(pattern)
        if (actions.isEmpty()) return 0f
        if (atMillis <= actions.first().atMillis) return actions.first().position.toFloat()

        for (index in 0 until actions.lastIndex) {
            val start = actions[index]
            val end = actions[index + 1]
            if (atMillis <= end.atMillis) {
                val progress = (atMillis - start.atMillis).toFloat() /
                    (end.atMillis - start.atMillis)
                return start.position + (end.position - start.position) * progress
            }
        }
        return actions.last().position.toFloat()
    }
}