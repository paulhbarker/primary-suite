package com.primarysuite.app.games.blockstacker

/**
 * The looks the display knows, copied from
 * `frontend/src/games/block-stacker/themes/index.ts`. The display owns them and
 * the server only stores the ids, so a new theme there needs adding here too.
 */
object BlockStackerLooks {
    data class Look(val id: String, val name: String)

    data class Theme(val id: String, val name: String, val description: String, val background: String, val blocks: String)

    val BACKGROUNDS = listOf(
        Look("city", "Night city"),
        Look("arcade", "Arcade cabinet"),
        Look("blueprint", "Blueprint"),
    )

    val BLOCK_STYLES = listOf(
        Look("breakout", "Breakout bricks"),
        Look("vector-crt", "Vector CRT"),
        Look("drafting", "Drafting blocks"),
        Look("cyanotype", "Cyanotype paper"),
        Look("neon", "Neon tubes"),
        Look("candy", "Candy gloss"),
    )

    val THEMES = listOf(
        Theme("neon-city", "Neon city", "Glowing neon tubes over the city.", "city", "neon"),
        Theme("arcade", "Arcade", "Breakout bricks in the cabinet.", "arcade", "breakout"),
        Theme("arcade-vector", "Vector arcade", "Phosphor outlines with scanlines.", "arcade", "vector-crt"),
        Theme("candy-arcade", "Candy arcade", "Glossy candy slabs in the cabinet.", "arcade", "candy"),
        Theme("blueprint", "Blueprint", "White-line drafting blocks.", "blueprint", "drafting"),
        Theme("cyanotype", "Cyanotype", "Pale print-paper slabs.", "blueprint", "cyanotype"),
    )

    val DEFAULT_THEME = THEMES[0]

    /** What the display shows for these settings: the theme ("custom" when mixed), its background and its blocks. */
    data class Resolved(val theme: String, val background: Look, val blocks: Look)

    /** Like `resolveLook` and ThemeCard's preset in the web code. */
    fun resolve(s: BlockStackerSettings): Resolved {
        val theme = THEMES.firstOrNull { it.id == s.theme } ?: DEFAULT_THEME
        return Resolved(
            theme = if (s.theme == BlockStackerProtocol.CUSTOM) BlockStackerProtocol.CUSTOM else theme.id,
            background = BACKGROUNDS.firstOrNull { it.id == s.background }
                ?: BACKGROUNDS.firstOrNull { it.id == theme.background } ?: BACKGROUNDS[0],
            blocks = BLOCK_STYLES.firstOrNull { it.id == s.blocks }
                ?: BLOCK_STYLES.firstOrNull { it.id == theme.blocks } ?: BLOCK_STYLES[0],
        )
    }
}
