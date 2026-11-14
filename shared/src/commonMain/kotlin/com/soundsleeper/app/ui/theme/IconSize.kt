package com.soundsleeper.app.ui.theme

import androidx.compose.ui.unit.dp

/**
 * 아이콘 크기 기준값.
 *
 * 예전에는 상수가 아예 없어서 호출부마다 14/16/18/20/24/28/32dp 가 흩어져 있었고,
 * 같은 역할의 아이콘이 화면마다 다른 크기로 보였다.
 *
 * [Default] 가 기준이다. [Inline] 과 [Dense] 는 "작게 두고 싶어서"가 아니라
 * 32dp 를 넣으면 레이아웃이 깨지는 자리를 위한 것이므로, 새 코드에서는
 * 되도록 [Default] 를 쓴다.
 */
object IconSize {
    val Default = 28.dp

    val Large = 32.dp
}
