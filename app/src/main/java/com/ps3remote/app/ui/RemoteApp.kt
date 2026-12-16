package com.ps3remote.app.ui

import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ps3remote.app.R
import com.ps3remote.app.bluetooth.LinkState
import com.ps3remote.app.bluetooth.Ps3Link
import com.ps3remote.app.protocol.RemoteKey

private enum class Panel { NONE, PAIRING, CONSOLE, LOG }

private val Colors = darkColorScheme(
    primary = Color(0xFF8DB8F0),
    surface = Color(0xFF1B1E24),
    surfaceContainerHigh = Color(0xFF1B1E24),
)

@Composable
fun RemoteApp(
    link: Ps3Link,
    onAskPermission: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onDisableBluetooth: () -> Unit,
    offeredAddress: String?,
) {
    var panel by rememberSaveable { mutableStateOf(Panel.NONE) }
    LaunchedEffect(offeredAddress) { if (offeredAddress != null) panel = Panel.PAIRING }
    val actions = remember(link) {
        object : KeyActions {
            override fun press(key: RemoteKey) = link.press(key)
            override fun release(key: RemoteKey) = link.release(key)
            override fun tap(key: RemoteKey) = link.tap(key)
        }
    }
    LaunchedEffect(link.state) {
        if (link.state == LinkState.CONNECTED && panel == Panel.PAIRING) panel = Panel.NONE
    }

    MaterialTheme(colorScheme = Colors) {
        Box(
            Modifier.fillMaxSize().background(colorResource(R.color.background)).windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.widthIn(max = 480.dp).fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                StatusBar(
                    link,
                    onAskPermission,
                    onEnableBluetooth,
                    onDisableBluetooth,
                    onPair = { panel = Panel.PAIRING },
                    onConsole = { panel = Panel.CONSOLE },
                )
                RemotePad(actions, Modifier.weight(1f))
            }
        }

        when (panel) {
            Panel.NONE -> Unit
            Panel.PAIRING -> PairingDialog(link, offeredAddress.orEmpty()) { panel = Panel.NONE }
            Panel.CONSOLE -> ConsoleDialog(
                link,
                onPair = { panel = Panel.PAIRING },
                onLog = { panel = Panel.LOG },
                onClose = { panel = Panel.NONE },
            )
            Panel.LOG -> LogDialog(link.log) { panel = Panel.NONE }
        }
    }
}

@Composable
private fun statusText(link: Ps3Link): String = when (link.state) {
    LinkState.UNSUPPORTED -> stringResource(R.string.state_unsupported)
    LinkState.NEEDS_PERMISSION -> stringResource(R.string.state_permission)
    LinkState.BLUETOOTH_OFF -> stringResource(R.string.state_bluetooth_off)
    LinkState.CONNECTING -> stringResource(R.string.state_connecting)
    LinkState.CONNECTED ->
        if (link.ignored) stringResource(R.string.state_ignored)
        else stringResource(R.string.state_connected, link.console?.name.orEmpty())
    LinkState.IDLE -> stringResource(
        when {
            link.console == null -> R.string.state_no_console
            link.lastAttemptFailed -> if (link.bluetoothOn) R.string.state_not_found else R.string.state_not_found_off
            !link.bluetoothOn -> R.string.state_idle_off
            else -> R.string.state_idle
        },
    )
}

@Composable
private fun StatusBar(
    link: Ps3Link,
    onAskPermission: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onDisableBluetooth: () -> Unit,
    onPair: () -> Unit,
    onConsole: () -> Unit,
) {
    val console = link.console
    val text = statusText(link)
    val dot = when (link.state) {
        LinkState.CONNECTED -> if (link.ignored) Color(0xFFEE6A6E) else Color(0xFF4CC2A0)
        LinkState.CONNECTING, LinkState.IDLE -> Color(0xFFE0B93A)
        else -> Color(0xFFEE6A6E)
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(dot, CircleShape))
        Text(
            text,
            Modifier.weight(1f).padding(horizontal = 10.dp),
            color = Color(0xFFC9CED8),
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        when (link.state) {
            LinkState.NEEDS_PERMISSION -> TextButton(onAskPermission) { Text(stringResource(R.string.action_allow)) }
            LinkState.BLUETOOTH_OFF -> TextButton(onEnableBluetooth) { Text(stringResource(R.string.action_enable)) }
            LinkState.IDLE -> when {
                console == null -> TextButton(onPair) { Text(stringResource(R.string.action_pair)) }
                link.lastAttemptFailed && !link.bluetoothOn ->
                    TextButton(onEnableBluetooth) { Text(stringResource(R.string.action_enable)) }
            }
            LinkState.CONNECTED -> if (link.ignored && link.bluetoothOn) {
                TextButton(onDisableBluetooth) { Text(stringResource(R.string.action_disable)) }
            }
            else -> Unit
        }
        TextButton(onConsole) { Text(stringResource(R.string.action_menu)) }
    }
}

@Composable
private fun PairingDialog(
    link: Ps3Link,
    offeredAddress: String,
    onClose: () -> Unit,
) {
    val ready = link.state == LinkState.IDLE
    var address by rememberSaveable(offeredAddress) { mutableStateOf(offeredAddress.ifEmpty { link.console?.address.orEmpty() }) }
    val valid = BluetoothAdapter.checkBluetoothAddress(address)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.pair_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.pair_help))
                OutlinedTextField(
                    address,
                    { address = it.trim().uppercase() },
                    label = { Text(stringResource(R.string.pair_address)) },
                    placeholder = { Text("00:00:00:00:00:00") },
                    singleLine = true,
                )
                // Con el botón desactivado por el Bluetooth siempre se dice por qué.
                if (!ready || link.lastAttemptFailed) Text(statusText(link), color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = {
            TextButton({ link.useConsole(address) }, enabled = ready && valid) { Text(stringResource(R.string.pair_connect)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun ConsoleDialog(
    link: Ps3Link,
    onPair: () -> Unit,
    onLog: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.console_title)) },
        text = {
            Column {
                Text(link.console?.name ?: stringResource(R.string.console_none))
                Spacer(Modifier.size(8.dp))
                TextButton(onPair) {
                    Text(stringResource(if (link.console == null) R.string.pair_title else R.string.console_pair_new))
                }
                if (link.console != null) {
                    TextButton(link::forgetConsole) { Text(stringResource(R.string.console_forget)) }
                }
                TextButton(onLog) { Text(stringResource(R.string.console_log)) }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun LogDialog(log: List<String>, onClose: () -> Unit) {
    val context = LocalContext.current
    val copied = stringResource(R.string.log_copied)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.log_title)) },
        text = {
            if (log.isEmpty()) {
                Text(stringResource(R.string.log_empty))
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp), reverseLayout = true) {
                    items(log.size) { i ->
                        Text(log[log.size - 1 - i], fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.action_close)) } },
        dismissButton = {
            TextButton({
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("PS3 Remote", log.joinToString("\n")))
                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
            }) { Text(stringResource(R.string.log_copy)) }
        },
    )
}
