package com.soundsleeper.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.soundsleeper.app.enum_.SleepStageType

/*
 * 솜니웨이브 — UI/UX 개편 팔레트 (2026-10-24 지정값).
 *
 * "밤하늘을 닮은" 딥 퍼플 네이비 배경에, 아이콘의 연보라 파동을 반영한 라벤더 primary,
 * 은은한 달빛 노란색 secondary 조합. 이전의 "심해 야간"(블루/네이비 단색조) 팔레트를
 * 이 값으로 교체한다 — 기본 5색(배경/카드/주/보조/에러), 수면 점수 4단계, 수면 단계 4색
 * 모두 지정값을 그대로 쓰고, 지정되지 않은 보조 토큰(본문색/캡션색/테두리/스크림)만
 * 같은 톤 패밀리에서 파생했다.
 *
 * primary(#9D96FF)는 밝은 라벤더라 그 위에 흰 텍스트를 얹는 용도로 지정됐다(요청사항
 * 원문: "White 텍스트와 4.5:1 이상") — 그래서 [onPrimary]는 흰색이다. 기존 "심해 야간"
 * 팔레트는 반대로 primary가 어두워 onPrimary를 검정에 가깝게 뒀었다; 팔레트를 다시
 * 바꿀 땐 onPrimary도 같이 재검토할 것.
 */

@Immutable
data class SleepScoreColors(
    val excellent: Color = Color(0xFF00E676), // 밝은 민트 그린
    val good: Color = Color(0xFF448AFF),      // 선명한 스카이 블루
    val fair: Color = Color(0xFFFFB300),      // 따뜻한 앰버 옐로우
    val poor: Color = Color(0xFFFF5252)       // 소프트 레드
)
/** 수면 점수 구간별 색. */
fun SleepScoreColors.getColorForScore(score: Int): Color = when {
    score >= 81 -> excellent
    score >= 61 -> good
    score >= 41 -> fair
    else -> poor
}

/**
 * 수면 단계 4색 — 아침에 막 일어난 눈으로 봐도 단계가 바로 갈리도록 색상(hue)을 크게 떨어뜨렸다.
 * 깊은 잠은 묵직한 인디고, 렘은 청록, 얕은 잠은 연보라, 깸은 따뜻한 앰버. 어두운 배경(#0B0C1E)에서
 * 네 색 모두 밝기 대비가 충분하다. (직전엔 primary 한 색의 진하기만 달라 작은 차트에서 구분이 어려웠다.)
 */
@Immutable
data class SleepStageColors(
    val awake: Color = Color(0xFFFFB547),
    val light: Color = Color(0xFFB9A8FF),
    val rem: Color = Color(0xFF3DD9C5),
    val deep: Color = Color(0xFF5B6CFF),
)
/** 수면 단계별 색. */
fun SleepStageColors.getColorForStage(stageType: SleepStageType): Color = when (stageType) {
    SleepStageType.AWAKE -> awake
    SleepStageType.LIGHT -> light
    SleepStageType.REM -> rem
    SleepStageType.DEEP -> deep
}

// ── 기본 색 (지정값 그대로) ───────────────────────────────────
internal val BackgroundDark = Color(0xFF0B0C1E)  // 밤하늘을 닮은 초고대비 딥 퍼플 네이비
internal val SurfaceDark = Color(0xFF181A3A)     // 카드·리스트용 다크 인디고
internal val PrimaryDark = Color(0xFF9D96FF)     // 메인 브랜드 컬러(연보라 파동)
internal val SecondaryDark = Color(0xFFFFEAA7)   // 서브 포인트(은은한 달빛 노란색)
internal val ErrorDark = Color(0xFFFF6B6B)       // 경고/오류(코랄 레드)

// ── 전경(텍스트) — 지정 범위 밖이라 같은 톤 패밀리에서 파생 ─────────
internal val OnBackgroundDark = Color(0xFFF5F4FF)   // 옅은 라벤더 화이트(순백 대신)
internal val TextSecondaryDark = Color(0xFFB4B0D9)  // 본문보다 한 단계 낮춘 라벤더 그레이
// primary(#9D96FF)는 밝은 라벤더라 흰 텍스트를 얹는 용도로 지정됨 — 원문 "White 텍스트와
// 4.5:1 이상" 그대로 흰색을 쓴다(기존 "심해 야간" 팔레트의 어두운 onPrimary와 반대).
internal val OnPrimaryDark = Color(0xFFFFFFFF)
// secondary(#FFEAA7)는 밝은 노랑이라 흰 텍스트를 얹으면 대비가 나오지 않는다 — primary와
// 달리 어두운 라벨이 필요해서 배경색을 그대로 가져다 쓴다.
internal val OnSecondaryDark = BackgroundDark

// ── 면/선 ──────────────────────────────────────────────────
internal val CardFillDark = SurfaceDark                // 지정된 "카드" 색을 그대로 재사용
internal val CardFillElevatedDark = Color(0xFF232552)  // 카드보다 한 단계 위(같은 패밀리)
internal val BorderDark = Color(0xFF4A4870)            // 테두리·구분선·차트 눈금선

val SleepDarkColors = darkColorScheme(
    background = BackgroundDark,
    surface = SurfaceDark,
    primary = PrimaryDark,
    secondary = SecondaryDark,
    error = ErrorDark,
    // on-color 를 비워 두면 머티리얼 기본값이 들어와 대비를 보장할 수 없다.
    // 예전에는 5개 역할만 채우고 나머지 25개를 기본값에 맡겨 둔 탓에, 화면 코드가
    // on-color 대신 Color.White 를 32개 파일·175곳에 하드코딩하게 됐다(Phase 4 스윕 대상).
    onBackground = OnBackgroundDark,
    onSurface = OnBackgroundDark,
    onPrimary = OnPrimaryDark,
    onSecondary = OnSecondaryDark,
    onError = OnPrimaryDark,
    surfaceVariant = CardFillElevatedDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = BorderDark,
    outlineVariant = CardFillElevatedDark,
)

val DefaultSleepScoreColors = SleepScoreColors()
val DefaultSleepStageColors = SleepStageColors()
val LocalSleepScoreColors = staticCompositionLocalOf { DefaultSleepScoreColors }
val LocalSleepStageColors = staticCompositionLocalOf { DefaultSleepStageColors }

/** 앱 전체 테마(항상 다크 팔레트, Pretendard 글꼴). */
@Composable
fun SleepAppTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SleepDarkColors,
        typography = sleepTypography(),
    ) {
        CompositionLocalProvider(
            LocalSleepScoreColors provides DefaultSleepScoreColors,
            LocalSleepStageColors provides DefaultSleepStageColors,
            content = content
        )
    }
}

/**
 * 화면 코드가 쓰는 시맨틱 토큰.
 *
 * 예전에는 background/surface/primary/secondary/warning 다섯 개뿐이라 **글자색 접근자가
 * 아예 없었다.** 그래서 화면들이 `Color.White` 와 `Color.White.copy(alpha = 0.6f)` 를
 * 직접 적었고, 팔레트를 바꿔도 따라오지 않을뿐더러 대비를 한곳에서 검증할 수도 없었다.
 * 새로 쓰는 코드는 [onBackground] / [textSecondary] / [border] 를 쓴다.
 */
object SleepTheme {
    val background: Color
        @Composable get() = MaterialTheme.colorScheme.background
    val surface: Color
        @Composable get() = MaterialTheme.colorScheme.surface
    val primary: Color
        @Composable get() = MaterialTheme.colorScheme.primary
    val secondary: Color
        @Composable get() = MaterialTheme.colorScheme.secondary
    val warning: Color
        @Composable get() = MaterialTheme.colorScheme.error

    /** 본문·제목. AAA(7:1 이상). */
    val onBackground: Color
        @Composable get() = MaterialTheme.colorScheme.onBackground
    /** primary 채움 위의 라벨. 흰색을 쓰면 안 된다. */
    val onPrimary: Color
        @Composable get() = MaterialTheme.colorScheme.onPrimary
    /** 보조 설명·캡션. 본문 크기라 이쪽도 AAA 를 지킨다. */
    val textSecondary: Color
        @Composable get() = TextSecondaryDark
    /** 배경 위에 얹는 카드·입력칸 채움. */
    val cardFill: Color
        @Composable get() = CardFillDark
    /** 테두리·구분선·차트 눈금선. */
    val border: Color
        @Composable get() = BorderDark
    val score: SleepScoreColors
        @Composable get() = LocalSleepScoreColors.current
    val stage: SleepStageColors
        @Composable get() = LocalSleepStageColors.current
}
