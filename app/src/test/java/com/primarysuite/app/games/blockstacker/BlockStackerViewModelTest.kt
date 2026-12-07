package com.primarysuite.app.games.blockstacker

import androidx.lifecycle.viewmodel.initializer
import com.primarysuite.app.core.net.SocketEvent
import com.primarysuite.app.core.net.WebSocketConnectionState
import com.primarysuite.app.core.protocol.GameMessage
import com.primarysuite.app.core.wifi.WifiConnectionState
import com.primarysuite.app.testing.FakeGameConnection
import com.primarysuite.app.testing.FakeWifiConnector
import com.primarysuite.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BlockStackerViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val wifi = FakeWifiConnector()
    private val socket = FakeGameConnection()
    private val vm by lazy { BlockStackerViewModel(wifi, { _, _ -> socket }) }
    private val messages = mutableListOf<String>()

    private val easy = BlockStackerPreset("easy", "Easy", "Easy one.", BlockStackerDifficulty(10, 0.3, 0.95, 1.3, 0.45, 0.025))
    private val medium = BlockStackerPreset("medium", "Medium", "Medium one.", BlockStackerDifficulty.DEFAULT)
    private val server = BlockStackerSettings(BlockStackerDifficulty.DEFAULT, "medium", true)

    private fun TestScope.start() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.messages.toList(messages) }
        runCurrent()
    }

    private fun stateMessage(s: BlockStackerSettings, games: Int = 3, won: Int = 1, best: Int = 9) = GameMessage(
        "block-stacker-game-state",
        JSONObject()
            .put("settings", s.toJson())
            .put("presets", JSONArray(listOf(easy, medium).map { JSONObject().put("id", it.id).put("name", it.name).put("description", it.description).put("difficulty", it.difficulty.putInto(JSONObject())) }))
            .put("state", JSONObject().put("totalGamesPlayed", games).put("gamesWon", won).put("highScore", best).put("lastUpdated", "2026-10-17T08:15:30Z")),
    )

    private suspend fun TestScope.receive(message: GameMessage) {
        socket.events.emit(SocketEvent.Received(message))
        runCurrent()
    }

    /** The socket opens and the server sends the full state, as handleConnect does. */
    private suspend fun TestScope.connect(s: BlockStackerSettings = server) {
        socket.connectionState.value = WebSocketConnectionState.CONNECTED
        socket.events.emit(SocketEvent.Connected)
        receive(stateMessage(s))
    }

    private fun sentSettings() = socket.sent.map { BlockStackerSettings.parse(it.payload) }

    @Test
    fun `connects when wifi comes up`() = runTest(main.dispatcher) {
        start()
        assertEquals(0, socket.connectCalls)
        wifi.connectionState.value = WifiConnectionState.CONNECTED
        runCurrent()
        assertEquals(1, socket.connectCalls)
    }

    @Test
    fun `follows the server's state without asking`() = runTest(main.dispatcher) {
        start()
        assertNull(vm.ui.value.full)
        connect()
        val ui = vm.ui.value
        assertTrue(ui.connected)
        assertEquals(server, ui.full?.settings)
        assertEquals(listOf("easy", "medium"), ui.full?.presets?.map { it.id })
        assertEquals(BlockStackerStats(3, 1, 9), ui.full?.stats)
        assertEquals("medium", ui.activePreset)
        assertFalse(ui.dirty)
        assertTrue("nothing to send on connect", socket.sent.isEmpty())

        // Another admin picks Easy.
        receive(stateMessage(server.copy(difficulty = easy.difficulty, preset = "easy")))
        assertEquals("easy", vm.ui.value.activePreset)
        assertEquals(DifficultyForm.from(easy.difficulty), vm.ui.value.form)
    }

    @Test
    fun `a preset sends at once and keeps the rest of the settings`() = runTest(main.dispatcher) {
        start()
        connect(server.copy(theme = "arcade", background = "arcade", blocks = "breakout", gameEnabled = false))
        vm.choosePreset(easy)
        assertEquals(
            listOf(BlockStackerSettings(easy.difficulty, "easy", false, "arcade", "arcade", "breakout")),
            sentSettings(),
        )
        assertEquals("block-stacker-update-settings", socket.sent.single().type)
        assertEquals(listOf("Easy: from the next game"), messages)
    }

    @Test
    fun `custom values wait for apply`() = runTest(main.dispatcher) {
        start()
        connect()
        vm.startCustom()
        assertEquals("custom", vm.ui.value.activePreset)
        assertFalse("nothing changed yet", vm.ui.value.dirty)

        vm.editField(DifficultyField.ROWS, "18")
        vm.editField(DifficultyField.START_WIDTH, "30")
        vm.editField(DifficultyField.TOLERANCE, "0.5")
        vm.editField(DifficultyField.END_SPEED, "abc") // not a number draft, ignored
        assertTrue(socket.sent.isEmpty())
        assertTrue(vm.ui.value.dirty)
        assertEquals(18, vm.ui.value.shownDifficulty.rows)

        vm.applyCustom()
        assertEquals(
            listOf(server.copy(difficulty = BlockStackerDifficulty(18, 0.4, 1.4, 1.5, 0.3, 0.005), preset = "custom")),
            sentSettings(),
        )
        assertFalse(vm.ui.value.editing)
        assertEquals(listOf("Custom difficulty: from the next game"), messages)
    }

    @Test
    fun `a bad value blocks apply`() = runTest(main.dispatcher) {
        start()
        connect()
        vm.editField(DifficultyField.ROWS, "40")
        assertTrue(vm.ui.value.editing)
        vm.applyCustom()
        assertTrue(socket.sent.isEmpty())
        // The chart keeps showing the server's values meanwhile.
        assertEquals(BlockStackerDifficulty.DEFAULT, vm.ui.value.shownDifficulty)
    }

    @Test
    fun `edits survive a broadcast and cancel brings the server's values back`() = runTest(main.dispatcher) {
        start()
        connect()
        vm.editField(DifficultyField.ROWS, "18")
        receive(stateMessage(server.copy(gameEnabled = false), games = 4))
        assertEquals("18", vm.ui.value.form.rows)
        assertEquals(4, vm.ui.value.full?.stats?.totalGamesPlayed)
        vm.cancelCustom()
        assertFalse(vm.ui.value.editing)
        assertEquals("12", vm.ui.value.form.rows)
        assertEquals("medium", vm.ui.value.activePreset)
    }

    @Test
    fun `themes and mixed looks`() = runTest(main.dispatcher) {
        start()
        connect()
        vm.chooseTheme("cyanotype")
        vm.mixLook("arcade", "neon")
        vm.chooseTheme("nope")
        assertEquals(
            listOf(
                server.copy(theme = "cyanotype", background = "blueprint", blocks = "cyanotype"),
                server.copy(theme = "custom", background = "arcade", blocks = "neon"),
            ),
            sentSettings(),
        )
    }

    @Test
    fun `game on, press and reset stats`() = runTest(main.dispatcher) {
        start()
        connect()
        vm.setGameEnabled(false)
        vm.press()
        vm.resetStats()
        assertEquals(
            listOf(
                BlockStackerCommands.updateSettings(server.copy(gameEnabled = false)),
                BlockStackerCommands.press(),
                BlockStackerCommands.resetStats(),
            ),
            socket.sent,
        )
    }

    @Test
    fun `nothing is sent before the server's state`() = runTest(main.dispatcher) {
        start()
        vm.choosePreset(easy)
        vm.setGameEnabled(false)
        vm.chooseTheme("arcade")
        assertTrue(socket.sent.isEmpty())
    }

    @Test
    fun `failed sends report an error and keep the edits`() = runTest(main.dispatcher) {
        start()
        connect()
        socket.acceptSends = false
        vm.editField(DifficultyField.ROWS, "18")
        vm.applyCustom()
        vm.press()
        assertEquals(listOf("Not connected to the game server.", "Not connected to the game server."), messages)
        assertTrue(vm.ui.value.editing)
        assertEquals("18", vm.ui.value.form.rows)
    }

    @Test
    fun `going offline is shown and the state stays`() = runTest(main.dispatcher) {
        start()
        connect()
        socket.connectionState.value = WebSocketConnectionState.DISCONNECTED
        runCurrent()
        assertFalse(vm.ui.value.connected)
        assertEquals(server, vm.ui.value.full?.settings)
        socket.events.emit(SocketEvent.GaveUp(1))
        runCurrent()
        assertEquals(listOf("Lost the connection to the game server."), messages)
    }

    @Test
    fun `closing the screen shuts the socket`() = runTest(main.dispatcher) {
        val store = androidx.lifecycle.ViewModelStore()
        androidx.lifecycle.ViewModelProvider.create(
            store,
            androidx.lifecycle.viewmodel.viewModelFactory {
                initializer { BlockStackerViewModel(wifi, { _, _ -> socket }) }
            },
        )[BlockStackerViewModel::class]
        store.clear()
        assertTrue(socket.shutdownCalled)
    }
}
