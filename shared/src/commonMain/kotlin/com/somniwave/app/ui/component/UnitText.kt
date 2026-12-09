package com.somniwave.app.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption

/**
 * 숫자와 단위를 다른 크기로 쓰는 값 글자("7시간 30분", "82점", "23:10 ~ 07:00").
 * 숫자와 기호(: ~ . , - 공백)는 [numberStyle], 그 밖의 글자(시간·분·점 같은 단위)는 [unitStyle] 크기로 그린다.
 * 12-08 리포트 규칙: 숫자는 body, 단위는 caption, "~" 는 body.
 */
@Composable
fun UnitText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = SleepTheme.textPrimary,
    numberStyle: TextStyle = MaterialTheme.typography.body,
    unitStyle: TextStyle = MaterialTheme.typography.caption,
) {
    val annotated = remember(text, numberStyle, unitStyle) { splitNumberAndUnit(text, unitStyle) }
    Text(
        text = annotated,
        style = numberStyle,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** 숫자·기호가 아닌 글자 덩어리에만 [unitStyle] 의 크기를 입힌다. */
internal fun splitNumberAndUnit(text: String, unitStyle: TextStyle): AnnotatedString = buildAnnotatedString {
    val unitSpan = SpanStyle(fontSize = unitStyle.fontSize, fontWeight = unitStyle.fontWeight)
    var i = 0
    while (i < text.length) {
        val start = i
        val numeric = isNumberChar(text[i])
        while (i < text.length && isNumberChar(text[i]) == numeric) i++
        val chunk = text.substring(start, i)
        if (numeric) append(chunk) else withStyle(unitSpan) { append(chunk) }
    }
}

internal fun isNumberChar(c: Char): Boolean = c.isDigit() || c in ":~.,- "
