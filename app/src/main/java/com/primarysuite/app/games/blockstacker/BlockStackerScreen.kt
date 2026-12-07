package com.primarysuite.app.games.blockstacker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.primarysuite.app.R
import com.primarysuite.app.core.ui.OfflineBadge
import com.primarysuite.app.core.ui.Picker
import com.primarysuite.app.core.ui.PickerOption
import com.primarysuite.app.core.ui.PressButton
import com.primarysuite.app.ui.theme.AppColors
import java.util.Locale
import kotlin.math.max

object BlockStackerTags {
    const val CONNECTING = "blockStacker.connecting"
    const val GAME_ON = "blockStacker.gameOn"
    const val PRESS = "blockStacker.press"
    const val PRESET_CUSTOM = "blockStacker.preset.custom"
    const val PRESET_DESCRIPTION = "blockStacker.preset.description"
    const val CHART = "blockStacker.chart"
    const val APPLY = "blockStacker.apply"
    const val CANCEL = "blockStacker.cancel"
    const val THEME = "blockStacker.theme"
    const val BACKGROUND = "blockStacker.background"
    const val BLOCKS = "blockStacker.blocks"
    const val STATS_GAMES = "blockStacker.stats.games"
    const val STATS_WON = "blockStacker.stats.won"
    const val STATS_BEST = "blockStacker.stats.best"
    const val RESET_STATS = "blockStacker.resetStats"
    const val RESET_STATS_CONFIRM = "blockStacker.resetStats.confirm"

    fun preset(id: String) = "blockStacker.preset.$id"
    fun field(f: DifficultyField) = "blockStacker.field.${f.name.lowercase()}"
}

/** What the screen can ask for. */
data class BlockStackerActions(
    val onChoosePreset: (BlockStackerPreset) -> Unit = {},
    val onStartCustom: () -> Unit = {},
    val onEditField: (DifficultyField, String) -> Unit = { _, _ -> },
    val onApplyCustom: () -> Unit = {},
    val onCancelCustom: () -> Unit = {},
    val onChooseTheme: (String) -> Unit = {},
    val onMixLook: (background: String, blocks: String) -> Unit = { _, _ -> },
    val onSetGameEnabled: (Boolean) -> Unit = {},
    val onPress: () -> Unit = {},
    val onResetStats: () -> Unit = {},
    val onBack: () -> Unit = {},
)

/** Wires the screen to its view model. */
@Composable
fun BlockStackerRoute(vm: BlockStackerViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    BlockStackerScreen(
        ui = ui,
        snackbar = snackbar,
        actions = BlockStackerActions(
            onChoosePreset = vm::choosePreset,
            onStartCustom = vm::startCustom,
            onEditField = vm::editField,
            onApplyCustom = vm::applyCustom,
            onCancelCustom = vm::cancelCustom,
            onChooseTheme = vm::chooseTheme,
            onMixLook = vm::mixLook,
            onSetGameEnabled = vm::setGameEnabled,
            onPress = vm::press,
            onResetStats = vm::resetStats,
            onBack = onBack,
        ),
    )
}

/** The web admin (`admin/Admin.tsx`), one card under another. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockStackerScreen(ui: BlockStackerUiState, snackbar: SnackbarHostState, actions: BlockStackerActions) {
    Scaffold(
        containerColor = AppColors.Background,
        contentColor = AppColors.OnSurface,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.blockstacker_title))
                        if (!ui.connected && ui.full != null) OfflineBadge(stringResource(R.string.game_offline))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.cd_back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AppColors.Background),
            )
        },
    ) { padding ->
        val full = ui.full
        if (full == null) {
            // Nothing to show until the server has sent its state.
            Box(Modifier.fillMaxSize().padding(padding).testTag(BlockStackerTags.CONNECTING), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(4.dp))
                    Text(stringResource(R.string.blockstacker_connecting), color = AppColors.OnSurfaceMedium)
                }
            }
            return@Scaffold
        }

        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // The game card comes first here: it's what the host reaches for mid-game.
                GameCard(full.settings, ui.connected, actions)
                DifficultyCard(ui, full, actions)
                ThemeCard(full.settings, ui.connected, actions)
                StatsCard(full.stats, ui.connected, actions.onResetStats)
            }
        }
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(AppColors.Surface, RoundedCornerShape(12.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun Title(text: String) = Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) = Text(text, color = AppColors.OnSurfaceMedium, fontSize = 13.sp, modifier = modifier)

@Composable
private fun GameCard(settings: BlockStackerSettings, connected: Boolean, actions: BlockStackerActions) {
    Card {
        Title(stringResource(R.string.blockstacker_game_title))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.blockstacker_game_on), fontSize = 16.sp)
                Hint(stringResource(R.string.blockstacker_game_on_help))
            }
            Switch(
                checked = settings.gameEnabled,
                onCheckedChange = actions.onSetGameEnabled,
                enabled = connected,
                modifier = Modifier.testTag(BlockStackerTags.GAME_ON),
                colors = SwitchDefaults.colors(checkedTrackColor = AppColors.PrimaryGreen, checkedThumbColor = AppColors.OnPrimary),
            )
        }
        // Fires on touch, like the arcade buttons.
        PressButton(
            text = stringResource(R.string.blockstacker_press),
            onPress = actions.onPress,
            enabled = connected && settings.gameEnabled,
            minHeight = 72.dp,
            fontSize = 20.sp,
            modifier = Modifier.testTag(BlockStackerTags.PRESS),
        )
        Hint(stringResource(R.string.blockstacker_press_help))
    }
}

@Composable
private fun DifficultyCard(ui: BlockStackerUiState, full: BlockStackerFullState, actions: BlockStackerActions) {
    val active = ui.activePreset
    val shown = ui.shownDifficulty
    val focus = LocalFocusManager.current
    Card {
        Title(stringResource(R.string.blockstacker_difficulty_title))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            full.presets.forEach { p ->
                PresetButton(p.name, active == p.id, ui.connected, BlockStackerTags.preset(p.id), Modifier.weight(1f)) { actions.onChoosePreset(p) }
            }
            PresetButton(
                stringResource(R.string.blockstacker_custom),
                active == BlockStackerProtocol.CUSTOM,
                enabled = true,
                tag = BlockStackerTags.PRESET_CUSTOM,
                modifier = Modifier.weight(1f),
                onClick = actions.onStartCustom,
            )
        }
        Hint(
            full.presets.firstOrNull { it.id == active }?.description ?: stringResource(R.string.blockstacker_custom_description),
            Modifier.testTag(BlockStackerTags.PRESET_DESCRIPTION),
        )

        SpeedChart(shown)

        val problems = ui.form.problems()
        val crossing = String.format(Locale.US, "%.1f", shown.firstCrossingSeconds)
        val fields = listOf(
            Triple(DifficultyField.ROWS, R.string.blockstacker_rows, stringResource(R.string.blockstacker_rows_help)),
            Triple(DifficultyField.START_WIDTH, R.string.blockstacker_start_width, stringResource(R.string.blockstacker_start_width_help)),
            Triple(DifficultyField.START_SPEED, R.string.blockstacker_start_speed, stringResource(R.string.blockstacker_start_speed_help, crossing)),
            Triple(DifficultyField.END_SPEED, R.string.blockstacker_end_speed, stringResource(R.string.blockstacker_end_speed_help)),
            Triple(DifficultyField.SPEED_CURVE, R.string.blockstacker_speed_curve, stringResource(R.string.blockstacker_speed_curve_help)),
            Triple(DifficultyField.TOLERANCE, R.string.blockstacker_tolerance, stringResource(R.string.blockstacker_tolerance_help)),
        )
        fields.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { (field, label, hint) ->
                    NumberField(field, stringResource(label), hint, ui.form.text(field), problems[field], Modifier.weight(1f)) {
                        actions.onEditField(field, it)
                    }
                }
            }
        }

        if (ui.editing) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { focus.clearFocus(); actions.onApplyCustom() },
                    enabled = ui.connected && ui.dirty && problems.isEmpty(),
                    modifier = Modifier.heightIn(min = 48.dp).testTag(BlockStackerTags.APPLY),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.PrimaryGreen, contentColor = AppColors.OnPrimary),
                ) { Text(stringResource(R.string.blockstacker_apply), fontWeight = FontWeight.SemiBold) }
                OutlinedButton(
                    onClick = { focus.clearFocus(); actions.onCancelCustom() },
                    modifier = Modifier.heightIn(min = 48.dp).testTag(BlockStackerTags.CANCEL),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.OnSurface),
                ) { Text(stringResource(R.string.blockstacker_cancel)) }
            }
        }
        Hint(stringResource(R.string.blockstacker_difficulty_note))
    }
}

@Composable
private fun PresetButton(text: String, active: Boolean, enabled: Boolean, tag: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = if (active) {
        ButtonDefaults.buttonColors(containerColor = AppColors.PrimaryGreen, contentColor = AppColors.OnPrimary)
    } else {
        ButtonDefaults.buttonColors(containerColor = AppColors.SurfaceVariant, contentColor = AppColors.OnSurface)
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp).semantics { selected = active }.testTag(tag),
        shape = RoundedCornerShape(8.dp),
        colors = colors,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp),
    ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1) }
}

/** One bar per row: how fast the block in that row moves. */
@Composable
private fun SpeedChart(d: BlockStackerDifficulty) {
    val rows = max(1, d.rows)
    val speeds = List(rows) { d.speedForRow(it) }
    val top = maxOf(BlockStackerLimits.END_SPEED.max / 2, speeds.max())
    fun speed(v: Double) = String.format(Locale.US, "%.2f", v)
    val description = stringResource(R.string.cd_blockstacker_chart, speed(speeds.first()), speed(speeds.last()))
    val bar = AppColors.PrimaryGreen
    Column {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(80.dp)
                .background(AppColors.SurfaceVariant, RoundedCornerShape(8.dp))
                .padding(8.dp)
                .semantics { contentDescription = description; role = Role.Image }
                .testTag(BlockStackerTags.CHART),
        ) {
            val gap = 3.dp.toPx()
            val w = (size.width - gap * (rows - 1)) / rows
            speeds.forEachIndexed { r, v ->
                val h = size.height * max(0.04, v / top).toFloat()
                drawRoundRect(
                    color = bar.copy(alpha = 0.45f + 0.55f * r / max(1, rows - 1)),
                    topLeft = Offset(r * (w + gap), size.height - h),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Hint(stringResource(R.string.blockstacker_chart_row, 1, speed(speeds.first())))
            Hint(stringResource(R.string.blockstacker_chart_row, rows, speed(speeds.last())))
        }
    }
}

@Composable
private fun NumberField(
    field: DifficultyField,
    label: String,
    hint: String,
    value: String,
    problem: DifficultyProblem?,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    val (lo, hi) = DifficultyForm.shownLimit(field)
    val suffix = when {
        field.isPercent -> "%"
        field == DifficultyField.START_SPEED || field == DifficultyField.END_SPEED -> "/s"
        else -> null
    }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, maxLines = 1) },
        suffix = suffix?.let { { Text(it) } },
        isError = problem != null,
        supportingText = {
            Text(
                when (problem) {
                    DifficultyProblem.NOT_A_NUMBER -> stringResource(
                        if (field == DifficultyField.ROWS) R.string.blockstacker_problem_not_whole else R.string.blockstacker_problem_not_a_number,
                    )
                    DifficultyProblem.OUT_OF_RANGE -> stringResource(R.string.blockstacker_problem_out_of_range, lo, hi)
                    null -> hint
                },
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (field == DifficultyField.ROWS) KeyboardType.Number else KeyboardType.Decimal),
        modifier = modifier.testTag(BlockStackerTags.field(field)),
    )
}

@Composable
private fun ThemeCard(settings: BlockStackerSettings, connected: Boolean, actions: BlockStackerActions) {
    val look = BlockStackerLooks.resolve(settings)
    val custom = look.theme == BlockStackerProtocol.CUSTOM
    val customLabel = stringResource(R.string.blockstacker_custom)
    val themes = BlockStackerLooks.THEMES.map { PickerOption(it.id, it.name) } +
        if (custom) listOf(PickerOption(BlockStackerProtocol.CUSTOM, customLabel)) else emptyList()
    Card {
        Title(stringResource(R.string.blockstacker_theme_title))
        Picker(
            label = stringResource(R.string.blockstacker_theme_preset),
            options = themes,
            selected = look.theme,
            onSelect = { if (it != BlockStackerProtocol.CUSTOM) actions.onChooseTheme(it) },
            tag = BlockStackerTags.THEME,
            enabled = connected,
            modifier = Modifier.fillMaxWidth(),
        )
        Hint(
            BlockStackerLooks.THEMES.firstOrNull { it.id == look.theme }?.description
                ?: stringResource(R.string.blockstacker_theme_custom_description),
        )
        HorizontalDivider(color = AppColors.Outline)
        Text(stringResource(R.string.blockstacker_customize), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Picker(
                label = stringResource(R.string.blockstacker_background),
                options = BlockStackerLooks.BACKGROUNDS.map { PickerOption(it.id, it.name) },
                selected = look.background.id,
                onSelect = { actions.onMixLook(it, look.blocks.id) },
                tag = BlockStackerTags.BACKGROUND,
                enabled = connected,
                modifier = Modifier.weight(1f),
            )
            Picker(
                label = stringResource(R.string.blockstacker_blocks),
                options = BlockStackerLooks.BLOCK_STYLES.map { PickerOption(it.id, it.name) },
                selected = look.blocks.id,
                onSelect = { actions.onMixLook(look.background.id, it) },
                tag = BlockStackerTags.BLOCKS,
                enabled = connected,
                modifier = Modifier.weight(1f),
            )
        }
        Hint(stringResource(R.string.blockstacker_theme_note))
    }
}

@Composable
private fun StatsCard(stats: BlockStackerStats, connected: Boolean, onReset: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Card {
        Title(stringResource(R.string.blockstacker_stats_title))
        // Equal heights when a label wraps.
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(stringResource(R.string.blockstacker_stats_games), stats.totalGamesPlayed.toString(), BlockStackerTags.STATS_GAMES, Modifier.weight(1f))
            Stat(stringResource(R.string.blockstacker_stats_won), stats.gamesWon.toString(), BlockStackerTags.STATS_WON, Modifier.weight(1f))
            Stat(
                stringResource(R.string.blockstacker_stats_best),
                pluralStringResource(R.plurals.blockstacker_stats_rows, stats.highScore, stats.highScore),
                BlockStackerTags.STATS_BEST,
                Modifier.weight(1f),
            )
        }
        OutlinedButton(
            onClick = { confirming = true },
            enabled = connected && stats.totalGamesPlayed > 0,
            modifier = Modifier.testTag(BlockStackerTags.RESET_STATS),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.OnSurface),
        ) { Text(stringResource(R.string.blockstacker_reset_stats)) }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.blockstacker_reset_stats_confirm)) },
            text = { Text(stringResource(R.string.blockstacker_reset_stats_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        onReset()
                    },
                    modifier = Modifier.testTag(BlockStackerTags.RESET_STATS_CONFIRM),
                ) { Text(stringResource(R.string.blockstacker_reset), color = AppColors.Error) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.blockstacker_cancel)) } },
        )
    }
}

@Composable
private fun Stat(label: String, value: String, tag: String, modifier: Modifier) {
    Column(
        modifier
            .fillMaxHeight()
            .background(AppColors.SurfaceVariant, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {}
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(label, color = AppColors.OnSurfaceMedium, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}
