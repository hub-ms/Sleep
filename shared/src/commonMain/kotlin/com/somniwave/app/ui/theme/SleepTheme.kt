package com.somniwave.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.somniwave.app.enum_.SleepStageType

/**
 * 수면 단계별 차트 색 (12-08 문라이트 앰버, surface #1B1A1F 위 그래픽 대비 3:1 이상).
 * deep 은 하이프노그램처럼 얇은 막대가 많아 #6366F1(3.6:1) 대신 더 선명한 #818CF8(5.8:1)을 쓴다.
 */
@Immutable
data class SleepStageColors(
    val awake: Color = Color(0xFFF59E0B),
    val light: Color = Color(0xFF7DD3FC),
    val rem: Color = Color(0xFF5EEAD4),
    val deep: Color = Color(0xFF818CF8),
)
/** 수면 단계별 색. */
fun SleepStageColors.getColorForStage(stageType: SleepStageType): Color = when (stageType) {
    SleepStageType.AWAKE -> awake
    SleepStageType.LIGHT -> light
    SleepStageType.REM -> rem
    SleepStageType.DEEP -> deep
}

// ── 문라이트 앰버 팔레트 (12-08 확정) ─────────────────────────────
// Brand
internal val PrimaryDark = Color(0xFFF5B041)            // 핵심 CTA(수면 시작), 활성 탭 — surface 대비 9.2:1
internal val OnPrimaryDark = Color(0xFF14110C)          // primary 위 글자·아이콘 — 10.0:1
internal val PrimaryContainerDark = Color(0xFF3B2C14)   // 선택 뱃지, 은은한 강조 영역 배경
internal val OnPrimaryContainerDark = Color(0xFFFDE0A6) // primaryContainer 위 글자·아이콘 — 10.5:1
internal val SecondaryDark = Color(0xFF6EE7B7)          // 세이지 민트 포인트 — 11.4:1
internal val OnSecondaryDark = Color(0xFF0C1713)        // secondary 위 글자·아이콘 — 12.0:1

// Surface
internal val BackgroundDark = Color(0xFF111013)         // 최하단 배경(웜 옵시디언)
internal val SurfaceDark = Color(0xFF1B1A1F)            // 카드·리스트 컨테이너
internal val SurfaceDimDark = Color(0xFF0B0A0C)         // 타임 피커 휠, 스위치 트랙 등 오목한 영역
internal val ScrimDark = Color(0xBF000000)              // 모달·바텀시트 뒤 오버레이(75%)
internal val ErrorDark = Color(0xFFFF7B7B)              // 경고/오류 (표에 없어 유지, surface 대비 약 7:1)

// Text
internal val TextPrimaryDark = Color(0xFFF2EFE9)        // 제목, 기상 시간, 수면 점수 — 15.1:1
internal val TextSecondaryDark = Color(0xFFABA59B)      // 수면 요약, 알람 라벨, 보조 본문 — 7.1:1
internal val TextTertiaryDark = Color(0xFF8B857B)       // 날짜, 단위, 캡션, 차트 축 라벨·가로선 — 4.7:1
internal val TextDisabledDark = Color(0xFF524E48)       // 꺼진 알람, 비활성 버튼 (WCAG 1.4.3 비활성 예외)

val SleepDarkColors = darkColorScheme(
    background = BackgroundDark,
    surface = SurfaceDark,
    surfaceDim = SurfaceDimDark,
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    error = ErrorDark,
    onError = OnPrimaryDark,
    onBackground = TextPrimaryDark,
    onSurface = TextPrimaryDark,
    onSurfaceVariant = TextTertiaryDark,
    scrim = ScrimDark,
)

val DefaultSleepStageColors = SleepStageColors()
val LocalSleepStageColors = staticCompositionLocalOf { DefaultSleepStageColors }

@Composable
fun SleepAppTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SleepDarkColors,
        typography = sleepTypography(),
    ) {
        CompositionLocalProvider(
            LocalSleepStageColors provides DefaultSleepStageColors,
            content = content
        )
    }
}

/** 화면 코드가 쓰는 시맨틱 토큰. 색은 값이 아니라 용도로 고른다. */
object SleepTheme {
    // ── Brand ──
    /** 핵심 CTA(수면 시작), 활성 탭·선택 표시 (#F5B041). */
    val primary: Color
        @Composable get() = MaterialTheme.colorScheme.primary
    /** primary 로 채운 버튼·선택 표시 위의 글자·아이콘 (#14110C). */
    val onPrimary: Color
        @Composable get() = MaterialTheme.colorScheme.onPrimary
    /** 선택된 뱃지, 은은한 강조 영역 배경 (#3B2C14). */
    val primaryContainer: Color
        @Composable get() = MaterialTheme.colorScheme.primaryContainer
    /** primaryContainer 위 글자·아이콘 (#FDE0A6). */
    val onPrimaryContainer: Color
        @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
    /** 세이지 민트 포인트(명상·백색소음, 기상 쪽 강조) (#6EE7B7). */
    val secondary: Color
        @Composable get() = MaterialTheme.colorScheme.secondary
    /** secondary 로 채운 영역 위의 글자·아이콘 (#0C1713). */
    val onSecondary: Color
        @Composable get() = MaterialTheme.colorScheme.onSecondary

    // ── Surface ──
    /** 최하단 배경 (#111013). */
    val background: Color
        @Composable get() = MaterialTheme.colorScheme.background
    /** 리포트 카드, 알람 리스트 컨테이너 (#1B1A1F). */
    val surface: Color
        @Composable get() = MaterialTheme.colorScheme.surface
    /** 타임 피커 휠, 스위치 트랙 등 오목한 영역 (#0B0A0C). */
    val surfaceDim: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceDim
    /** 모달·바텀시트 뒤 반투명 오버레이 (#000000, 75%). */
    val scrim: Color
        @Composable get() = MaterialTheme.colorScheme.scrim
    /** 경고·오류 (#FF7B7B). */
    val warning: Color
        @Composable get() = MaterialTheme.colorScheme.error

    // ── Text ──
    /** 제목, 기상 시간, 수면 점수 (#F2EFE9). */
    val textPrimary: Color
        @Composable get() = TextPrimaryDark
    /** 수면 요약, 알람 라벨, 보조 본문, 팝업, 약관 링크 (#ABA59B). */
    val textSecondary: Color
        @Composable get() = TextSecondaryDark
    /** 날짜, 단위, 캡션, 차트 x·y축 라벨·가로선 (#8B857B). */
    val textTertiary: Color
        @Composable get() = TextTertiaryDark
    /** 꺼진 알람, 비활성 버튼 (#524E48). 대비 기준 예외라 본문에는 쓰지 않는다. */
    val textDisabled: Color
        @Composable get() = TextDisabledDark

    // ── Icon ──
    /** 주요 내비게이션, 활성 상태 아이콘 (#F2EFE9). */
    val iconPrimary: Color
        @Composable get() = TextPrimaryDark
    /** 설정 톱니바퀴, 화살표 등 보조 아이콘 (#ABA59B). */
    val iconSecondary: Color
        @Composable get() = TextSecondaryDark

    val stage: SleepStageColors
        @Composable get() = LocalSleepStageColors.current
}
