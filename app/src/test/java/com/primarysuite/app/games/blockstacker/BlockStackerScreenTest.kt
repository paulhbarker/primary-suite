package com.primarysuite.app.games.blockstacker

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.primarysuite.app.R
import com.primarysuite.app.ui.theme.PrimarySuiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class BlockStackerScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun s(id: Int, vararg args: Any) = context.getString(id, *args)

    private val presets = listOf(
        BlockStackerPreset("easy", "Easy", "Easy one.", BlockStackerDifficulty(10, 0.3, 0.95, 1.3, 0.45, 0.025)),
        BlockStackerPreset("medium", "Medium", "12 rows. Comfortable at the bottom, quick at the top.", BlockStackerDifficulty.DEFAULT),
        BlockStackerPreset("hard", "Hard", "Hard one.", BlockStackerDifficulty(15, 0.55, 2.1, 1.6, 0.34, 0.008)),
    )
    private val server = BlockStackerSettings(BlockStackerDifficulty.DEFAULT, "medium", true)
    private var ui by mutableStateOf(
        BlockStackerUiState(
            connected = true,
            full = BlockStackerFullState(server, presets, BlockStackerStats(3, 1, 9)),
            form = DifficultyForm.from(server.difficulty),
        ),
    )

    private val calls = mutableListOf<String>()

    private fun show() {
        compose.setContent {
            PrimarySuiteTheme {
                BlockStackerScreen(
                    ui = ui,
                    snackbar = SnackbarHostState(),
                    actions = BlockStackerActions(
                        onChoosePreset = { calls += "preset ${it.id}" },
                        onStartCustom = { calls += "custom"; ui = ui.copy(editing = true) },
                        onEditField = { f, t -> calls += "edit $f $t"; ui = ui.copy(editing = true, form = ui.form.with(f, t)) },
                        onApplyCustom = { calls += "apply" },
                        onCancelCustom = { calls += "cancel"; ui = ui.copy(editing = false, form = DifficultyForm.from(server.difficulty)) },
                        onChooseTheme = { calls += "theme $it" },
                        onMixLook = { b, k -> calls += "mix $b $k" },
                        onSetGameEnabled = { calls += "enabled $it" },
                        onPress = { calls += "press" },
                        onResetStats = { calls += "reset stats" },
                        onBack = { calls += "back" },
                    ),
                )
            }
        }
    }

    private fun click(tag: String) {
        val node = compose.onNodeWithTag(tag)
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    @Test
    fun `waits for the server's state`() {
        ui = BlockStackerUiState()
        show()
        compose.onNodeWithText(s(R.string.blockstacker_connecting)).assertIsDisplayed()
        compose.onNodeWithTag(BlockStackerTags.PRESS).assertDoesNotExist()
    }

    @Test
    fun `shows the server's settings and stats`() {
        show()
        compose.onNodeWithTag(BlockStackerTags.GAME_ON).assertIsOn()
        compose.onNodeWithTag(BlockStackerTags.preset("medium")).assertIsSelected()
        compose.onNodeWithTag(BlockStackerTags.preset("easy")).assertIsNotSelected()
        compose.onNodeWithTag(BlockStackerTags.PRESET_DESCRIPTION).assertTextContains("Comfortable at the bottom", substring = true)
        compose.onNodeWithText("Row 12 · 1.40/s").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(BlockStackerTags.field(DifficultyField.START_WIDTH)).assertTextContains("40")
        compose.onNodeWithTag(BlockStackerTags.field(DifficultyField.TOLERANCE)).assertTextContains("1.5")
        compose.onNodeWithText(s(R.string.blockstacker_start_speed_help, "1.5")).assertExists()
        compose.onNodeWithTag(BlockStackerTags.APPLY).assertDoesNotExist()
        compose.onNodeWithTag(BlockStackerTags.THEME).performScrollTo().assertTextContains("Neon city")
        compose.onNodeWithTag(BlockStackerTags.BACKGROUND).assertTextContains("Night city")
        compose.onNodeWithTag(BlockStackerTags.BLOCKS).assertTextContains("Neon tubes")
        compose.onNodeWithTag(BlockStackerTags.STATS_GAMES).performScrollTo().assertTextContains("3")
        compose.onNodeWithTag(BlockStackerTags.STATS_WON).assertTextContains("1")
        compose.onNodeWithTag(BlockStackerTags.STATS_BEST).assertTextContains("9 rows")
    }

    @Test
    fun `presets and game on send straight away`() {
        show()
        click(BlockStackerTags.preset("hard"))
        click(BlockStackerTags.GAME_ON)
        assertEquals(listOf("preset hard", "enabled false"), calls)
    }

    @Test
    fun `custom values show apply and flag a bad value`() {
        show()
        click(BlockStackerTags.PRESET_CUSTOM)
        compose.onNodeWithTag(BlockStackerTags.PRESET_DESCRIPTION).assertTextContains(s(R.string.blockstacker_custom_description))
        // Nothing changed yet.
        compose.onNodeWithTag(BlockStackerTags.APPLY).performScrollTo().assertIsNotEnabled()

        compose.onNodeWithTag(BlockStackerTags.field(DifficultyField.ROWS)).performScrollTo().performTextReplacement("30")
        compose.onNodeWithText(s(R.string.blockstacker_problem_out_of_range, "5", "20")).assertExists()
        compose.onNodeWithTag(BlockStackerTags.APPLY).assertIsNotEnabled()

        compose.onNodeWithTag(BlockStackerTags.field(DifficultyField.ROWS)).performTextReplacement("18")
        compose.onNodeWithText("Row 18 · 1.40/s").performScrollTo().assertIsDisplayed()
        click(BlockStackerTags.APPLY)
        click(BlockStackerTags.CANCEL)
        assertEquals(listOf("custom", "edit ROWS 30", "edit ROWS 18", "apply", "cancel"), calls)
        compose.onNodeWithTag(BlockStackerTags.APPLY).assertDoesNotExist()
    }

    @Test
    fun `picking a theme or mixing a look`() {
        show()
        click(BlockStackerTags.THEME)
        compose.onNodeWithTag("${BlockStackerTags.THEME}.cyanotype").performClick()
        click(BlockStackerTags.BLOCKS)
        compose.onNodeWithTag("${BlockStackerTags.BLOCKS}.candy").performClick()
        assertEquals(listOf("theme cyanotype", "mix city candy"), calls)
    }

    @Test
    fun `a mixed look shows as custom`() {
        ui = ui.copy(full = ui.full!!.copy(settings = server.copy(theme = "custom", background = "blueprint", blocks = "neon")))
        show()
        compose.onNodeWithTag(BlockStackerTags.THEME).performScrollTo().assertTextContains(s(R.string.blockstacker_custom))
        compose.onNodeWithTag(BlockStackerTags.BACKGROUND).assertTextContains("Blueprint")
        compose.onNodeWithTag(BlockStackerTags.BLOCKS).assertTextContains("Neon tubes")
    }

    @Test
    fun `press fires on touch, not on release`() {
        show()
        compose.onNodeWithTag(BlockStackerTags.PRESS).performScrollTo().performTouchInput { down(center) }
        compose.waitForIdle()
        assertEquals(listOf("press"), calls)
        compose.onNodeWithTag(BlockStackerTags.PRESS).performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(listOf("press"), calls)
    }

    @Test
    fun `press is off while the game is off`() {
        ui = ui.copy(full = ui.full!!.copy(settings = server.copy(gameEnabled = false)))
        show()
        compose.onNodeWithTag(BlockStackerTags.PRESS).assertIsNotEnabled()
    }

    @Test
    fun `reset stats asks first`() {
        show()
        click(BlockStackerTags.RESET_STATS)
        compose.onNodeWithText(s(R.string.blockstacker_reset_stats_confirm)).assertIsDisplayed()
        compose.onNodeWithTag(BlockStackerTags.RESET_STATS_CONFIRM).performClick()
        assertEquals(listOf("reset stats"), calls)
    }

    @Test
    fun `reset stats is off with no games`() {
        ui = ui.copy(full = ui.full!!.copy(stats = BlockStackerStats()))
        show()
        compose.onNodeWithTag(BlockStackerTags.RESET_STATS).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag(BlockStackerTags.STATS_BEST).assertTextContains("0 rows")
    }

    @Test
    fun `offline locks the sending controls and shows the badge`() {
        ui = ui.copy(connected = false)
        show()
        compose.onNodeWithText(s(R.string.game_offline)).assertIsDisplayed()
        compose.onNodeWithTag(BlockStackerTags.PRESS).assertIsNotEnabled()
        compose.onNodeWithTag(BlockStackerTags.GAME_ON).assertIsNotEnabled()
        compose.onNodeWithTag(BlockStackerTags.preset("easy")).assertIsNotEnabled()
        // Custom values can still be typed.
        compose.onNodeWithTag(BlockStackerTags.PRESET_CUSTOM).assertIsEnabled()
    }

    @Test
    fun `back goes back`() {
        show()
        compose.onNodeWithContentDescription(s(R.string.cd_back)).performClick()
        assertEquals(listOf("back"), calls)
    }
}
