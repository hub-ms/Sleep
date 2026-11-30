package com.soundsleeper.app.util

import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.ic_music_note
import com.soundsleeper.app.resources.tent_rain_camping
import com.soundsleeper.app.resources.title_alarm_wave
import com.soundsleeper.app.resources.title_tent_rain_camping
import com.soundsleeper.app.resources.title_unknown
import kotlin.test.Test
import kotlin.test.assertEquals

/** [ResourceMapper]의 순수 키-리소스 매핑. 모르는 키는 전부 같은 fallback으로 떨어져야 한다. */
class ResourceMapperTest {

    @Test
    fun `알려진 음악 이미지 키는 해당 드로어블로 매핑된다`() {
        assertEquals(Res.drawable.tent_rain_camping, ResourceMapper.getMusicImageRes("tent_rain_camping"))
    }

    @Test
    fun `모르는 음악 이미지 키는 기본 아이콘으로 떨어진다`() {
        assertEquals(Res.drawable.ic_music_note, ResourceMapper.getMusicImageRes("no-such-track"))
    }

    @Test
    fun `알려진 음악 제목 키는 해당 문자열로 매핑된다`() {
        assertEquals(Res.string.title_tent_rain_camping, ResourceMapper.getMusicTitleRes("tent_rain_camping"))
    }

    @Test
    fun `모르는 음악 제목 키는 title_unknown으로 떨어진다`() {
        assertEquals(Res.string.title_unknown, ResourceMapper.getMusicTitleRes("no-such-track"))
    }

    @Test
    fun `알려진 알람음 키는 해당 문자열로 매핑된다`() {
        assertEquals(Res.string.title_alarm_wave, ResourceMapper.getAlarmTitleRes("wave"))
    }

    @Test
    fun `모르는 알람음 키도 title_unknown으로 떨어진다`() {
        assertEquals(Res.string.title_unknown, ResourceMapper.getAlarmTitleRes("no-such-alarm"))
    }
}
