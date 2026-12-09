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
    return remember(fontFamily) {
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
        Typography(
            displayLarge = displayStyle,
            titleLarge = titleStyle,
            bodyMedium = bodyStyle,
            labelSmall = captionStyle,
        )
    }
}

val Typography.display: TextStyle       get() = displayLarge
val Typography.title: TextStyle         get() = titleLarge
val Typography.body: TextStyle          get() = bodyMedium
val Typography.caption: TextStyle       get() = labelSmall
