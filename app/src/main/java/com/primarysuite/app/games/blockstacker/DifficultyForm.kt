package com.primarysuite.app.games.blockstacker

import java.math.BigDecimal
import java.math.RoundingMode

/** The custom difficulty fields. */
enum class DifficultyField { ROWS, START_WIDTH, START_SPEED, END_SPEED, SPEED_CURVE, TOLERANCE }

/** Why a field is not acceptable. */
enum class DifficultyProblem { NOT_A_NUMBER, OUT_OF_RANGE }

/**
 * The custom difficulty as the host types it. Widths and the snap are in
 * percent, as on the web admin; speeds and the curve as they are sent. Text,
 * so half-typed values are fine. The web clamps instead; here a value out of
 * range is flagged and Apply waits for a good one.
 */
data class DifficultyForm(
    val rows: String,
    val startWidth: String,
    val startSpeed: String,
    val endSpeed: String,
    val speedCurve: String,
    val tolerance: String,
) {
    fun text(field: DifficultyField): String = when (field) {
        DifficultyField.ROWS -> rows
        DifficultyField.START_WIDTH -> startWidth
        DifficultyField.START_SPEED -> startSpeed
        DifficultyField.END_SPEED -> endSpeed
        DifficultyField.SPEED_CURVE -> speedCurve
        DifficultyField.TOLERANCE -> tolerance
    }

    fun with(field: DifficultyField, text: String): DifficultyForm = when (field) {
        DifficultyField.ROWS -> copy(rows = text)
        DifficultyField.START_WIDTH -> copy(startWidth = text)
        DifficultyField.START_SPEED -> copy(startSpeed = text)
        DifficultyField.END_SPEED -> copy(endSpeed = text)
        DifficultyField.SPEED_CURVE -> copy(speedCurve = text)
        DifficultyField.TOLERANCE -> copy(tolerance = text)
    }

    /** The value as sent (a fraction for the percent fields), or null if the text isn't a number. */
    private fun value(field: DifficultyField): BigDecimal? {
        val n = text(field).trim().toBigDecimalOrNull() ?: return null
        if (n.abs() > BigDecimal(1_000_000)) return null
        return if (field.isPercent) n.movePointLeft(2) else n
    }

    fun problems(): Map<DifficultyField, DifficultyProblem> {
        val out = linkedMapOf<DifficultyField, DifficultyProblem>()
        for (f in DifficultyField.entries) {
            val v = value(f)
            when {
                v == null -> out[f] = DifficultyProblem.NOT_A_NUMBER
                f == DifficultyField.ROWS && v.stripTrailingZeros().scale() > 0 -> out[f] = DifficultyProblem.NOT_A_NUMBER
                v.toDouble() < f.limit.min - 1e-9 || v.toDouble() > f.limit.max + 1e-9 -> out[f] = DifficultyProblem.OUT_OF_RANGE
            }
        }
        return out
    }

    val isValid: Boolean get() = problems().isEmpty()

    /** The difficulty to send, or null while any field is bad. */
    fun toDifficulty(): BlockStackerDifficulty? {
        if (!isValid) return null
        fun d(f: DifficultyField) = value(f)!!.toDouble()
        return BlockStackerDifficulty(
            rows = value(DifficultyField.ROWS)!!.toInt(),
            startSpeed = d(DifficultyField.START_SPEED),
            endSpeed = d(DifficultyField.END_SPEED),
            speedCurve = d(DifficultyField.SPEED_CURVE),
            startWidth = d(DifficultyField.START_WIDTH),
            perfectTolerance = d(DifficultyField.TOLERANCE),
        )
    }

    companion object {
        fun from(d: BlockStackerDifficulty) = DifficultyForm(
            rows = d.rows.toString(),
            // The web shows whole percent for the width and one decimal for the snap.
            startWidth = plain(BigDecimal(d.startWidth.toString()).movePointRight(2).setScale(0, RoundingMode.HALF_UP)),
            startSpeed = plain(BigDecimal(d.startSpeed.toString())),
            endSpeed = plain(BigDecimal(d.endSpeed.toString())),
            speedCurve = plain(BigDecimal(d.speedCurve.toString())),
            tolerance = plain(BigDecimal(d.perfectTolerance.toString()).movePointRight(2).setScale(1, RoundingMode.HALF_UP)),
        )

        private fun plain(n: BigDecimal): String = n.stripTrailingZeros().toPlainString()

        /** Whether [text] is something a number field should accept while typing. */
        fun isNumberDraft(text: String): Boolean =
            text.length <= 8 && text.all { it.isDigit() || it == '.' } && text.count { it == '.' } <= 1

        /** A limit as the field shows it: "5" to "20", "15" to "80" (%). */
        fun shownLimit(field: DifficultyField): Pair<String, String> {
            fun s(v: Double) = plain(BigDecimal(v.toString()).let { if (field.isPercent) it.movePointRight(2) else it })
            return s(field.limit.min) to s(field.limit.max)
        }
    }
}

val DifficultyField.isPercent: Boolean get() = this == DifficultyField.START_WIDTH || this == DifficultyField.TOLERANCE

val DifficultyField.limit: Limit
    get() = when (this) {
        DifficultyField.ROWS -> BlockStackerLimits.ROWS
        DifficultyField.START_WIDTH -> BlockStackerLimits.START_WIDTH
        DifficultyField.START_SPEED -> BlockStackerLimits.START_SPEED
        DifficultyField.END_SPEED -> BlockStackerLimits.END_SPEED
        DifficultyField.SPEED_CURVE -> BlockStackerLimits.SPEED_CURVE
        DifficultyField.TOLERANCE -> BlockStackerLimits.PERFECT_TOLERANCE
    }
