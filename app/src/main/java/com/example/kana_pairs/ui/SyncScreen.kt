package com.example.kana_pairs.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kana_pairs.AppContainer
import com.example.kana_pairs.KanaApp
import com.example.kana_pairs.data.RoomSyncStore
import com.example.kana_pairs.domain.SYNC_DEFAULT_PORT
import com.example.kana_pairs.domain.SyncServer
import com.example.kana_pairs.domain.localIpv4
import com.example.kana_pairs.domain.planMerge
import com.example.kana_pairs.domain.snapshotFromJson
import com.example.kana_pairs.domain.syncExchange
import com.example.kana_pairs.domain.toJson
import com.example.kana_pairs.sync.NsdHelper
import com.example.kana_pairs.sync.Peer
import com.example.kana_pairs.ui.theme.Duo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

class SyncViewModel(private val c: AppContainer) : ViewModel() {

    private val deviceName: String = Build.MODEL ?: "Android"
    private val store = RoomSyncStore(c.dao, deviceName)
    private val server = SyncServer { remoteJson ->
        // Runs on the socket thread: reply with our snapshot, then absorb theirs.
        runBlocking {
            val remote = snapshotFromJson(remoteJson)
            val local = store.snapshot()
            val result = planMerge(local, remote)
            store.apply(result.plan)
            log("← ${remote.device}: ${result.stats}")
            local.toJson()
        }
    }
    private val nsd = NsdHelper(c.app)

    var serving by mutableStateOf(false)
        private set
    var boundPort by mutableStateOf(SYNC_DEFAULT_PORT)
        private set
    var syncing by mutableStateOf(false)
        private set
    val peers = mutableStateListOf<Peer>()
    val logLines = mutableStateListOf<String>()

    val myIp: String? get() = localIpv4()

    @Synchronized
    private fun log(line: String) {
        logLines.add(0, line)
        while (logLines.size > 20) logLines.removeAt(logLines.size - 1)
    }

    fun setDiscoverable(enabled: Boolean) {
        if (enabled) {
            boundPort = server.start()
            nsd.register(deviceName, boundPort)
            serving = true
            log("Visible as “KanaPairs $deviceName” on port $boundPort")
        } else {
            nsd.unregister()
            server.stop()
            serving = false
            log("No longer visible")
        }
    }

    fun startDiscovery() {
        nsd.discover { peer ->
            if (peers.none { it.host == peer.host && it.port == peer.port }) peers.add(peer)
        }
    }

    fun syncWith(host: String, port: Int, label: String = "$host:$port") {
        if (syncing) return
        syncing = true
        viewModelScope.launch {
            try {
                val stats = withContext(Dispatchers.IO) {
                    val local = store.snapshot()
                    val replyJson = syncExchange(host, port, local.toJson())
                    val remote = snapshotFromJson(replyJson)
                    val result = planMerge(local, remote)
                    store.apply(result.plan)
                    result.stats
                }
                log("→ $label: $stats")
            } catch (e: Exception) {
                log("→ $label failed: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                syncing = false
            }
        }
    }

    fun shutdown() {
        nsd.stopAll()
        server.stop()
        serving = false
    }

    override fun onCleared() = shutdown()
}

@Composable
fun SyncScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as KanaApp
    val vm: SyncViewModel = viewModel { SyncViewModel(app.container) }

    DisposableEffect(Unit) {
        vm.startDiscovery()
        onDispose { vm.shutdown() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader("Sync", onBack)

        Text(
            "No accounts — devices on the same Wi-Fi swap words, progress, streak and XP directly.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("This device", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (vm.serving) "Visible at ${vm.myIp ?: "?"}:${vm.boundPort}"
                        else "Turn on so other devices can find you",
                        fontSize = 12.sp,
                        color = if (vm.serving) Duo.Green else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = if (vm.serving) FontFamily.Monospace else null,
                    )
                }
                Switch(checked = vm.serving, onCheckedChange = { vm.setDiscoverable(it) })
            }
        }

        SectionCard {
            Text("Nearby devices", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            if (vm.peers.isEmpty()) {
                Text(
                    "Searching… open the Sync screen on the other device and turn on its switch.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            vm.peers.forEach { peer ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(peer.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "${peer.host}:${peer.port}",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ChunkyButton(
                        "SYNC",
                        Modifier.width(110.dp),
                        enabled = !vm.syncing,
                    ) { vm.syncWith(peer.host, peer.port, peer.name) }
                }
            }
        }

        SectionCard {
            Text("Connect by address", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            var address by remember { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("192.168.1.23:$SYNC_DEFAULT_PORT") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.width(10.dp))
                ChunkyButton(
                    "SYNC",
                    Modifier.width(110.dp),
                    color = Duo.Blue,
                    edgeColor = Duo.BlueEdge,
                    enabled = !vm.syncing && address.isNotBlank(),
                ) {
                    val host = address.substringBefore(':').trim()
                    val port = address.substringAfter(':', "").trim().toIntOrNull() ?: SYNC_DEFAULT_PORT
                    vm.syncWith(host, port)
                }
            }
        }

        if (vm.logLines.isNotEmpty()) {
            SectionCard {
                Text("Activity", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                vm.logLines.forEach { line ->
                    Text(
                        line,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 1.dp),
                    )
                }
            }
        }
    }
}
