package com.somniwave.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.lerp
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Crashlytics 12-09 "Cannot perform operation for Em and Sp" 회귀 방지.
 * OutlinedTextField 라벨은 포커스 애니메이션에서 bodyLarge ↔ bodySmall 을 lerp 한다.
 * 슬롯 사이에 Em 과 Sp 가 섞여 있으면 그 순간 앱이 죽는다.
 */
class SleepTypographyTest {

    private val typography = sleepTypography(FontFamily.Default)

    private fun Typography.allStyles(): Map<String, TextStyle> = mapOf(
        "displayLarge" to displayLarge, "displayMedium" to displayMedium, "displaySmall" to displaySmall,
        "headlineLarge" to headlineLarge, "headlineMedium" to headlineMedium, "headlineSmall" to headlineSmall,
        "titleLarge" to titleLarge, "titleMedium" to titleMedium, "titleSmall" to titleSmall,
        "bodyLarge" to bodyLarge, "bodyMedium" to bodyMedium, "bodySmall" to bodySmall,
        "labelLarge" to labelLarge, "labelMedium" to labelMedium, "labelSmall" to labelSmall,
    )

    @Test
    fun `모든 슬롯의 letterSpacing 은 sp 다`() {
        val bad = typography.allStyles().filterValues { !it.letterSpacing.isSp }.keys
        assertTrue(bad.isEmpty(), "sp 가 아닌 letterSpacing: $bad")
    }

    @Test
    fun `텍스트필드 라벨 애니메이션 lerp 가 예외 없이 계산된다`() {
        // M3 TextFieldImpl 의 decoratedLabel 과 같은 조합. 예외가 나면 테스트가 실패한다.
        listOf(0f, 0.5f, 1f).forEach { f -> lerp(typography.bodyLarge, typography.bodySmall, f) }
    }

    @Test
    fun `어떤 두 슬롯을 lerp 해도 예외가 없다`() {
        val styles = typography.allStyles().values.toList()
        for (a in styles) for (b in styles) lerp(a, b, 0.5f)
    }
}
