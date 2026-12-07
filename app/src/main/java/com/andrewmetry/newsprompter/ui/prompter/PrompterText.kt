package com.andrewmetry.newsprompter.ui.prompter

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
 * The scrolling script — a port of teleprompter-v5.html's #stage/#track:
 *   #track padding: 25vh top, 65vh bottom, 6vw sides   (here: % of the script area)
 *   p: font-size N px, line-height 1.9, margin-bottom 1.2em, padding 4px 8px, weight 600
 *   mirror: each paragraph flipped with scaleX(-1)
 *   #guide: 2px gold line at 38% of the viewport, "◀" marker at the right edge
 * [tops] receives each paragraph's offsetTop (distance from the top of the scroll content).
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
        val widthPx = constraints.maxWidth.toFloat()
        val guidePx = heightPx * PrompterLimits.GUIDE_FRACTION
        LaunchedEffect(heightPx) { onViewportHeight(heightPx) }

        val textSize = fontSize.sp
        val lineHeight = (fontSize * PrompterLimits.LINE_HEIGHT).sp
        val paragraphGap = (fontSize * PrompterLimits.PARAGRAPH_GAP_EM).dp
        val sidePadding = with(density) { (widthPx * 0.06f).toDp() }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = sidePadding)
        ) {
            Spacer(Modifier.height(with(density) { (heightPx * PrompterLimits.TOP_PAD_FRACTION).toDp() }))
            paragraphs.forEachIndexed { index, paragraph ->
                key(index, paragraph) {
                    val rtl = remember(paragraph) { TextTools.isRtl(paragraph) }
                    val active = index == currentIndex
                    Text(
                        text = paragraph,
                        color = Color(0xFFF5EDD8),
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
                            .padding(bottom = paragraphGap)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) NP.Gold.copy(alpha = 0.07f) else Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = NP.Gold),
                            ) { onTapParagraph(index) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .graphicsLayer { scaleX = if (mirror) -1f else 1f },
                    )
                }
            }
            Spacer(Modifier.height(with(density) { (heightPx * PrompterLimits.BOTTOM_PAD_FRACTION).toDp() }))
        }

        ReadingGuide(guidePx = guidePx)
    }
}

/** HTML #guide: 2px line rgba(200,164,21,.35) at top:38%, with a gold "◀" at the right. */
@Composable
private fun BoxScope.ReadingGuide(guidePx: Float) {
    val density = LocalDensity.current
    val lineTop = guidePx.roundToInt()
    Box(
        Modifier
            .align(Alignment.TopStart)
            .offset { IntOffset(0, lineTop) }
            .fillMaxWidth()
            .height(2.dp)
            .background(Color(0xFFC8A415).copy(alpha = 0.35f))
    )
    val markerTop = lineTop - with(density) { 14.dp.roundToPx() }
    Text(
        "◀",
        color = Color(0xFFC8A415),
        fontSize = 22.sp,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset { IntOffset(-with(density) { 4.dp.roundToPx() }, markerTop) },
    )
}
