package com.primarysuite.app.games.blockstacker

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.primarysuite.app.core.net.GameConnection
import com.primarysuite.app.core.net.GameSocketFactory
import com.primarysuite.app.core.net.SocketEvent
import com.primarysuite.app.core.net.WebSocketConnectionState
import com.primarysuite.app.core.protocol.GameMessage
import com.primarysuite.app.core.wifi.WifiConnectionState
import com.primarysuite.app.core.wifi.WifiConnector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * What the Block Stacker screen shows. [full] is the server's last state, null
 * until it arrives. [form] is the custom difficulty; it follows the server
 * until the host starts [editing] it.
 */
data class BlockStackerUiState(
    val connected: Boolean = false,
    val full: BlockStackerFullState? = null,
    val form: DifficultyForm = DifficultyForm.from(BlockStackerDifficulty.DEFAULT),
    val editing: Boolean = false,
) {
    /** The highlighted preset button: the server's, or "custom" while editing. */
    val activePreset: String
        get() = if (editing) BlockStackerProtocol.CUSTOM else full?.settings?.preset ?: ""

    /** The difficulty the chart and the hints describe. */
    val shownDifficulty: BlockStackerDifficulty
        get() {
            val server = full?.settings?.difficulty ?: BlockStackerDifficulty.DEFAULT
            return if (editing) form.toDifficulty() ?: server else server
        }

    /** The custom values differ from the server's, so Apply has something to send. */
    val dirty: Boolean
        get() {
            val server = full?.settings?.difficulty ?: return false
            val d = form.toDifficulty() ?: return true
            return !d.sameAs(server)
        }
}

/** Equal to within rounding, like the web's `sameDifficulty`. */
fun BlockStackerDifficulty.sameAs(o: BlockStackerDifficulty): Boolean =
    rows == o.rows &&
        listOf(startSpeed to o.startSpeed, endSpeed to o.endSpeed, speedCurve to o.speedCurve, startWidth to o.startWidth, perfectTolerance to o.perfectTolerance)
            .all { (a, b) -> abs(a - b) < 1e-9 }

/**
 * Runs the Block Stacker admin over `/ws/block-stacker`, like the web admin.
 * The server sends the full state on connect and broadcasts it after every
 * change. Presets, the theme and Game on send straight away; the custom
 * difficulty waits for [applyCustom].
 */
class BlockStackerViewModel(
    wifi: WifiConnector,
    socketFactory: GameSocketFactory,
) : ViewModel() {

    companion object {
        private const val TAG = "BlockStacker"
        const val GAME_SLUG = "block-stacker"
    }

    private val wifiConnected: StateFlow<Boolean> = wifi.connectionState
        .map { it == WifiConnectionState.CONNECTED }
        .stateIn(viewModelScope, SharingStarted.Eagerly, wifi.connectionState.value == WifiConnectionState.CONNECTED)

    private val socket: GameConnection = socketFactory(viewModelScope) { wifiConnected.value }

    private val _ui = MutableStateFlow(BlockStackerUiState())
    val ui: StateFlow<BlockStackerUiState> = _ui.asStateFlow()

    /** Snackbar messages: confirmations and errors. */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            wifiConnected.collect { up -> if (up) socket.connect() }
        }
        viewModelScope.launch {
            socket.connectionState.collect { ws ->
                _ui.update { it.copy(connected = ws == WebSocketConnectionState.CONNECTED) }
            }
        }
        viewModelScope.launch {
            socket.events.collect { event ->
                when (event) {
                    // The server sends the full state unasked. Never ask with
                    // block-stacker-get-state: it would go to the display too.
                    SocketEvent.Connected -> Unit
                    is SocketEvent.Received -> onMessage(event.message)
                    is SocketEvent.GaveUp -> _messages.tryEmit("Lost the connection to the game server.")
                }
            }
        }
    }

    private fun onMessage(message: GameMessage) {
        when (message.type) {
            BlockStackerProtocol.GAME_STATE -> {
                val full = BlockStackerFullState.parse(message.payload)
                _ui.update {
                    // Follow the server, but keep custom values the host is still typing.
                    it.copy(full = full, form = if (it.editing) it.form else DifficultyForm.from(full.settings.difficulty))
                }
            }
            // The server forwards every press to every client; only the display needs them.
            BlockStackerProtocol.BUTTON_PRESS -> Unit
            else -> Log.d(TAG, "Ignoring ${message.type}")
        }
    }

    private val settings: BlockStackerSettings? get() = _ui.value.full?.settings

    fun choosePreset(preset: BlockStackerPreset) {
        val s = settings ?: return
        _ui.update { it.copy(editing = false, form = DifficultyForm.from(s.difficulty)) }
        if (send(BlockStackerCommands.updateSettings(s.copy(difficulty = preset.difficulty, preset = preset.id)))) {
            _messages.tryEmit("${preset.name}: from the next game")
        }
    }

    /** Custom: the fields become a draft. Nothing is sent until [applyCustom]. */
    fun startCustom() {
        _ui.update { it.copy(editing = true) }
    }

    fun editField(field: DifficultyField, text: String) {
        if (!DifficultyForm.isNumberDraft(text)) return
        _ui.update { it.copy(editing = true, form = it.form.with(field, text)) }
    }

    fun applyCustom() {
        val s = settings ?: return
        val d = _ui.value.form.toDifficulty() ?: return
        if (send(BlockStackerCommands.updateSettings(s.copy(difficulty = d, preset = BlockStackerProtocol.CUSTOM)))) {
            // The server's broadcast brings the form back in line.
            _ui.update { it.copy(editing = false) }
            _messages.tryEmit("Custom difficulty: from the next game")
        }
    }

    fun cancelCustom() {
        val s = settings ?: return
        _ui.update { it.copy(editing = false, form = DifficultyForm.from(s.difficulty)) }
    }

    /** A theme sets the background and the blocks together. Looks change on the TV straight away. */
    fun chooseTheme(id: String) {
        val s = settings ?: return
        val t = BlockStackerLooks.THEMES.firstOrNull { it.id == id } ?: return
        send(BlockStackerCommands.updateSettings(s.copy(theme = t.id, background = t.background, blocks = t.blocks)))
    }

    /** A background and block style picked by hand make the theme "custom". */
    fun mixLook(background: String, blocks: String) {
        val s = settings ?: return
        send(BlockStackerCommands.updateSettings(s.copy(theme = BlockStackerProtocol.CUSTOM, background = background, blocks = blocks)))
    }

    fun setGameEnabled(enabled: Boolean) {
        val s = settings ?: return
        send(BlockStackerCommands.updateSettings(s.copy(gameEnabled = enabled)))
    }

    /** Drops a block on the display, like the web's "Press the button". */
    fun press() {
        send(BlockStackerCommands.press())
    }

    fun resetStats() {
        send(BlockStackerCommands.resetStats())
    }

    private fun send(message: GameMessage): Boolean =
        socket.send(message).also { ok -> if (!ok) _messages.tryEmit("Not connected to the game server.") }

    override fun onCleared() {
        super.onCleared()
        socket.shutdown()
    }
}
