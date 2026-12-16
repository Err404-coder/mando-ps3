package com.ps3remote.app

import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ps3remote.app.bluetooth.LinkState
import com.ps3remote.app.bluetooth.Ps3Link
import com.ps3remote.app.ui.RemoteApp

private const val EXTRA_CONSOLE = "ps3"

/** La pareja de [BluetoothAdapter.ACTION_REQUEST_ENABLE]; existe, pero no está en la API pública. */
private const val ACTION_REQUEST_DISABLE = "android.bluetooth.adapter.action.REQUEST_DISABLE"

class MainActivity : ComponentActivity() {
    private val link get() = (application as RemoteApplication).link

    private val askPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            // Denegado para siempre: Android ya no muestra el diálogo y solo quedan los ajustes.
            val blocked = result.any { (name, granted) -> !granted && !shouldShowRequestPermissionRationale(name) }
            if (blocked && permissionAskedByUser) openAppSettings()
            permissionAskedByUser = false
            link.refresh()
        }
    private var permissionAskedByUser = false

    private val enableBluetooth =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { link.refresh() }

    private val disableBluetooth =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_CANCELED) link.cancelReconnect()
        }

    /** Dirección de la PS3 que pasa el registro desde el PC. Solo rellena el campo: conecta el usuario. */
    private var offeredAddress by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        readOfferedAddress(intent)
        if (savedInstanceState == null && !Ps3Link.hasPermissions(this)) askPermissions.launch(Ps3Link.PERMISSIONS)

        setContent {
            // Un mando se usa a ratos y a oscuras: mejor que no haya que desbloquear el móvil cada vez.
            LaunchedEffect(link.state) {
                if (link.state == LinkState.CONNECTED) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
            RemoteApp(
                link = link,
                onAskPermission = {
                    permissionAskedByUser = true
                    askPermissions.launch(Ps3Link.PERMISSIONS)
                },
                onEnableBluetooth = { enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                onDisableBluetooth = ::askToDisableBluetooth,
                offeredAddress = offeredAddress,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        link.refresh() // el permiso puede haber cambiado en los ajustes
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readOfferedAddress(intent)
    }

    private fun readOfferedAddress(intent: Intent) {
        intent.getStringExtra(EXTRA_CONSOLE)?.uppercase()
            ?.takeIf(BluetoothAdapter::checkBluetoothAddress)
            ?.let { offeredAddress = it }
    }

    /** Android pregunta al usuario. Si este móvil no tiene ese aviso, se apaga a mano en los ajustes. */
    private fun askToDisableBluetooth() {
        link.prepareReconnect()
        try {
            disableBluetooth.launch(Intent(ACTION_REQUEST_DISABLE))
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }
}
