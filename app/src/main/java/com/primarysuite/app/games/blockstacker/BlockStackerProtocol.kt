package com.primarysuite.app.games.blockstacker

import com.primarysuite.app.core.protocol.GameMessage
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.pow

/**
 * The Block Stacker protocol, from `backend/cmd/block_stacker.go` and the web
 * admin (`frontend/src/games/block-stacker/admin/Admin.tsx`).
 *
 * The game runs on the display. The server stores the settings and the stats,
 * forwards button presses, and sends `block-stacker-game-state` on connect and
 * after every change.
 */
object BlockStackerProtocol {
    const val GAME_STATE = "block-stacker-game-state"
    const val UPDATE_SETTINGS = "block-stacker-update-settings"
    const val RESET_STATS = "block-stacker-reset-stats"
    const val BUTTON_PRESS = "button-press"

    const val CUSTOM = "custom"
}

/** A closed range for one difficulty value. */
data class Limit(val min: Double, val max: Double)

/**
 * The limits the server clamps custom values to: `LIMITS` in
 * `frontend/src/games/block-stacker/types.ts` and `normalize` in the Go code.
 * Change them in all three places.
 */
object BlockStackerLimits {
    val ROWS = Limit(5.0, 20.0)
    val START_SPEED = Limit(0.1, 4.0)
    val END_SPEED = Limit(0.1, 4.0)
    val SPEED_CURVE = Limit(0.5, 3.0)
    val START_WIDTH = Limit(0.15, 0.8)
    val PERFECT_TOLERANCE = Limit(0.0, 0.05)
}

/**
 * How a game plays. Speeds are in field widths per second and widths are
 * fractions of the field width.
 */
data class BlockStackerDifficulty(
    /** Rows from the floor to the top. Filling them all wins. */
    val rows: Int,
    /** Speed of the first block. */
    val startSpeed: Double,
    /** Speed of the block in the top row. */
    val endSpeed: Double,
    /** 1 is a straight climb; above 1 stays gentle low down and gets steep near the top. */
    val speedCurve: Double,
    /** Width of the first block. */
    val startWidth: Double,
    /** A drop this close to the block below loses nothing. */
    val perfectTolerance: Double,
) {
    /** How fast the block in [row] (0 is the bottom) moves, like `speedForRow` in engine.ts. */
    fun speedForRow(row: Int): Double {
        val p = if (rows <= 1) 1.0 else (row.toDouble() / (rows - 1)).coerceIn(0.0, 1.0)
        return startSpeed + (endSpeed - startSpeed) * p.pow(speedCurve)
    }

    /** Seconds for the first block to cross the field. */
    val firstCrossingSeconds: Double get() = (1 - startWidth) / startSpeed

    fun putInto(o: JSONObject): JSONObject = o
        .put("rows", rows)
        .put("startSpeed", startSpeed)
        .put("endSpeed", endSpeed)
        .put("speedCurve", speedCurve)
        .put("startWidth", startWidth)
        .put("perfectTolerance", perfectTolerance)

    companion object {
        /** The server's default (Easy), used for anything missing from a message. */
        val DEFAULT = BlockStackerDifficulty(12, 0.4, 1.4, 1.5, 0.4, 0.015)

        fun parse(p: JSONObject?): BlockStackerDifficulty {
            val d = DEFAULT
            if (p == null) return d
            return BlockStackerDifficulty(
                rows = p.optInt("rows", d.rows),
                startSpeed = p.optDouble("startSpeed", d.startSpeed),
                endSpeed = p.optDouble("endSpeed", d.endSpeed),
                speedCurve = p.optDouble("speedCurve", d.speedCurve),
                startWidth = p.optDouble("startWidth", d.startWidth),
                perfectTolerance = p.optDouble("perfectTolerance", d.perfectTolerance),
            )
        }
    }
}

/**
 * Everything the server stores. [preset] is "easy", "medium", "hard" or
 * "custom". [theme] is a theme id, "custom" when the background and blocks were
 * mixed by hand, or "" for the display's default. Unknown look ids fall back to
 * the theme's (see [BlockStackerLooks.resolve]).
 */
data class BlockStackerSettings(
    val difficulty: BlockStackerDifficulty,
    val preset: String,
    val gameEnabled: Boolean,
    val theme: String = "",
    val background: String = "",
    val blocks: String = "",
) {
    /** All the fields, as the web admin sends them on every change. */
    fun toJson(): JSONObject = difficulty.putInto(JSONObject())
        .put("preset", preset)
        .put("gameEnabled", gameEnabled)
        .put("theme", theme)
        .put("background", background)
        .put("blocks", blocks)

    companion object {
        fun parse(p: JSONObject?) = BlockStackerSettings(
            difficulty = BlockStackerDifficulty.parse(p),
            preset = p?.optString("preset", "")?.ifEmpty { null } ?: BlockStackerProtocol.CUSTOM,
            gameEnabled = p?.optBoolean("gameEnabled", true) ?: true,
            theme = p?.optString("theme", "") ?: "",
            background = p?.optString("background", "") ?: "",
            blocks = p?.optString("blocks", "") ?: "",
        )
    }
}

/** A difficulty preset. The server owns them and sends them with the state. */
data class BlockStackerPreset(val id: String, val name: String, val description: String, val difficulty: BlockStackerDifficulty) {
    companion object {
        fun parse(p: JSONObject) = BlockStackerPreset(
            id = p.optString("id"),
            name = p.optString("name"),
            description = p.optString("description"),
            difficulty = BlockStackerDifficulty.parse(p.optJSONObject("difficulty")),
        )
    }
}

data class BlockStackerStats(
    val totalGamesPlayed: Int = 0,
    val gamesWon: Int = 0,
    /** Most rows stacked in one game. */
    val highScore: Int = 0,
) {
    companion object {
        fun parse(p: JSONObject?) = BlockStackerStats(
            totalGamesPlayed = p?.optInt("totalGamesPlayed", 0) ?: 0,
            gamesWon = p?.optInt("gamesWon", 0) ?: 0,
            highScore = p?.optInt("highScore", 0) ?: 0,
        )
    }
}

/** The payload of `block-stacker-game-state`. */
data class BlockStackerFullState(
    val settings: BlockStackerSettings,
    val presets: List<BlockStackerPreset>,
    val stats: BlockStackerStats,
) {
    companion object {
        fun parse(p: JSONObject) = BlockStackerFullState(
            settings = BlockStackerSettings.parse(p.optJSONObject("settings")),
            presets = p.optJSONArray("presets").objects().map(BlockStackerPreset::parse).filter { it.id.isNotEmpty() },
            stats = BlockStackerStats.parse(p.optJSONObject("state")),
        )

        private fun JSONArray?.objects(): List<JSONObject> =
            if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    }
}

/** Messages the admin sends. */
object BlockStackerCommands {
    fun updateSettings(s: BlockStackerSettings) = GameMessage(BlockStackerProtocol.UPDATE_SETTINGS, s.toJson())

    fun resetStats() = GameMessage(BlockStackerProtocol.RESET_STATS)

    /** A press, as the web's "Press the button" sends it: `{id: 1}`. */
    fun press() = GameMessage(BlockStackerProtocol.BUTTON_PRESS, JSONObject().put("id", 1))
}
