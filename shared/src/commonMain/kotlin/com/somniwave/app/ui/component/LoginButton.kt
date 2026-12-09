package com.somniwave.app.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.auth_continue_google
import com.somniwave.app.resources.auth_continue_kakao
import com.somniwave.app.resources.ic_google
import com.somniwave.app.resources.ic_kakao
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.title
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** 로그인 버튼의 아이콘·문구·색. */
data class LoginUi(
    val backgroundColor: Color,
    val iconRes: DrawableResource,
    val contentColor: Color,
)

/**
 * @param modifier 바깥에서 폭을 정해야 할 때 쓴다(예: 두 개를 가로로 반씩 나눠 놓는 경우).
 *   기본값일 때의 폭·높이는 [shape] 가 정한다.
 */
@Composable
fun LoginButton(
    method: AuthMethod,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val ui = method.toUi()
    val shapeModifier = Modifier
        .fillMaxWidth()
        .height(56.dp)
    val buttonShape = RoundedCornerShape(12.dp)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.then(shapeModifier),
        shape = buttonShape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = ui.backgroundColor,
            contentColor = ui.contentColor,
            disabledContainerColor = ui.backgroundColor.copy(alpha = 0.5f),
            disabledContentColor = ui.contentColor.copy(alpha = 0.5f),
        )
    ) {
        LoginButtonContent(
            method = method,
            ui = ui
        )
    }
}

/** 버튼 모양([LoginButtonType])에 맞게 아이콘과 문구를 배치한다. */
@Composable
private fun LoginButtonContent(
    method: AuthMethod,
    ui: LoginUi
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(ui.iconRes),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.CenterStart)
                // contentPadding 이 0이라 아이콘이 버튼 왼쪽 모서리에 붙어 있었다.
                .padding(start = 20.dp)
                .size(IconSize.Default)
        )
        Text(
            modifier = Modifier.align(Alignment.Center),
            text = method.getLabel(),
            style = MaterialTheme.typography.title,
        )
    }
}

/** 로그인 버튼이 나타내는 로그인 방법. */
sealed class AuthMethod {
    /** 소셜 로그인. */
    data class Member(val provider: AuthProvider) : AuthMethod()
}

// 라벨이 하드코딩 한국어였을 때는 영어 기기에서도 "카카오톡으로 계속하기"가 그대로 떴다.
// 문자열 리소스를 읽게 되면서 @Composable 이 됐다.
@Composable
fun AuthMethod.getLabel(): String {
    return when (this) {
        is AuthMethod.Member -> {
            when (provider) {
                AuthProvider.KAKAO -> stringResource(Res.string.auth_continue_kakao)
                AuthProvider.GOOGLE -> stringResource(Res.string.auth_continue_google)
            }
        }
    }
}

/** 로그인 방법별 버튼 모양 정보. */
@Composable
fun AuthMethod.toUi(): LoginUi {
    return when (this) {
        is AuthMethod.Member -> {
            val icon = when (provider) {
                AuthProvider.KAKAO -> Res.drawable.ic_kakao
                AuthProvider.GOOGLE -> Res.drawable.ic_google
            }
            LoginUi(
                backgroundColor = when (provider) {
                    AuthProvider.KAKAO -> Color(0xFFFEE500)
                    AuthProvider.GOOGLE -> Color.White
                },
                iconRes = icon,
                contentColor = when (provider) {
                    AuthProvider.KAKAO -> Color(0xD9000000)
                    AuthProvider.GOOGLE -> Color(0xFF1F1F1F)
                },
            )
        }
    }
}
