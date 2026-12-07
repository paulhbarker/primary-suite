package com.primarysuite.app.games.stateswitch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.primarysuite.app.ui.theme.PrimarySuiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class StateSwitchDisplayTest {

    @get:Rule
    val compose = createComposeRule()

    private val settings = StateSwitchSettings("fast-slow", 2.5f, limitEnabled = false, limit = 20)
    private var ui by mutableStateOf(StateSwitchUiState(connected = true, settings = settings))

    private var exits = 0

    private fun show() {
        compose.setContent { PrimarySuiteTheme { StateSwitchDisplay(ui, onExit = { exits++ }) } }
    }

    @Test
    fun `a tap goes back to the admin`() {
        show()
        compose.onNodeWithTag(StateSwitchDisplayTags.ROOT).performClick()
        assertEquals(1, exits)
    }

    @Test
    fun `sides follow the web display's order`() {
        assertEquals("Slow", StateSlides.of("fast-slow", 0)?.word)
        assertEquals("Fast", StateSlides.of("fast-slow", 1)?.word)
        assertEquals("Go", StateSlides.of("go-stop", 0)?.word)
        assertEquals("Legato", StateSlides.of("staccato-legato", 0)?.word)
        assertEquals("Marching", StateSlides.of("clapping-marching", 0)?.word)
        assertEquals("Standing", StateSlides.of("standing-sitting", 0)?.word)
        assertEquals("Boys", StateSlides.of("boys-girls", 0)?.word)
        assertEquals("Kids", StateSlides.of("teachers-kids", 1)?.word)
    }

    @Test
    fun `every pair has two different sides`() {
        GameType.entries.filter { it != GameType.RANDOM }.forEach { type ->
            val a = StateSlides.of(type.slug, 0)!!
            val b = StateSlides.of(type.slug, 1)!!
            assertNotEquals(type.slug, a.word, b.word)
        }
    }

    @Test
    fun `random shows the server's slide and starts on Go`() {
        assertEquals("Everyone", StateSlides.of("random", 1, "everyone")?.word)
        assertEquals("Stop", StateSlides.of("random", 0, "stop")?.word)
        assertEquals("Go", StateSlides.of("random", 0, "")?.word)
    }

    @Test
    fun `every slide the server can pick has art`() {
        // backend/cmd/state_switch_random.go
        listOf(
            "go", "stop", "sitting", "standing", "singing", "humming", "loud", "soft", "slow", "fast",
            "legato", "staccato", "clapping", "marching", "everyone", "boys", "girls", "teachers", "kids", "left", "right",
        ).forEach { assertEquals(it, it, StateSlides.byName[it]?.word?.lowercase()) }
    }

    @Test
    fun `unknown games and slides show nothing, like the web`() {
        assertNull(StateSlides.of("mystery", 0))
        assertNull(StateSlides.of("fast-slow", 2))
        assertNull(StateSlides.of("random", 0, "mystery"))
    }

    @Test
    fun `shows the current side and follows the server`() {
        show()
        compose.onNodeWithTag(StateSwitchDisplayTags.WORD, useUnmergedTree = true).assertContentDescriptionEquals("Slow")
        ui = ui.copy(state = StateSwitchState(actuations = 1, current = 1))
        compose.onNodeWithTag(StateSwitchDisplayTags.WORD, useUnmergedTree = true).assertContentDescriptionEquals("Fast")
        ui = ui.copy(settings = settings.copy(game = "left-right"))
        compose.onNodeWithTag(StateSwitchDisplayTags.WORD, useUnmergedTree = true).assertContentDescriptionEquals("Right")
    }

    @Test
    fun `random follows the server's slide`() {
        ui = ui.copy(settings = settings.copy(game = "random"))
        show()
        compose.onNodeWithTag(StateSwitchDisplayTags.WORD, useUnmergedTree = true).assertContentDescriptionEquals("Go")
        compose.onNodeWithTag(StateSwitchDisplayTags.IMAGE, useUnmergedTree = true).assertExists()
        ui = ui.copy(state = StateSwitchState(actuations = 1, current = 1, slide = "standing"))
        compose.onNodeWithTag(StateSwitchDisplayTags.WORD, useUnmergedTree = true).assertContentDescriptionEquals("Standing")
    }

    @Test
    fun `unknown games show a blank screen`() {
        ui = ui.copy(settings = settings.copy(game = "mystery"))
        show()
        compose.onNodeWithTag(StateSwitchDisplayTags.ROOT).assertExists()
        compose.onNodeWithTag(StateSwitchDisplayTags.WORD, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(StateSwitchDisplayTags.IMAGE, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `waits for the server's settings`() {
        ui = StateSwitchUiState()
        show()
        compose.onNodeWithText("Connecting…", useUnmergedTree = true).assertExists()
    }
}
