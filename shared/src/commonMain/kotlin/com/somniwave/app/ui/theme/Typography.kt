package com.somniwave.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.pretendard_bold
import com.somniwave.app.resources.pretendard_regular
import org.jetbrains.compose.resources.Font

/** Compose 리소스의 Pretendard 글꼴 패밀리. */
@Composable
fun rememberPretendard(): FontFamily {
    val regular = Font(Res.font.pretendard_regular, FontWeight.Normal)
    val bold    = Font(Res.font.pretendard_bold,    FontWeight.Bold)
    return remember { FontFamily(regular, bold) }
}

/**
 * 텍스트 위계 4단계 (크기 - 행간 - 굵기). 화면 코드는 이 넷만 쓰고 굵기를 덮어쓰지 않는다.
 * - display: 36sp - 44sp - Bold
 * - title: 22sp - 28sp - Bold (글꼴 파일이 Regular·Bold 뿐이라 SemiBold 대신 Bold)
 * - body: 14sp - 20sp - Regular
 * - caption: 12sp - 16sp - Regular
 */
@Composable
fun sleepTypography(): Typography {
    val fontFamily = rememberPretendard()
    return remember(fontFamily) { sleepTypography(fontFamily) }
}

/**
 * 글꼴만 받아 만드는 순수 버전(단위 테스트용).
 *
 * M3 컴포넌트가 직접 쓰는 슬롯(bodyLarge·bodySmall·labelLarge·labelMedium)도 모두 sp 로 채운다.
 * OutlinedTextField 라벨은 포커스 애니메이션 때 bodyLarge 와 bodySmall 을 lerp 하는데, 한쪽이 M3 기본값이면
 * letterSpacing 단위(Em/Sp)가 섞여 "Cannot perform operation for Em and Sp" 로 앱이 죽는다(Crashlytics 12-09).
 */
fun sleepTypography(fontFamily: FontFamily): Typography {
    val displayStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = 28.sp,               // 핵심 숫자·화면 대표 수치
        fontWeight = FontWeight.Bold,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"    // 시간/점수 숫자 흔들림 방지
    )
    val titleStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = 20.sp,               // 화면·섹션·카드 제목
        fontWeight = FontWeight.Bold,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    )
    val bodyStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = 16.sp,               // 본문 텍스트
        fontWeight = FontWeight.Normal,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp
    )
    val captionStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = 12.sp,               // 보조 안내 및 차트 라벨
        fontWeight = FontWeight.Normal,
        lineHeight = 18.sp,
        letterSpacing = (0.2).sp
    )
    val base = Typography()
    return Typography(
        displayLarge = displayStyle,
        displayMedium = base.displayMedium.withSpTracking(),
        displaySmall = base.displaySmall.withSpTracking(),
        headlineLarge = base.headlineLarge.withSpTracking(),
        headlineMedium = base.headlineMedium.withSpTracking(),
        headlineSmall = base.headlineSmall.withSpTracking(),
        titleLarge = titleStyle,
        titleMedium = base.titleMedium.withSpTracking(),
        titleSmall = base.titleSmall.withSpTracking(),
        bodyLarge = bodyStyle,
        bodyMedium = bodyStyle,
        bodySmall = captionStyle,
        labelLarge = base.labelLarge.withSpTracking(),
        labelMedium = captionStyle,
        labelSmall = captionStyle,
    )
}

/** M3 기본 슬롯은 모양을 그대로 두고, letterSpacing 이 Em 이면 같은 값의 sp 로만 바꾼다(글자 크기 기준 환산). */
private fun TextStyle.withSpTracking(): TextStyle =
    if (letterSpacing.isEm && fontSize.isSp) copy(letterSpacing = (letterSpacing.value * fontSize.value).sp) else this

val Typography.display: TextStyle       get() = displayLarge
val Typography.title: TextStyle         get() = titleLarge
val Typography.body: TextStyle          get() = bodyMedium
val Typography.caption: TextStyle       get() = labelSmall
