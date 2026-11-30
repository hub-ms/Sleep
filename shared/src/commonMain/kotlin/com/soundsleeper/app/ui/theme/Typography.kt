package com.soundsleeper.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.pretendard_bold
import com.soundsleeper.app.resources.pretendard_regular
import org.jetbrains.compose.resources.Font

/** Compose 리소스의 Pretendard 글꼴 패밀리. */
@Composable
fun rememberPretendard(): FontFamily {
    val regular = Font(Res.font.pretendard_regular, FontWeight.Normal)
    val bold    = Font(Res.font.pretendard_bold,    FontWeight.Bold)
    return remember { FontFamily(regular, bold) }
}

/**
 * 텍스트 계층 3단계(title/body/caption) — 🎨 UI/UX 개편 지정값.
 *
 * 예전에는 titleLarge/bodyLarge/bodyMedium/labelSmall 4단계였다. 화면 코드가 쓰는
 * [sectionTitle]/[bodyHighlight]/[bodyText]/[caption] 이름은 호출부 수십 곳을 한 번에
 * 바꾸지 않으려고 그대로 두되, bodyHighlight·bodyText 둘 다 같은 "body" 스타일을
 * 가리키게 합쳐 실질적으로 3단계가 되도록 했다(크기 차이가 필요하면 호출부가
 * fontWeight만 얹는다 — 기존에도 그렇게 쓰는 곳이 많았다).
 */
@Composable
fun sleepTypography(): Typography {
    val fontFamily = rememberPretendard()
    return remember(fontFamily) {
        val titleStyle = TextStyle(
            fontFamily = fontFamily,
            fontSize = 24.sp,          // 지정 범위 22~26sp 중간값
            fontWeight = FontWeight.Bold,
            lineHeight = 33.6.sp,      // 140%
            letterSpacing = (-0.02).em // -2%
        )
        val bodyStyle = TextStyle(
            fontFamily = fontFamily,
            fontSize = 16.sp,          // 지정 범위 15~16sp 중 상한(기존 bodyLarge와 맞춤)
            fontWeight = FontWeight.Medium,
            lineHeight = 25.6.sp,      // 160%
            letterSpacing = 0.02.em    // +2%
        )
        val captionStyle = TextStyle(
            fontFamily = fontFamily,
            fontSize = 12.sp,          // 지정 범위 11~12sp 중 상한
            fontWeight = FontWeight.Medium,
            lineHeight = 15.6.sp,      // 130%
    letterSpacing = 0.04.em    // +4%
        )
        Typography(
            titleLarge = titleStyle,
            bodyLarge = bodyStyle,
            bodyMedium = bodyStyle,
            labelSmall = captionStyle
        )
    }
}

val Typography.sectionTitle: TextStyle  get() = titleLarge
val Typography.bodyHighlight: TextStyle get() = bodyLarge
val Typography.bodyText: TextStyle      get() = bodyMedium
val Typography.caption: TextStyle       get() = labelSmall
