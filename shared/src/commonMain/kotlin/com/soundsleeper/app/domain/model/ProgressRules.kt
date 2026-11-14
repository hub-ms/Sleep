package com.soundsleeper.app.domain.model

/**
 * 밤하늘 별자리 시스템의 수치 규칙. 별은 레벨/XP와 달리 영구 누적이고 줄어들지 않으므로,
 * "지금까지 번 별 총합"만 저장해 두면 "지금 몇 번째 별자리의 몇 번째 별까지 채웠는지"는
 * 매번 [constellationProgressFor]로 파생할 수 있다 — 카탈로그를 나중에 바꿔도 지난 기록이
 * 깨지지 않는다.
 */
object ProgressRules {
    /** 새로 측정된 밤 하루당 별 1개 — 별이 쌓이는 유일한 경로다. */
    const val STARS_PER_TRACKED_NIGHT = 1

    /** 등장 순서대로 도전하는 별자리 목록. 다 쓰면 처음부터 다시 순환한다 — 끝이 없다. */
    val CONSTELLATION_CATALOG: List<ConstellationDefinition> = listOf(
        ConstellationDefinition.CASSIOPEIA,
        ConstellationDefinition.BIG_DIPPER,
        ConstellationDefinition.ORION,
        ConstellationDefinition.CYGNUS,
        ConstellationDefinition.LITTLE_DIPPER,
        ConstellationDefinition.LEO,
    )

    /**
     * [totalStars]로부터 지금 진행 중인 별자리, 그 안에서 채운 별 개수, 지금까지 완성한
     * 별자리 목록(최신이 마지막)을 계산한다. 카탈로그 전체 합(한 바퀴)으로 나눈 나머지를 쓰므로
     * 총 별 개수가 아주 커져도(수년치 기록) 반복 횟수는 카탈로그 개수 단위로만 늘어난다.
     */
    fun constellationProgressFor(totalStars: Int): ConstellationProgress {
        val catalog = CONSTELLATION_CATALOG
        val cycleTotal = catalog.sumOf { it.starCount }
        val completedCycles = if (cycleTotal > 0) totalStars / cycleTotal else 0
        var remaining = totalStars - completedCycles * cycleTotal

        val completed = mutableListOf<CompletedConstellation>()
        repeat(completedCycles) { cycleIndex ->
            catalog.forEach { completed += CompletedConstellation(it, cycleNumber = cycleIndex + 1) }
        }

        var index = 0
        while (true) {
            val definition = catalog[index]
            if (remaining < definition.starCount) {
                return ConstellationProgress(
                    current = definition,
                    starsFilled = remaining,
                    cycleNumber = completedCycles + 1,
                    completed = completed,
                )
            }
            remaining -= definition.starCount
            completed += CompletedConstellation(definition, cycleNumber = completedCycles + 1)
            index++
        }
    }
}
