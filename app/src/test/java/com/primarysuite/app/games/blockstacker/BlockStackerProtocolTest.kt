package com.primarysuite.app.games.blockstacker

import com.primarysuite.app.core.protocol.GameMessage
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockStackerProtocolTest {

    // Captured from the Pi.
    private val serverState = """
        {"type":"block-stacker-game-state","payload":{"settings":{"rows":12,"startSpeed":0.4,"endSpeed":1.4,"speedCurve":1.5,"startWidth":0.4,"perfectTolerance":0.015,"preset":"medium","gameEnabled":true,"theme":"","background":"","blocks":""},
        "presets":[{"id":"easy","name":"Easy","description":"10 rows, wide blocks, a slow start and a forgiving snap.","difficulty":{"rows":10,"startSpeed":0.3,"endSpeed":0.95,"speedCurve":1.3,"startWidth":0.45,"perfectTolerance":0.025}},
        {"id":"medium","name":"Medium","description":"12 rows. Comfortable at the bottom, quick at the top.","difficulty":{"rows":12,"startSpeed":0.4,"endSpeed":1.4,"speedCurve":1.5,"startWidth":0.4,"perfectTolerance":0.015}},
        {"id":"hard","name":"Hard","description":"15 rows, narrow blocks, and a top that flies.","difficulty":{"rows":15,"startSpeed":0.55,"endSpeed":2.1,"speedCurve":1.6,"startWidth":0.34,"perfectTolerance":0.008}}],
        "state":{"totalGamesPlayed":7,"gamesWon":2,"highScore":12,"lastUpdated":"2026-10-11T12:50:04.208462936-06:00"}}}
    """.trimIndent()

    @Test
    fun `parses the full state the server sends`() {
        val full = BlockStackerFullState.parse(GameMessage.decode(serverState)!!.payload)
        assertEquals(BlockStackerSettings(BlockStackerDifficulty.MEDIUM, "medium", true), full.settings)
        assertEquals(listOf("easy", "medium", "hard"), full.presets.map { it.id })
        assertEquals("Hard", full.presets[2].name)
        assertEquals(BlockStackerDifficulty(15, 0.55, 2.1, 1.6, 0.34, 0.008), full.presets[2].difficulty)
        assertEquals(BlockStackerStats(7, 2, 12), full.stats)
    }

    @Test
    fun `missing fields fall back`() {
        val full = BlockStackerFullState.parse(JSONObject())
        assertEquals(BlockStackerDifficulty.MEDIUM, full.settings.difficulty)
        assertEquals("custom", full.settings.preset)
        assertTrue(full.settings.gameEnabled)
        assertTrue(full.presets.isEmpty())
        assertEquals(BlockStackerStats(), full.stats)
    }

    @Test
    fun `update settings sends every field`() {
        val s = BlockStackerSettings(BlockStackerDifficulty(14, 0.5, 2.3, 1.2, 0.35, 0.012), "custom", false, "custom", "arcade", "neon")
        val m = BlockStackerCommands.updateSettings(s)
        assertEquals("block-stacker-update-settings", m.type)
        val p = m.payload
        assertEquals(14, p.getInt("rows"))
        assertEquals(0.5, p.getDouble("startSpeed"), 0.0)
        assertEquals(2.3, p.getDouble("endSpeed"), 0.0)
        assertEquals(1.2, p.getDouble("speedCurve"), 0.0)
        assertEquals(0.35, p.getDouble("startWidth"), 0.0)
        assertEquals(0.012, p.getDouble("perfectTolerance"), 0.0)
        assertEquals("custom", p.getString("preset"))
        assertFalse(p.getBoolean("gameEnabled"))
        assertEquals("custom", p.getString("theme"))
        assertEquals("arcade", p.getString("background"))
        assertEquals("neon", p.getString("blocks"))
        // Round trip.
        assertEquals(s, BlockStackerSettings.parse(p))
    }

    @Test
    fun `reset stats and press`() {
        assertEquals(GameMessage("block-stacker-reset-stats"), BlockStackerCommands.resetStats())
        assertEquals(GameMessage("button-press", JSONObject().put("id", 1)), BlockStackerCommands.press())
    }

    @Test
    fun `speed for row matches the engine`() {
        val d = BlockStackerDifficulty.MEDIUM
        assertEquals(0.4, d.speedForRow(0), 1e-12)
        assertEquals(1.4, d.speedForRow(11), 1e-12)
        // 0.4 + 1.0 * (5/11)^1.5
        assertEquals(0.4 + Math.pow(5.0 / 11, 1.5), d.speedForRow(5), 1e-12)
        assertEquals(1.5, d.firstCrossingSeconds, 1e-12)
        assertEquals(1.4, d.copy(rows = 1).speedForRow(0), 1e-12)
    }

    @Test
    fun `looks resolve like the web`() {
        val base = BlockStackerSettings(BlockStackerDifficulty.MEDIUM, "medium", true)
        // Empty means the default theme.
        BlockStackerLooks.resolve(base).let {
            assertEquals("neon-city", it.theme)
            assertEquals("city", it.background.id)
            assertEquals("neon", it.blocks.id)
        }
        BlockStackerLooks.resolve(base.copy(theme = "cyanotype")).let {
            assertEquals("cyanotype", it.theme)
            assertEquals("blueprint", it.background.id)
            assertEquals("cyanotype", it.blocks.id)
        }
        BlockStackerLooks.resolve(base.copy(theme = "custom", background = "arcade", blocks = "drafting")).let {
            assertEquals("custom", it.theme)
            assertEquals("arcade", it.background.id)
            assertEquals("drafting", it.blocks.id)
        }
        // An unknown id falls back to the theme's.
        BlockStackerLooks.resolve(base.copy(theme = "arcade", background = "moon", blocks = "")).let {
            assertEquals("arcade", it.background.id)
            assertEquals("breakout", it.blocks.id)
        }
    }

    @Test
    fun `the form shows percents and sends fractions`() {
        val form = DifficultyForm.from(BlockStackerDifficulty(15, 0.55, 2.1, 1.6, 0.34, 0.008))
        assertEquals(DifficultyForm("15", "34", "0.55", "2.1", "1.6", "0.8"), form)
        assertEquals(BlockStackerDifficulty(15, 0.55, 2.1, 1.6, 0.34, 0.008), form.toDifficulty())
        assertEquals(0.015, DifficultyForm.from(BlockStackerDifficulty.MEDIUM).with(DifficultyField.TOLERANCE, "1.5").toDifficulty()!!.perfectTolerance, 0.0)
    }

    @Test
    fun `the form flags bad values`() {
        val ok = DifficultyForm.from(BlockStackerDifficulty.MEDIUM)
        assertTrue(ok.isValid)
        val bad = ok
            .with(DifficultyField.ROWS, "12.5")
            .with(DifficultyField.START_WIDTH, "90")
            .with(DifficultyField.START_SPEED, "")
            .with(DifficultyField.END_SPEED, ".")
            .with(DifficultyField.SPEED_CURVE, "0.4")
            .with(DifficultyField.TOLERANCE, "5")
        assertEquals(
            mapOf(
                DifficultyField.ROWS to DifficultyProblem.NOT_A_NUMBER,
                DifficultyField.START_WIDTH to DifficultyProblem.OUT_OF_RANGE,
                DifficultyField.START_SPEED to DifficultyProblem.NOT_A_NUMBER,
                DifficultyField.END_SPEED to DifficultyProblem.NOT_A_NUMBER,
                DifficultyField.SPEED_CURVE to DifficultyProblem.OUT_OF_RANGE,
            ),
            bad.problems(),
        )
        assertNull(bad.toDifficulty())
        assertTrue(ok.with(DifficultyField.ROWS, "20").with(DifficultyField.TOLERANCE, "0").isValid)
        assertFalse(ok.with(DifficultyField.ROWS, "4").isValid)
        assertEquals("15" to "80", DifficultyForm.shownLimit(DifficultyField.START_WIDTH))
        assertEquals("0" to "5", DifficultyForm.shownLimit(DifficultyField.TOLERANCE))
    }

    @Test
    fun `number drafts`() {
        assertTrue(DifficultyForm.isNumberDraft(""))
        assertTrue(DifficultyForm.isNumberDraft("1."))
        assertFalse(DifficultyForm.isNumberDraft("1.2.3"))
        assertFalse(DifficultyForm.isNumberDraft("-1"))
        assertFalse(DifficultyForm.isNumberDraft("1e3"))
    }
}
