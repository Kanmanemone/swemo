package com.keenel.swemo.feature.memo.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.style.LineHeightStyle

/** 각 줄 앞에 그리는 Bullet (글머리 기호). 뒤 간격까지 포함한다. */
private const val BULLET = "•  "

/**
 * 단일 [BasicTextField] 하나로 그리는 불릿 리스트 입력 필드.
 *
 * - 한 줄이 곧 한 항목이다. 개행으로 항목을 나누고, 줄 맨 앞 Backspace로 합친다.
 * - 불릿은 텍스트가 아니라 그림이다. decorator 안에서 텍스트 영역 왼쪽에 [BULLET] 폭만큼 padding을 두고, 그 padding에 불릿을 그린다.
 *     - 화면 텍스트가 저장값과 똑같아서, 커서 위치를 따로 보정할 필요가 없다.
 *     - 불릿 자리가 텍스트 레이아웃 바깥이라, 드래그 선택 하이라이트가 불릿에 닿지 않는다. (`textIndent`로 들여쓰면 여러 줄 선택 시 가운데 줄 하이라이트가 줄 전체 폭으로 칠해져 불릿을 덮는다.)
 *     - 줄바꿈은 padding 안쪽 폭에서 일어나므로, 긴 줄이 넘어가도 글자 시작선에 맞춰진다.
 * - 파라미터는 `BasicTextField(state)`와 같다. 단, `inputTransformation`과 `outputTransformation`은 없다.
 *     - `inputTransformation`은 sentinel 규칙(`BulletedListTransformation.kt`)이 차지한다.
 *     - `outputTransformation`은 Pill 라벨 뒤 `:` 숨기기(`Pill.kt`)가 차지한다.
 * - [state]는 [bulletedListTextFieldState]로 만든 것이어야 한다. 맨 앞 sentinel을 전제로 동작하기 때문이다.
 * - 기본값도 `BasicTextField`와 같다. 단, [cursorBrush]와 [pillStyle]은 테마 색을 따른다.
 * - 문단 맨 앞이 `라벨: `이면 라벨을 Pill로 보여 준다. 규칙과 그리기는 `Pill.kt`에 있다.
 *
 * @param placeholder 빈 입력란에서 불릿과 들여쓰기를 대신하는 안내 문구.
 * @param pillStyle Pill 모양.
 */
@Composable
internal fun BulletedListTextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = TextStyle.Default,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.Default,
    onTextLayout: (Density.(getResult: () -> TextLayoutResult?) -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
    cursorBrush: Brush = SolidColor(LocalContentColor.current),
    decorator: TextFieldDecorator? = null,
    placeholder: (@Composable () -> Unit)? = null,
    scrollState: ScrollState = rememberScrollState(),
    pillStyle: PillStyle = PillStyle(MaterialTheme.colorScheme.primaryContainer),
) {
    /** 불릿 한 개를 [textStyle]로 측정한 결과. 불릿 칸의 폭과 그리기에 같이 쓴다. */
    val textMeasurer = rememberTextMeasurer()
    val bulletLayout = remember(textMeasurer, textStyle) { textMeasurer.measure(BULLET, textStyle) }

    /** 텍스트 영역 왼쪽에 비워 둘 불릿 칸의 폭. */
    val bulletGutter = with(LocalDensity.current) { bulletLayout.size.width.toDp() }

    var getTextLayout: (() -> TextLayoutResult?)? by remember { mutableStateOf(null) }

    BasicTextField(
        state = state,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        inputTransformation = BulletedListInputTransformation,
        outputTransformation = BulletedListOutputTransformation,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = lineLimits,
        onTextLayout = { getResult ->
            getTextLayout = getResult
            onTextLayout?.invoke(this, getResult) // 호출부가 넘긴 콜백도 그대로 불러준다
        },
        interactionSource = interactionSource,
        cursorBrush = cursorBrush,
        decorator = { innerTextField ->
            /**
             * 텍스트 영역 왼쪽에 불릿 칸(padding)을 두고, 그 칸에 불릿을 그린다.
             *
             * - 호출부가 decorator를 넘겼다면, 이 Box가 그 decorator의 innerTextField 자리에 들어간다. 즉 불릿 칸은 decorator 장식보다 안쪽이다.
             * - Modifier는 앞에서부터 적용된다. drawBehind가 padding보다 앞에 있으므로 패딩 전의 Box 전체를 그리기 영역으로 받는다.
             *     - 그래서 그리기 좌표 x = 0이 불릿 칸의 왼쪽 끝이고, 텍스트는 x = bulletGutter부터 시작한다.
             *     - 순서를 바꾸면 x = 0이 텍스트 시작점이 되어 불릿이 글자와 겹친다.
             */
            val bulletedTextField = @Composable {
                val hint = placeholder?.takeIf { state.isBulletedListEmpty() }
                val listDecoration = if (hint != null) Modifier else
                    Modifier
                        .clipToBounds() // 스크롤로 밀려난 불릿이 영역(=Box) 밖에 그려지지 않게
                        .drawBehind {
                            getTextLayout?.invoke()?.let { layout ->
                                val scrollOffset = scrollState.value.toFloat()
                                val scroll = if (lineLimits == TextFieldLineLimits.SingleLine) {
                                    Offset(-scrollOffset, 0f) // 한 줄 모드는 가로로 스크롤된다
                                } else {
                                    Offset(0f, -scrollOffset) // 여러 줄 모드는 세로로 스크롤된다
                                }
                                drawPills(layout, pillStyle, textOrigin = scroll + Offset(bulletLayout.size.width.toFloat(), 0f)) // 텍스트는 불릿 칸 오른쪽에서 시작한다
                                drawBullets(layout, bulletLayout, scroll)
                            }
                        }
                        .padding(start = bulletGutter)
                Box(
                    modifier = listDecoration,
                    propagateMinConstraints = true, // innerTextField가 글자 폭으로 줄지 않고 남은 영역을 꽉 채우게
                ) {
                    hint?.invoke()
                    innerTextField()
                }
            }

            if (decorator == null) {
                bulletedTextField()
            } else {
                decorator.Decoration(bulletedTextField)
            }
        },
        scrollState = scrollState,
    )
}

/**
 * 테마의 bodyLarge를 바탕으로 한 글자 스타일. testbed 화면의 값과 같다.
 *
 * - `color`: BasicTextField는 LocalContentColor를 읽지 않으므로 직접 넣는다.
 * - `lineHeightStyle`
 *     - `Trim.None`: 모든 줄 상자 높이를 같게 한다. 불릿을 줄 상자 가운데에 그리므로 이게 필요하다.
 *     - `Alignment.Center`: 한글처럼 대체 글꼴이 섞여도 글자가 줄 안에서 덜 흔들린다.
 */
@Composable
internal fun bulletedListTextStyle(): TextStyle =
    MaterialTheme.typography.bodyLarge.copy(
        color = LocalContentColor.current,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    )

/**
 * 문단마다 그 첫 줄에 불릿을 그린다.
 *
 * - 줄바꿈으로 넘어간 줄에는 그리지 않는다. 불릿은 항목마다 하나다.
 * - 불릿은 텍스트 영역 왼쪽의 불릿 칸(x = 0)에, 그 줄 상자(lineTop ~ lineBottom)의 세로 가운데에 맞춰 그린다.
 *     - 글자 기준선(baseline)에 맞추면, 한글처럼 대체 글꼴이 섞일 때 기준선이 움직여 불릿도 따라 움직인다.
 *     - 줄 상자는 글꼴과 상관없이 정해지므로 불릿이 움직이지 않는다. 단, [textStyle]에 `lineHeight`가 있고 `LineHeightStyle.Trim.None`이어야 모든 줄 상자 높이가 같다.
 */
private fun DrawScope.drawBullets(
    layout: TextLayoutResult,
    bulletLayout: TextLayoutResult,
    scroll: Offset,
) {
    forEachParagraph(layout.layoutInput.text) { start, _ ->
        val line = layout.getLineForOffset(start) // 문단 첫 글자가 속한 줄 번호
        val lineHeight = layout.getLineBottom(line) - layout.getLineTop(line) // 줄 상자의 아래쪽 Y - 위쪽 Y

        val centeringOffset = (lineHeight - bulletLayout.size.height) / 2
        val topOffset = layout.getLineTop(line) + centeringOffset // 불릿 상자를 줄 상자 가운데에 놓는다
        drawText(bulletLayout, topLeft = Offset(0f, topOffset) + scroll)
    }
}
