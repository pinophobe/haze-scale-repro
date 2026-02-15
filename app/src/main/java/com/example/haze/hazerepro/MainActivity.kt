package com.example.haze.hazerepro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.haze.hazerepro.ui.theme.HazeReproTheme
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

private const val SCALE_FACTOR = 0.08f
private const val CORNER_RADIUS_DP = 16f
private const val ANIM_DURATION_MS = 400
private const val ITEM_COUNT = 50
private const val CELL_COUNT = 6

/**
 * Minimal reproduction for a `hazeEffect` clipping bug.
 *
 * When a parent composable applies `graphicsLayer { scaleX/Y + clip = true + shape }`,
 * the blur rendered by `hazeEffect` is visually clipped on the trailing edge, while
 * standard draw operations (e.g. [HorizontalDivider]) in the same layout are not.
 *
 * ### Steps to reproduce
 * 1. Launch the app and scroll the list so colored rows sit under the blurred header.
 * 2. Tap **"Scale down (0.92)"**.
 * 3. Compare the red [HorizontalDivider] (full width) with the blur region
 *    (clipped ~8% on the right).
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { HazeReproTheme { HazeScaleBugDemo() } }
    }
}

@Composable
private fun HazeScaleBugDemo() {
    var scaled by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(
        targetValue = if (scaled) 1f else 0f,
        animationSpec = tween(ANIM_DURATION_MS),
        label = "scale",
    )

    val scale = 1f - progress * SCALE_FACTOR
    val cornerDp = progress * CORNER_RADIUS_DP

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        ScaledContent(scale = scale, cornerDp = cornerDp)

        Button(
            onClick = { scaled = !scaled },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 48.dp)
                .zIndex(200f),
        ) {
            Text(if (scaled) "Scale up (1.0)" else "Scale down (0.92)")
        }
    }
}

/**
 * Screen content wrapped in a scale + clip transform.
 *
 * Contains both `hazeSource` (the list) and `hazeEffect` (the header) as children.
 * The parent `graphicsLayer` causes the blur to clip incorrectly.
 */
@Composable
private fun ScaledContent(scale: Float, cornerDp: Float) {
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                clip = true
                shape = RoundedCornerShape(cornerDp.dp)
            },
    ) {
        val hazeState = rememberHazeState()
        val backgroundColor = MaterialTheme.colorScheme.background

        CheckerboardList(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState),
        )

        BlurredHeader(
            hazeState = hazeState,
            backgroundColor = backgroundColor,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .zIndex(1f),
        )
    }
}

/** Scrollable checkerboard list that serves as the [hazeSource]. */
@Composable
private fun CheckerboardList(modifier: Modifier = Modifier) {
    LazyColumn(modifier) {
        items(ITEM_COUNT) { index -> CheckerboardRow(index = index) }
    }
}

/**
 * Sticky header with [hazeEffect] blur.
 *
 * **Bug:** the blur layer is clipped ~8% short on the right edge,
 * while the [HorizontalDivider] in the same [Column] is **not** clipped.
 */
@Composable
private fun BlurredHeader(
    hazeState: dev.chrisbanes.haze.HazeState,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.hazeEffect(state = hazeState) {
            this.backgroundColor = backgroundColor
            blurRadius = 20.dp
            noiseFactor = 0f
            tints = listOf(HazeTint(backgroundColor.copy(alpha = 0.6f)))
            fallbackTint = HazeTint(backgroundColor)
        },
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Text(
            text = "Header — blur should fill entire width",
            modifier = Modifier.padding(16.dp),
            fontSize = 18.sp,
        )
        // Divider is NOT clipped — proves the issue is in the blur layer, not layout.
        HorizontalDivider(color = Color.Red, thickness = 2.dp)
    }
}

/** Alternating-color row that makes the blur effect clearly visible. */
@Composable
private fun CheckerboardRow(index: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .drawBehind {
                val cellWidth = size.width / CELL_COUNT
                for (col in 0 until CELL_COUNT) {
                    drawRect(
                        color = if ((index + col) % 2 == 0) CellBlue else CellOrange,
                        topLeft = Offset(x = col * cellWidth, y = 0f),
                        size = Size(width = cellWidth, height = size.height),
                    )
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = "Row $index",
            modifier = Modifier.padding(start = 16.dp),
            fontSize = 14.sp,
            color = Color.White,
        )
    }
}

private val CellBlue = Color(0xFF5B9BD5)
private val CellOrange = Color(0xFFF4B183)
