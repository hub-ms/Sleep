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
 * 수면 단계별 차트 색 (12-09 페리윙클 문웨이브). background #0D0F1A 대비
 * awake 8.9 · light 11.5 · rem 10.6 · deep 7.7 : 1. deep 은 surface #16192B 위 7:1 을 맞추려 C084FC → C889FF 로 보정.
 */
@Immutable
data class SleepStageColors(
    val awake: Color = Color(0xFFF59E0B),
    val light: Color = Color(0xFF7DD3FC),
    val rem: Color = Color(0xFF93C5FD),
    val deep: Color = Color(0xFFC889FF),
)
/** 수면 단계별 색. */
fun SleepStageColors.getColorForStage(stageType: SleepStageType): Color = when (stageType) {
    SleepStageType.AWAKE -> awake
    SleepStageType.LIGHT -> light
    SleepStageType.REM -> rem
    SleepStageType.DEEP -> deep
}

// ── 페리윙클 문웨이브 팔레트 (12-09 확정, 대비는 background #0D0F1A 기준 실측) ──
// Brand
internal val PrimaryDark = Color(0xFFA5B4FC)            // 핵심 CTA(수면 시작), 활성 탭, 선택 표시 — 9.6:1
internal val OnPrimaryDark = Color(0xFF0F132E)          // primary 위 글자·아이콘 — 9.1:1
internal val PrimaryContainerDark = Color(0xFF232952)   // 선택된 음원 카드, 활성 필터 칩 배경
internal val OnPrimaryContainerDark = Color(0xFFE0E7FF) // primaryContainer 위 글자·아이콘 — 11.3:1
internal val SecondaryDark = Color(0xFFF7E39C)          // 스마트 알람 강조, 프리미엄 배지 포인트 — 14.9:1
internal val OnSecondaryDark = Color(0xFF1A1608)        // secondary 위 글자·아이콘 — 14.1:1

// Surface
internal val BackgroundDark = Color(0xFF0D0F1A)         // 최하단 배경(딥 인디고 나이트)
internal val SurfaceDark = Color(0xFF16192B)            // 수면 리포트 카드, 알람·사운드 리스트 컨테이너
internal val SurfaceDimDark = Color(0xFF080910)         // 타임 피커 휠, 스위치 트랙 등 오목한 영역
internal val ScrimDark = Color(0xBF000000)              // 모달·바텀시트 뒤 오버레이(75%)
internal val ErrorDark = Color(0xFFFBBF24)              // 주의·경고 (앰버 골드) — 11.4:1. 코드에서는 SleepTheme.warning
internal val DestructiveDark = Color(0xFFF87171)        // 오류·삭제·해제·탈퇴·종료 (소프트 코랄, 12-10 추가) — 6.9:1

// Text
internal val TextPrimaryDark = Color(0xFFF3F4F8)        // 화면 제목, 기상 시간, 수면 점수 — 17.4:1
internal val TextSecondaryDark = Color(0xFFB8BDD0)      // 수면 조언 본문, 알람 라벨, 요약 문구 — 10.2:1
internal val TextTertiaryDark = Color(0xFF9EA4BC)       // 날짜, 시간 단위, 캡션, 차트 축 라벨 — 7.7:1 (surface 위 7.0:1, AAA 보정)
internal val TextDisabledDark = Color(0xFF4E536B)       // 꺼진 알람, 비활성 버튼 (WCAG 1.4.3 비활성 예외)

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
    /** 핵심 CTA(수면 시작), 활성 탭·선택 표시 (#A5B4FC). */
    val primary: Color
        @Composable get() = MaterialTheme.colorScheme.primary
    /** primary 로 채운 버튼·선택 표시 위의 글자·아이콘 (#0F132E). */
    val onPrimary: Color
        @Composable get() = MaterialTheme.colorScheme.onPrimary
    /** 선택된 음원 카드, 활성 필터 칩 배경 (#232952). */
    val primaryContainer: Color
        @Composable get() = MaterialTheme.colorScheme.primaryContainer
    /** primaryContainer 위 글자·아이콘 (#E0E7FF). */
    val onPrimaryContainer: Color
        @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
    /** 스마트 알람 강조, 프리미엄 배지 포인트 (#F7E39C). */
    val secondary: Color
        @Composable get() = MaterialTheme.colorScheme.secondary
    /** secondary 로 채운 영역 위의 글자·아이콘 (#1A1608). */
    val onSecondary: Color
        @Composable get() = MaterialTheme.colorScheme.onSecondary

    // ── Surface ──
    /** 최하단 배경 (#0D0F1A). */
    val background: Color
        @Composable get() = MaterialTheme.colorScheme.background
    /** 리포트 카드, 알람 리스트 컨테이너 (#16192B). */
    val surface: Color
        @Composable get() = MaterialTheme.colorScheme.surface
    /** 타임 피커 휠, 스위치 트랙 등 오목한 영역 (#080910). */
    val surfaceDim: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceDim
    /** 모달·바텀시트 뒤 반투명 오버레이 (#000000, 75%). */
    val scrim: Color
        @Composable get() = MaterialTheme.colorScheme.scrim
    /** 주의·경고 (#FBBF24, 빨강 배제). */
    val warning: Color
        @Composable get() = MaterialTheme.colorScheme.error
    /**
     * 오류·되돌리기 어려운 동작 (#F87171): 삭제·연결 해제·탈퇴·측정 종료·알람 끄기 버튼과 아이콘,
     * 오류 다이얼로그·오류 스낵바. 단순 주의(소음 위험 등)는 [warning] 을 쓴다.
     */
    val error: Color
        @Composable get() = DestructiveDark

    // ── Text ──
    /** 제목, 기상 시간, 수면 점수 (#F3F4F8). */
    val textPrimary: Color
        @Composable get() = TextPrimaryDark
    /** 수면 요약, 알람 라벨, 보조 본문, 팝업, 약관 링크 (#B8BDD0). */
    val textSecondary: Color
        @Composable get() = TextSecondaryDark
    /** 날짜, 단위, 캡션, 차트 x·y축 라벨·가로선 (#9EA4BC). */
    val textTertiary: Color
        @Composable get() = TextTertiaryDark
    /** 꺼진 알람, 비활성 버튼 (#4E536B). 대비 기준 예외라 본문에는 쓰지 않는다. */
    val textDisabled: Color
        @Composable get() = TextDisabledDark

    // ── Icon ──
    /** 주요 내비게이션, 활성 상태 아이콘 (#F3F4F8). */
    val iconPrimary: Color
        @Composable get() = TextPrimaryDark
    /** 설정 톱니바퀴, 화살표 등 보조 아이콘 (#B8BDD0). */
    val iconSecondary: Color
        @Composable get() = TextSecondaryDark

    val stage: SleepStageColors
        @Composable get() = LocalSleepStageColors.current
}
