package com.primarysuite.app.games.stateswitch

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.primarysuite.app.R
import com.primarysuite.app.core.ui.OfflineBadge
import com.primarysuite.app.ui.theme.SocafeFontFamily

object StateSwitchDisplayTags {
    const val ROOT = "stateSwitchDisplay"
    const val WORD = "stateSwitchDisplay.word"
    const val IMAGE = "stateSwitchDisplay.image"
}

/**
 * One slide: the word, the slide's background, the illustration's main colour
 * (the title's halo) and the illustration. Copied from the web's slides in
 * `frontend/src/games/state-switch/slides/`.
 */
data class StateSlide(val word: String, val background: Color, val accent: Color, @DrawableRes val image: Int)

object StateSlides {
    /** The web's empty display surface, shown for unknown games. */
    val BLANK = Color(0xFF304A6C)

    private val berry = Color(0xFFEF5B84)
    private val teal = Color(0xFF22B3A6)
    private val violet = Color(0xFF7357D6)
    private val navy = Color(0xFF1E2A5A)
    private val green = Color(0xFF2FA84F)
    private val red = Color(0xFFD7263D)

    /** Every slide by the name the server uses for it in Random. */
    val byName: Map<String, StateSlide> = listOf(
        "fast" to StateSlide("Fast", berry, Color(0xFFFFE81A), R.drawable.state_switch_fast),
        "slow" to StateSlide("Slow", violet, Color(0xFF7DC63B), R.drawable.state_switch_slow),
        "go" to StateSlide("Go", green, Color(0xFFFFD21F), R.drawable.state_switch_go),
        "stop" to StateSlide("Stop", red, Color(0xFFFFD21F), R.drawable.state_switch_stop),
        "loud" to StateSlide("Loud", berry, Color(0xFFFFD21F), R.drawable.state_switch_loud),
        "soft" to StateSlide("Soft", teal, Color(0xFFFF9A2E), R.drawable.state_switch_soft),
        "left" to StateSlide("Left", teal, Color(0xFFFFD21F), R.drawable.state_switch_left),
        "right" to StateSlide("Right", violet, Color(0xFFFFD21F), R.drawable.state_switch_right),
        "legato" to StateSlide("Legato", navy, Color(0xFFFFC21A), R.drawable.state_switch_legato),
        "staccato" to StateSlide("Staccato", violet, Color(0xFFF0283C), R.drawable.state_switch_staccato),
        "marching" to StateSlide("Marching", navy, Color(0xFFE23B3B), R.drawable.state_switch_marching),
        "clapping" to StateSlide("Clapping", teal, Color(0xFF1E7FE0), R.drawable.state_switch_clapping),
        "standing" to StateSlide("Standing", berry, Color(0xFFFF9A2E), R.drawable.state_switch_standing),
        "sitting" to StateSlide("Sitting", teal, Color(0xFF1E7FE0), R.drawable.state_switch_sitting),
        "singing" to StateSlide("Singing", teal, Color(0xFFFFC21A), R.drawable.state_switch_singing),
        "humming" to StateSlide("Humming", violet, Color(0xFF1E9AF0), R.drawable.state_switch_humming),
        "boys" to StateSlide("Boys", navy, Color(0xFF1E88E5), R.drawable.state_switch_boys),
        "girls" to StateSlide("Girls", teal, Color(0xFFFF9A2E), R.drawable.state_switch_girls),
        "teachers" to StateSlide("Teachers", violet, Color(0xFFFFC21A), R.drawable.state_switch_teachers),
        "kids" to StateSlide("Kids", berry, Color(0xFFFF9A2E), R.drawable.state_switch_kids),
        "everyone" to StateSlide("Everyone", green, Color(0xFFFFD21F), R.drawable.state_switch_everyone),
    ).toMap()

    /** Random shows this before the first press, as the web does when the server sends no slide. */
    const val RANDOM_START = "go"

    /** Index 0 and 1 follow the server's `current`, in the order of StateSwitchContainer.tsx. */
    private val pairs: Map<GameType, List<String>> = mapOf(
        GameType.FAST_SLOW to listOf("slow", "fast"),
        GameType.GO_STOP to listOf("go", "stop"),
        GameType.LOUD_SOFT to listOf("loud", "soft"),
        GameType.LEFT_RIGHT to listOf("left", "right"),
        GameType.STACCATO_LEGATO to listOf("legato", "staccato"),
        GameType.CLAPPING_MARCHING to listOf("marching", "clapping"),
        GameType.STANDING_SITTING to listOf("standing", "sitting"),
        GameType.SINGING_HUMMING to listOf("singing", "humming"),
        GameType.BOYS_GIRLS to listOf("boys", "girls"),
        GameType.TEACHERS_KIDS to listOf("teachers", "kids"),
    )

    /**
     * The slide the projector shows, or null where it shows nothing (unknown
     * games). Random shows the server's [slide]; the pairs follow [current].
     */
    fun of(game: String, current: Int, slide: String = ""): StateSlide? {
        val type = GameType.of(game) ?: return null
        val name = if (type == GameType.RANDOM) slide.ifEmpty { RANDOM_START } else pairs[type]?.getOrNull(current)
        return name?.let { byName[it] }
    }
}

/**
 * Full-screen display of the current slide, like the projector: the slide's
 * colour fills the screen, with its illustration and its word below. Taps do
 * nothing; the caller handles Back. Hides the system bars while shown.
 */
@Composable
fun StateSwitchDisplay(ui: StateSwitchUiState) {
    HideSystemBars()

    val settings = ui.settings
    val slide = settings?.let { StateSlides.of(it.game, ui.state.current, ui.state.slide) }
    val background by animateColorAsState(slide?.background ?: StateSlides.BLANK, tween(200), label = "background")

    Box(
        Modifier.fillMaxSize().background(background).testTag(StateSwitchDisplayTags.ROOT),
        contentAlignment = Alignment.Center,
    ) {
        when {
            settings == null -> Word(stringResource(R.string.state_switch_connecting), Color.White.copy(alpha = 0.7f), small = true)
            slide != null -> Slide(slide)
        }
        if (!ui.connected && settings != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(16.dp)) { OfflineBadge(stringResource(R.string.game_offline)) }
        }
    }
}

/** The illustration over the word, like the web slide (image half the height, word below). */
@Composable
private fun Slide(slide: StateSlide) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(slide.image),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxHeight(0.5f)
                .aspectRatio(1f, matchHeightConstraintsFirst = true)
                .testTag(StateSwitchDisplayTags.IMAGE),
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            // The web's title: white face, a halo in the illustration's colour, black outline.
            Word(slide.word, Color(0xFF0B0B12), stroke = 0.16f, tagged = false)
            Word(slide.word, slide.accent, stroke = 0.09f, tagged = false)
            Word(slide.word, Color.White)
        }
    }
}

/**
 * The word, as large as fits on one line. With [stroke] (a fraction of the
 * font size) it draws only an outline, for stacking behind the face.
 */
@Composable
private fun Word(text: String, color: Color, small: Boolean = false, stroke: Float = 0f, tagged: Boolean = true) {
    var fontPx by remember { mutableFloatStateOf(0f) }
    BasicText(
        text = text,
        modifier = Modifier
            .fillMaxWidth(0.9f)
            // Small: the status line. Otherwise 40% of what the image leaves, about the web's 16% of the slide.
            .fillMaxHeight(if (small) 0.15f else 0.4f)
            .wrapContentHeight()
            .then(if (tagged) Modifier.testTag(StateSwitchDisplayTags.WORD) else Modifier),
        style = TextStyle(
            color = color,
            fontFamily = SocafeFontFamily,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            drawStyle = if (stroke > 0f) Stroke(width = fontPx * stroke * 2, join = StrokeJoin.Round) else null,
            shadow = if (stroke == 0f && small) Shadow(Color.Black.copy(alpha = 0.3f), Offset(6f, 6f), 16f) else null,
        ),
        maxLines = 1,
        // The line is about 1.2 font sizes tall; autosize picks the size, so measure it back.
        onTextLayout = { fontPx = it.size.height / 1.2f },
        autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 400.sp, stepSize = 4.sp),
    )
}

/** Immersive mode while on screen. A swipe from the edge shows the bars for a moment. */
@Composable
private fun HideSystemBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
