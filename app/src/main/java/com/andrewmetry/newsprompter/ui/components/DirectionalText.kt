package com.andrewmetry.newsprompter.ui.components

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import com.andrewmetry.newsprompter.data.TextTools

/**
 * Returns this style with direction and alignment taken from the text itself:
 * Arabic reads right-to-left and is right-aligned, English left-to-right and left-aligned,
 * regardless of the phone's UI language.
 */
fun TextStyle.forContent(text: String): TextStyle {
    val rtl = TextTools.isRtl(text)
    return copy(
        textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr,
        textAlign = if (rtl) TextAlign.Right else TextAlign.Left,
    )
}
