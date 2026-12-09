package com.somniwave.app.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.russhwolf.settings.MapSettings
import com.somniwave.app.data.auth.LocalProfileStore
import com.somniwave.app.domain.model.Alarm
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.alarm_volume_hint_high
import com.somniwave.app.resources.alarm_volume_hint_max
import com.somniwave.app.resources.alarm_volume_hint_mid
import com.somniwave.app.resources.alarm_volume_hint_very_low
import com.somniwave.app.resources.alarm_volume_hint_vibration_off
import com.somniwave.app.resources.alarm_volume_hint_vibration_on
import com.somniwave.app.ui.alarm.alarmVolumeHints
import com.somniwave.app.ui.component.splitNumberAndUnit
import com.somniwave.app.util.DateTimeUtil.to24TimeString
import com.somniwave.app.util.DateTimeUtil.toLocalDateTime
import com.somniwave.app.util.MemberNumberGenerator
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 12-08 UI/UX 수정에서 화면 밖으로 뺀 규칙들. */
class UiRules1208Test {

    @Test
    fun `볼륨 안내 1줄은 구간별, 2줄은 진동 켜기 안내`() {
        assertEquals(Res.string.alarm_volume_hint_very_low to Res.string.alarm_volume_hint_vibration_off, alarmVolumeHints(10, false))
        assertEquals(Res.string.alarm_volume_hint_very_low, alarmVolumeHints(20, false).first)
        assertEquals(Res.string.alarm_volume_hint_mid, alarmVolumeHints(50, false).first)
        assertEquals(Res.string.alarm_volume_hint_high, alarmVolumeHints(80, false).first)
        assertEquals(Res.string.alarm_volume_hint_max, alarmVolumeHints(100, false).first)
        // 10~100 전 구간에서 2줄은 "진동을 켜주세요"
        (10..100 step 10).forEach { assertEquals(Res.string.alarm_volume_hint_vibration_off, alarmVolumeHints(it, false).second) }
    }

    @Test
    fun `진동을 켜면 음량 줄은 없고 2줄은 진동 끄기 안내`() {
        val (level, vibration) = alarmVolumeHints(0, true)
        assertNull(level)
        assertEquals(Res.string.alarm_volume_hint_vibration_on, vibration)
    }

    @Test
    fun `숫자와 기호는 본문 크기, 단위만 작은 크기`() {
        val unit = TextStyle(fontSize = 16.sp)
        val text = splitNumberAndUnit("7시간 30분", unit)
        assertEquals("7시간 30분", text.text)
        val unitRanges = text.spanStyles.map { text.text.substring(it.start, it.end) }
        assertEquals(listOf("시간", "분"), unitRanges)
        assertTrue(text.spanStyles.all { it.item.fontSize == 16.sp })

        val range = splitNumberAndUnit("23:10 ~ 07:00", unit)
        assertTrue(range.spanStyles.isEmpty(), "시각 범위에는 단위가 없다(~ 포함 본문 크기)")

        val score = splitNumberAndUnit("82점", unit)
        assertEquals(listOf("점"), score.spanStyles.map { score.text.substring(it.start, it.end) })
    }

    @Test
    fun `스마트 알람 시작 시각은 자정을 넘어가도 올바르다`() {
        assertEquals("23:55", (10 - 15).toLocalDateTime().to24TimeString())
        assertEquals("07:00", (7 * 60 + 30 - 30).toLocalDateTime().to24TimeString())
        assertEquals("00:10", 10.toLocalDateTime().to24TimeString())
    }

    @Test
    fun `예전 알람 소리 JSON 에는 vibrate 가 없어도 꺼짐으로 읽힌다`() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true; isLenient = true }
        val old = """{"id":"bird","titleRes":"x","filePath":"files/alarm_bird.ogg","volume":0.6}"""
        val sound = json.decodeFromString(Alarm.Sound.serializer(), old)
        assertFalse(sound.vibrate)
        assertEquals(0.6f, sound.volume)
        val roundTrip = json.decodeFromString(Alarm.Sound.serializer(), json.encodeToString(Alarm.Sound.serializer(), sound.copy(vibrate = true, volume = 0f)))
        assertTrue(roundTrip.vibrate)
    }

    @Test
    fun `게스트 회원번호는 한 번 만들면 그대로이고 서버 규칙을 따른다`() {
        val settings = MapSettings()
        val store = LocalProfileStore(settings)
        val first = store.guestMemberNumber()
        assertTrue(MemberNumberGenerator.isValid(first), first)
        assertEquals(first, store.guestMemberNumber())
        // 로그아웃(회원번호 삭제) 후에도 같은 기기의 게스트 번호는 유지된다.
        store.clearMemberNumber()
        assertEquals(first, LocalProfileStore(settings).guestMemberNumber())
    }
}
