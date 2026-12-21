package com.somniwave.app.util

import com.somniwave.app.enum_.PredictionStageType
import com.somniwave.app.enum_.PredictionStageType.AWAKE
import com.somniwave.app.enum_.PredictionStageType.N1
import com.somniwave.app.enum_.PredictionStageType.N3
import com.somniwave.app.enum_.PredictionStageType.REM
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class DisplayStageRulesTest {

    private fun night(vararg runs: Pair<PredictionStageType, Int>): List<PredictionStageType> =
        runs.flatMap { (stage, n) -> List(n) { stage } }

    @Test
    fun `입면 후 45분 안의 REM 은 얕은 잠으로 바뀐다`() {
        val stages = night(AWAKE to 10, N1 to 20, REM to 6, N3 to 30, N1 to 10)
        val out = DisplayStageRules.applyToNight(stages)
        assertEquals(stages.size, out.size)
        assertEquals(0, out.count { it == REM })
        assertEquals(stages.count { it == N1 } + 6, out.count { it == N1 })
    }

    @Test
    fun `45분 이후 REM 과 다른 단계는 그대로다`() {
        val stages = night(AWAKE to 4, N1 to 40, N3 to 60, REM to 10, AWAKE to 2)
        assertEquals(stages, DisplayStageRules.applyToNight(stages))
    }

    @Test
    fun `바꿀 것이 없거나 계속 깨어 있으면 원본을 그대로 돌려준다`() {
        val awake = night(AWAKE to 20)
        assertSame(awake, DisplayStageRules.applyToNight(awake))
        val clean = night(N1 to 100, REM to 5)
        assertSame(clean, DisplayStageRules.applyToNight(clean))
    }

    @Test
    fun `측정 중 표시는 같은 단계가 1분 이어져야 바뀐다`() {
        val s = LiveStageStabilizer()
        assertEquals(AWAKE, s.next(N1)) // 한 번은 무시
        assertEquals(N1, s.next(N1)) // 두 번째에 바뀜
        repeat(DisplayStageRules.EARLY_DEEP_EPOCHS) { s.next(N1) } // 입면 직후 10분은 깊은 잠을 보여 주지 않는다
        assertEquals(N1, s.next(N3)) // 30초 튐은 무시
        assertEquals(N1, s.next(N1))
        assertEquals(N1, s.next(N3))
        assertEquals(N3, s.next(N3))
    }

    @Test
    fun `측정 중에도 입면 직후 REM 은 얕은 잠으로 보인다`() {
        val s = LiveStageStabilizer()
        repeat(4) { s.next(N1) }
        repeat(4) { assertEquals(N1, s.next(REM)) }
        // 입면 후 45분이 지나면 REM 이 그대로 보인다.
        repeat(DisplayStageRules.EARLY_REM_EPOCHS) { s.next(N1) }
        s.next(REM)
        assertEquals(REM, s.next(REM))
    }

    @Test
    fun `reset 하면 새 세션처럼 처음부터 센다`() {
        val s = LiveStageStabilizer()
        repeat(200) { s.next(N1) }
        s.reset()
        assertEquals(AWAKE, s.next(REM))
        assertEquals(AWAKE, s.next(AWAKE))
        s.next(REM); assertEquals(N1, s.next(REM)) // 리셋 후 입면 직후라 REM 은 얕은 잠으로
    }

    @Test
    fun `입면 후 10분 안의 깊은 잠은 얕은 잠으로 보인다`() {
        val stages = night(AWAKE to 6, N3 to 10, N1 to 10, N3 to 40)
        val out = DisplayStageRules.applyToNight(stages)
        assertEquals(night(AWAKE to 6, N1 to 20, N3 to 40), out)
    }

    @Test
    fun `5시간 뒤 짧은 깊은 잠 조각만 얕은 잠으로 바뀐다`() {
        val late = DisplayStageRules.LATE_DEEP_START_EPOCHS
        val stages = night(N1 to late, N3 to 6, N1 to 10, N3 to 30, N1 to 4)
        val out = DisplayStageRules.applyToNight(stages)
        assertEquals(night(N1 to late + 16, N3 to 30, N1 to 4), out)
    }

    @Test
    fun `자는 중 30초 각성은 앞 단계로 흡수하고 1분 이상 각성과 기상은 남긴다`() {
        val stages = night(AWAKE to 4, N1 to 30, AWAKE to 1, N1 to 10, AWAKE to 2, N1 to 10, AWAKE to 1)
        val out = DisplayStageRules.applyToNight(stages)
        assertEquals(night(AWAKE to 4, N1 to 41, AWAKE to 2, N1 to 10, AWAKE to 1), out)
    }

    @Test
    fun `측정 중에도 입면 직후 깊은 잠은 얕은 잠으로 보인다`() {
        val s = LiveStageStabilizer()
        s.next(N1)
        repeat(5) { assertEquals(N1, s.next(N3)) }
    }

    @Test
    fun `측정 중 5시간 뒤 깊은 잠은 10분 이어져야 보인다`() {
        val s = LiveStageStabilizer()
        repeat(DisplayStageRules.LATE_DEEP_START_EPOCHS + 1) { s.next(N1) }
        repeat(DisplayStageRules.LATE_DEEP_MIN_EPOCHS - 1) { assertEquals(N1, s.next(N3)) }
        assertEquals(N3, s.next(N3))
    }

    @Test
    fun `45분 이후라도 1분 30초보다 짧은 REM 조각은 얕은 잠으로 바뀐다`() {
        val stages = night(AWAKE to 4, N1 to 100, REM to 2, N1 to 20, REM to 8, N1 to 4)
        val out = DisplayStageRules.applyToNight(stages)
        assertEquals(night(AWAKE to 4, N1 to 122, REM to 8, N1 to 4), out)
    }

    @Test
    fun `30초 각성으로 끊긴 REM 은 이어 붙인 뒤 길이를 잰다`() {
        val stages = night(AWAKE to 4, N1 to 100, REM to 2, AWAKE to 1, REM to 2, N1 to 10)
        val out = DisplayStageRules.applyToNight(stages)
        assertEquals(night(AWAKE to 4, N1 to 100, REM to 5, N1 to 10), out)
    }

    @Test
    fun `한 칸짜리 깊은 잠 섬은 얕은 잠으로 바뀌고 이어진 깊은 잠은 남는다`() {
        val stages = night(AWAKE to 4, N1 to 30, N3 to 1, N1 to 5, N3 to 2, N1 to 10)
        val out = DisplayStageRules.applyToNight(stages)
        assertEquals(night(AWAKE to 4, N1 to 36, N3 to 2, N1 to 10), out)
    }
}
