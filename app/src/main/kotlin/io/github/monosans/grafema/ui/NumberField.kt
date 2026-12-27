package io.github.monosans.grafema.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.text.isDigitsOnly
import kotlinx.coroutines.flow.drop

/**
 * The number a slider stands at, to be typed instead.
 *
 * @param unit Follows the number.
 */
@Composable
fun NumberField(
    title: String,
    value: Int,
    range: IntRange,
    unit: String,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val text = rememberTextFieldState("$value")
    val interactions = remember { MutableInteractionSource() }
    val isFocused by interactions.collectIsFocusedAsState()
    val focus = LocalFocusManager.current
    val choose by rememberUpdatedState(onChoose)
    val style = MaterialTheme.typography.bodyLarge
    LaunchedEffect(value, isFocused) {
        // What is being typed must not change under the fingers.
        if (!isFocused) text.setTextAndPlaceCursorAtEnd("$value")
    }
    LaunchedEffect(isFocused, range) {
        if (!isFocused) return@LaunchedEffect
        text.edit { selectAll() }
        // A slider still on its way must not stop at the number it has now.
        snapshotFlow { "${text.text}".toIntOrNull() }.drop(1).collect {
            if (it != null && it in range) choose(it)
        }
    }
    BasicTextField(
        state = text,
        modifier =
            modifier
                .alpha(if (enabled) 1f else 0.38f)
                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                .width(
                    with(LocalDensity.current) { style.fontSize.toDp() } * NUMBER_WIDTH +
                        PADDING * 2
                )
                .semantics { contentDescription = title },
        enabled = enabled,
        inputTransformation =
            InputTransformation.maxLengthReject("${range.last}".length).then(OnlyDigits),
        textStyle =
            style.copy(
                color = LocalContentColor.current,
                textAlign = TextAlign.Center
            ),
        keyboardOptions =
            KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        onKeyboardAction = {
            // Out of the range it goes as far as it can.
            "${text.text}".toIntOrNull()?.let { onChoose(it.coerceIn(range)) }
            focus.clearFocus()
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        interactionSource = interactions,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        outputTransformation = OutputTransformation { append(unit) },
        // All of it takes a touch, not just the number.
        decorator = { number -> Box(Modifier.padding(PADDING)) { number() } }
    )
}

private val OnlyDigits = InputTransformation {
    if (!asCharSequence().isDigitsOnly()) revertAllChanges()
}

/** Enough for three digits and the unit, in heights of the letters. */
private const val NUMBER_WIDTH = 3.5f
private val PADDING = 12.dp
