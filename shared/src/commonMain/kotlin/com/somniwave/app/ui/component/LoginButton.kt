package com.somniwave.app.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.ic_google
import com.somniwave.app.resources.ic_kakao
import com.somniwave.app.resources.login_recent_badge
import com.somniwave.app.ui.theme.body
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

sealed interface AuthMethod {
    data class Member(val provider: AuthProvider) : AuthMethod
}

@Composable
fun LoginButton(
    method: AuthMethod,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showRecentBadge: Boolean = false, // 버튼 내부 우측 배지 표시 여부
) {
    when (method) {
        is AuthMethod.Member -> {
            val isKakao = method.provider == AuthProvider.KAKAO

            // 1. 공식 브랜드 배경색 & 텍스트 색
            val containerColor = if (isKakao) Color(0xFFFEE500) else Color.White
            val contentColor = if (isKakao) Color(0xFF191919) else Color(0xFF1F1F1F)
            // Google 지정 밝은 테마 외곽선 색(#747775), Kakao는 가이드에 따라 외곽선 없이 노란 컨테이너를 쓴다.
            val border = if (isKakao) null else BorderStroke(1.dp, Color(0xFF747775))

            // 2. 공식 가이드라인 지정 문구 (strings.xml 리소스로 빼셔도 됩니다)
            val buttonText = if (isKakao) "카카오 로그인" else "Google 계정으로 로그인"

            // 3. 변환한 공식 XML(카카오) & PNG(구글) 리소스
            val iconRes = if (isKakao) Res.drawable.ic_kakao else Res.drawable.ic_google

            Button(
                onClick = onClick,
                enabled = enabled,
                modifier = modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = if (isKakao) RoundedCornerShape(12.dp) else RoundedCornerShape(50),
                border = border,
                colors = ButtonDefaults.buttonColors(
                    containerColor = containerColor,
                    contentColor = contentColor,
                    disabledContainerColor = containerColor.copy(alpha = 0.5f),
                    disabledContentColor = contentColor.copy(alpha = 0.5f),
                ),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    // 중앙: 공식 심볼 + 공식 텍스트 (Icon 대신 Image 사용으로 색 변형 방지)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = buttonText,
                            style = if (isKakao) {
                                MaterialTheme.typography.body.copy(fontWeight = FontWeight.Medium)
                            } else {
                                // Google 맞춤 버튼 지침: 14/20, Medium 계열 산세리프 서체.
                                MaterialTheme.typography.body.copy(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                            color = contentColor,
                        )
                    }

                    // 우측 끝: 버튼 테두리를 침범하지 않는 내부 '최근 사용' 배지
                    if (showRecentBadge) {
                        PillBadge(
                            text = stringResource(Res.string.login_recent_badge),
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                }
            }
        }
    }
}
