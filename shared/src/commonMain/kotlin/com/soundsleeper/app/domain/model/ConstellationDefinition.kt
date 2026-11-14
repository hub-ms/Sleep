package com.soundsleeper.app.domain.model

import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.constellation_big_dipper
import com.soundsleeper.app.resources.constellation_cassiopeia
import com.soundsleeper.app.resources.constellation_cygnus
import com.soundsleeper.app.resources.constellation_leo
import com.soundsleeper.app.resources.constellation_little_dipper
import com.soundsleeper.app.resources.constellation_orion
import org.jetbrains.compose.resources.StringResource

/** 별자리 모양을 그릴 때 쓰는 0f..1f 정규화 좌표 — 캔버스 크기에 곱해서 실제 픽셀 위치로 바꾼다. */
data class NormalizedPoint(val x: Float, val y: Float)

/**
 * 밤하늘에 채워 넣는 별자리 하나의 정의.
 *
 * [starPositions]/[connections]는 실제 별자리를 참고해 단순화한 장식용 좌표다 — 천문학적으로
 * 정확한 별자리도가 아니라, "익숙한 모양이 별로 하나씩 채워지는" 느낌을 주기 위한 스타일화다.
 * 별은 [starPositions] 순서대로 채워지고, [connections]의 두 점은 둘 다 채워졌을 때만 선으로 잇는다.
 */
data class ConstellationDefinition(
    val id: String,
    val nameRes: StringResource,
    val starPositions: List<NormalizedPoint>,
    val connections: List<Pair<Int, Int>>,
) {
    val starCount: Int get() = starPositions.size

    companion object {
        val CASSIOPEIA = ConstellationDefinition(
            id = "cassiopeia",
            nameRes = Res.string.constellation_cassiopeia,
            starPositions = listOf(
                NormalizedPoint(0.12f, 0.45f),
                NormalizedPoint(0.30f, 0.75f),
                NormalizedPoint(0.50f, 0.35f),
                NormalizedPoint(0.70f, 0.70f),
                NormalizedPoint(0.88f, 0.40f),
            ),
            connections = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 4),
        )

        val BIG_DIPPER = ConstellationDefinition(
            id = "big_dipper",
            nameRes = Res.string.constellation_big_dipper,
            starPositions = listOf(
                NormalizedPoint(0.10f, 0.25f), // Handle end (Alkaid)
                NormalizedPoint(0.25f, 0.32f),
                NormalizedPoint(0.40f, 0.40f),
                NormalizedPoint(0.55f, 0.50f), // Bowl tail (Merak/Dubhe base)
                NormalizedPoint(0.65f, 0.75f),
                NormalizedPoint(0.90f, 0.70f),
                NormalizedPoint(0.85f, 0.45f),
            ),
            connections = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 4, 4 to 5, 5 to 6, 6 to 3),
        )

        val ORION = ConstellationDefinition(
            id = "orion",
            nameRes = Res.string.constellation_orion,
            starPositions = listOf(
                NormalizedPoint(0.25f, 0.15f), // Betelgeuse
                NormalizedPoint(0.75f, 0.20f), // Bellatrix
                NormalizedPoint(0.40f, 0.50f), // Belt 1
                NormalizedPoint(0.50f, 0.52f), // Belt 2
                NormalizedPoint(0.60f, 0.54f), // Belt 3
                NormalizedPoint(0.20f, 0.85f), // Saiph
                NormalizedPoint(0.80f, 0.88f), // Rigel
            ),
            connections = listOf(0 to 2, 1 to 4, 2 to 3, 3 to 4, 2 to 5, 4 to 6, 0 to 1, 5 to 6),
        )

        val CYGNUS = ConstellationDefinition(
            id = "cygnus",
            nameRes = Res.string.constellation_cygnus,
            starPositions = listOf(
                NormalizedPoint(0.50f, 0.05f),
                NormalizedPoint(0.50f, 0.35f),
                NormalizedPoint(0.50f, 0.65f),
                NormalizedPoint(0.15f, 0.45f),
                NormalizedPoint(0.85f, 0.45f),
                NormalizedPoint(0.50f, 0.95f),
            ),
            connections = listOf(0 to 1, 1 to 2, 2 to 5, 1 to 3, 1 to 4),
        )

        val LITTLE_DIPPER = ConstellationDefinition(
            id = "little_dipper",
            nameRes = Res.string.constellation_little_dipper,
            starPositions = listOf(
                NormalizedPoint(0.20f, 0.80f),
                NormalizedPoint(0.15f, 0.55f),
                NormalizedPoint(0.35f, 0.50f),
                NormalizedPoint(0.40f, 0.75f),
                NormalizedPoint(0.55f, 0.35f),
                NormalizedPoint(0.70f, 0.20f),
                NormalizedPoint(0.85f, 0.10f),
            ),
            connections = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0, 2 to 4, 4 to 5, 5 to 6),
        )

        val LEO = ConstellationDefinition(
            id = "leo",
            nameRes = Res.string.constellation_leo,
            starPositions = listOf(
                NormalizedPoint(0.08f, 0.25f),
                NormalizedPoint(0.05f, 0.45f),
                NormalizedPoint(0.18f, 0.58f),
                NormalizedPoint(0.33f, 0.50f),
                NormalizedPoint(0.50f, 0.35f),
                NormalizedPoint(0.65f, 0.55f),
                NormalizedPoint(0.85f, 0.50f),
                NormalizedPoint(0.90f, 0.70f),
                NormalizedPoint(0.70f, 0.75f),
            ),
            connections = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 4, 4 to 5, 5 to 6, 6 to 7, 7 to 8, 8 to 5),
        )
    }
}

/** [ProgressRules.constellationProgressFor]가 돌려주는, 이미 완성한 별자리 하나. */
data class CompletedConstellation(
    val definition: ConstellationDefinition,
    /** 카탈로그를 몇 번째로 순환하는 중에 완성했는지(1부터 시작) — 갤러리에 "두 번째 오리온자리" 식으로 구분해 보여줄 때 쓴다. */
    val cycleNumber: Int,
)

/** 지금까지 번 별 총합으로부터 파생한 "밤하늘" 상태. */
data class ConstellationProgress(
    val current: ConstellationDefinition,
    val starsFilled: Int,
    val cycleNumber: Int,
    val completed: List<CompletedConstellation>,
)
