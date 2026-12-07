package com.andrewmetry.newsprompter.ui.prompter

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andrewmetry.newsprompter.data.PrompterLimits
import com.andrewmetry.newsprompter.data.TextTools
import com.andrewmetry.newsprompter.ui.theme.NP
import kotlin.math.roundToInt

/**
 * The scrolling script. Layout trick: a spacer of exactly 38% of the viewport sits above the
 * first paragraph, so at scroll position X the content line under the reading guide is X.
 * That makes "jump to paragraph i" simply scrollTo(top(i) − guide), and keeps the reading
 * position stable when the area is resized (camera toggled, controls hidden).
 */
@Composable
fun PrompterText(
    paragraphs: List<String>,
    fontSize: Int,
    mirror: Boolean,
    scrollState: ScrollState,
    tops: SnapshotStateList<Float>,
    currentIndex: Int,
    onViewportHeight: (Float) -> Unit,
    onTapParagraph: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier
            .background(NP.PromptBlack)
            .clipToBounds()
    ) {
        val heightPx = constraints.maxHeight.toFloat()
        val guidePx = heightPx * PrompterLimits.GUIDE_FRACTION
        LaunchedEffect(heightPx) { onViewportHeight(heightPx) }

        val textSize = fontSize.sp
        val lineHeight = (fontSize * 1.38f).sp
        val paragraphGap = (fontSize * 0.55f).dp

        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = if (mirror) -1f else 1f }
                .verticalScroll(scrollState)
                .padding(horizontal = 22.dp)
        ) {
            Spacer(Modifier.height(with(density) { guidePx.toDp() }))
            paragraphs.forEachIndexed { index, paragraph ->
                key(index, paragraph) {
                    val rtl = remember(paragraph) { TextTools.isRtl(paragraph) }
                    val alpha by animateFloatAsState(
                        targetValue = if (index == currentIndex) 1f else 0.42f,
                        animationSpec = tween(220),
                        label = "paragraphAlpha",
                    )
                    Text(
                        text = paragraph,
                        color = Color.White,
                        style = TextStyle(
                            fontSize = textSize,
                            lineHeight = lineHeight,
                            fontWeight = FontWeight.SemiBold,
                            textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr,
                            textAlign = if (rtl) TextAlign.Right else TextAlign.Left,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val y = coords.positionInParent().y
                                if (index < tops.size && tops[index] != y) tops[index] = y
                            }
                            .graphicsLayer { this.alpha = alpha }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onTapParagraph(index) }
                            .padding(bottom = paragraphGap),
                    )
                }
            }
            Spacer(Modifier.height(with(density) { (heightPx - guidePx).coerceAtLeast(0f).toDp() }))
        }

        EdgeFades()
        ReadingGuide(guidePx = guidePx, lineHeightPx = with(density) { lineHeight.toPx() })
    }
}

@Composable
private fun BoxScope.EdgeFades() {
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(36.dp)
            .background(Brush.verticalGradient(listOf(NP.PromptBlack, Color.Transparent)))
    )
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(48.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, NP.PromptBlack)))
    )
}

/** Gold band + edge markers at 38% of the script area's height. */
@Composable
private fun BoxScope.ReadingGuide(guidePx: Float, lineHeightPx: Float) {
    val density = LocalDensity.current
    val pad = with(density) { 6.dp.toPx() }
    val bandTop = (guidePx - pad).roundToInt()
    val bandHeight = with(density) { (lineHeightPx + pad * 2).toDp() }
    Box(
        Modifier
            .align(Alignment.TopStart)
            .offset { IntOffset(0, bandTop) }
            .fillMaxWidth()
            .height(bandHeight)
            .background(
                Brush.horizontalGradient(
                    listOf(NP.Gold.copy(alpha = 0.10f), NP.Gold.copy(alpha = 0.04f), NP.Gold.copy(alpha = 0.10f))
                )
            )
    )
    Box(
        Modifier
            .align(Alignment.TopStart)
            .offset { IntOffset(0, bandTop) }
            .width(5.dp)
            .height(bandHeight)
            .background(NP.Gold, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
    )
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .offset { IntOffset(0, bandTop) }
            .width(5.dp)
            .height(bandHeight)
            .background(NP.Gold, RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
    )
}
