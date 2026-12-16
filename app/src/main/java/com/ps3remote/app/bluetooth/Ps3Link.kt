package com.ps3remote.app.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.ps3remote.app.protocol.BdRemote
import com.ps3remote.app.protocol.RemoteKey
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

enum class LinkState {
    /** Sin Bluetooth, o este Android no ofrece los canales que usa el mando. */
    UNSUPPORTED,
    NEEDS_PERMISSION,
    BLUETOOTH_OFF,

    /** Listo, sin conexión con la consola. */
    IDLE,
    CONNECTING,
    CONNECTED,
}

data class Console(val address: String, val name: String)

/**
 * Habla con la PS3 como su mando BD: el móvil abre los canales HID de control e interrupción y
 * envía por el segundo un informe cada vez que cambia lo pulsado.
 *
 * La consola acepta la conexión porque tiene registrada la dirección del móvil (carpeta registro/).
 * Como el mando original, conecta al pulsar un botón y no al abrirse: la propia llamada enciende una
 * PS3 en reposo.
 *
 * Con el Bluetooth del móvil apagado también conecta: Android mantiene la radio en marcha para buscar
 * dispositivos cercanos y deja de anunciarse como fuente de audio, que es justo lo que hace que una PS3
 * ya encendida descarte al móvil (véase [ignored]).
 *
 * El estado se toca solo en el hilo principal; abrir y escribir van en [io], que además conserva el
 * orden de las pulsaciones.
 */
@SuppressLint("MissingPermission") // refresh() no deja pasar de NEEDS_PERMISSION sin permiso
class Ps3Link(private val context: Context) {
    var state by mutableStateOf(LinkState.IDLE)
        private set
    var console by mutableStateOf<Console?>(null)
        private set

    /** El último intento de conexión no encontró la consola. */
    var lastAttemptFailed by mutableStateOf(false)
        private set

    /** Encendido en los ajustes del móvil. Apagado también se puede conectar. */
    var bluetoothOn by mutableStateOf(false)
        private set

    /**
     * Conectado, pero la consola no atiende los botones. Una PS3 ya encendida mira la clase Bluetooth
     * de quien conecta y descarta la de un teléfono con el Bluetooth encendido; si es el móvil quien la
     * enciende, no la mira. Se sabe porque a su mando le pide el estado (GET_REPORT) tras el primer botón.
     * Con el Bluetooth apagado no se comprueba: la consola obedece aunque a veces no lo pida.
     */
    var ignored by mutableStateOf(false)
        private set
    val log = mutableStateListOf<String>()

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val prefs = context.getSharedPreferences("ps3remote", Context.MODE_PRIVATE)
    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)

    private class Channels(val control: BluetoothSocket, val interrupt: BluetoothSocket) {
        fun close() {
            runCatching { interrupt.close() }
            runCatching { control.close() }
        }
    }

    private var channels: Channels? = null

    /** Cambia con cada intento o corte, para ignorar lo que llegue tarde de un intento anterior. */
    @Volatile
    private var attempt = 0
    private val held = linkedSetOf<RemoteKey>()

    /** Botón pulsado y soltado antes de que hubiera conexión: se envía en cuanto la haya. */
    private var queuedKey: RemoteKey? = null

    private var calledWithBluetoothOn = false
    private var accepted = false
    private var awaitingAcceptance = false

    /** Volver a conectar en cuanto termine de apagarse el Bluetooth. */
    private var reconnectWhenOff = false
    private val acceptTimeout = Runnable { ignored = state == LinkState.CONNECTED && !accepted }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_ON -> {
                    reconnectWhenOff = false
                    refresh()
                    restoreName() // apagado no se puede cambiar: puede haber quedado el del mando
                }
                BluetoothAdapter.STATE_TURNING_OFF -> {
                    disconnect()
                    refresh()
                }
                BluetoothAdapter.STATE_OFF -> {
                    refresh()
                    if (reconnectWhenOff) main.postDelayed(::reconnect, SETTLE_MS)
                }
            }
        }
    }

    init {
        val address = prefs.getString(KEY_ADDRESS, null)
        if (address != null) console = Console(address, prefs.getString(KEY_NAME, null) ?: CONSOLE_NAME)
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        refresh()
    }

    /** Vuelve a mirar permiso y Bluetooth: tras conceder uno o encender el otro. */
    fun refresh() {
        val bluetooth = adapter
        bluetoothOn = bluetooth?.isEnabled == true
        state = when {
            bluetooth == null || !HidChannel.isAvailable -> LinkState.UNSUPPORTED
            !hasPermissions(context) -> LinkState.NEEDS_PERMISSION
            bluetooth.state == BluetoothAdapter.STATE_TURNING_OFF -> LinkState.BLUETOOTH_OFF
            state == LinkState.CONNECTING || state == LinkState.CONNECTED -> return
            else -> LinkState.IDLE
        }
        restoreName() // por si la app se cerró a medias
    }

    // region Conexión

    fun useConsole(address: String) {
        disconnect()
        remember(Console(address, CONSOLE_NAME))
        connect()
    }

    fun forgetConsole() {
        disconnect()
        console = null
        prefs.edit().remove(KEY_ADDRESS).remove(KEY_NAME).apply()
        trace("Consola olvidada")
    }

    /** Antes de pedir que se apague el Bluetooth; al apagarse se conecta sola. */
    fun prepareReconnect() {
        reconnectWhenOff = true
    }

    fun cancelReconnect() {
        reconnectWhenOff = false
    }

    private fun reconnect() {
        if (!reconnectWhenOff) return
        reconnectWhenOff = false
        connect()
    }

    private fun remember(chosen: Console) {
        console = chosen
        prefs.edit().putString(KEY_ADDRESS, chosen.address).putString(KEY_NAME, chosen.name).apply()
    }

    fun connect() {
        val device = console?.let { adapter?.getRemoteDevice(it.address) } ?: return
        if (state != LinkState.IDLE) return
        state = LinkState.CONNECTING
        lastAttemptFailed = false
        calledWithBluetoothOn = bluetoothOn
        KeepAliveService.start(context) // ya: arrancar la consola tarda y la app puede salir de pantalla
        val id = ++attempt
        takeRemoteName()
        trace("Llamando a la PS3 con el Bluetooth ${if (bluetoothOn) "encendido" else "apagado"}")
        io.execute { openChannels(device, id) }
    }

    /** En [io]. Insiste un rato: si estaba en reposo, la primera llamada la enciende y tarda en arrancar. */
    private fun openChannels(device: BluetoothDevice, id: Int) {
        val deadline = SystemClock.elapsedRealtime() + CONNECT_WINDOW_MS
        // El cambio de nombre tarda un instante en llegar a la radio y la PS3 lo pregunta al conectar.
        val renamed = SystemClock.elapsedRealtime() + RENAME_MS
        while (adapter?.isEnabled == true && adapter.name != REMOTE_NAME && SystemClock.elapsedRealtime() < renamed) Thread.sleep(50)
        while (id == attempt) {
            var control: BluetoothSocket? = null
            try {
                control = HidChannel.open(device, HidChannel.CONTROL)
                val opened = Channels(control, HidChannel.open(device, HidChannel.INTERRUPT))
                main.post { onConnected(opened, id) }
                return
            } catch (e: IOException) {
                runCatching { control?.close() }
                main.post { trace("Sin conexión: ${e.message}") }
                if (SystemClock.elapsedRealtime() > deadline) {
                    main.post { onLost(id, failed = true) }
                    return
                }
                Thread.sleep(RETRY_MS)
            }
        }
    }

    private fun onConnected(opened: Channels, id: Int) {
        if (id != attempt || state != LinkState.CONNECTING) {
            opened.close()
            return
        }
        channels = opened
        state = LinkState.CONNECTED
        trace("Conectado")
        listen(opened.control, id, isControl = true)
        listen(opened.interrupt, id, isControl = false)

        val queued = queuedKey
        queuedKey = null
        when {
            held.isNotEmpty() -> send(held)
            queued != null -> {
                send(setOf(queued))
                main.postDelayed({ send(held) }, TAP_MS)
            }
        }
    }

    /** Un hilo por canal: la lectura se queda esperando y su fin es el aviso de que la PS3 ha cortado. */
    private fun listen(socket: BluetoothSocket, id: Int, isControl: Boolean) {
        Thread({
            val buffer = ByteArray(1024)
            try {
                while (true) {
                    val size = socket.inputStream.read(buffer)
                    if (size <= 0) break
                    val message = buffer.copyOf(size)
                    val reply = if (isControl) BdRemote.controlReply(message) else null
                    if (reply != null) socket.outputStream.write(reply)
                    main.post { onMessage(message, id, isControl) }
                }
            } catch (_: IOException) {
                // Cierre propio o de la consola; onLost distingue si todavía importa.
            }
            main.post { onLost(id, failed = false) }
        }, "ps3-${if (isControl) "control" else "interrupt"}").start()
    }

    private fun onMessage(message: ByteArray, id: Int, isControl: Boolean) {
        trace("La PS3 envía ${hex(message)}")
        if (id != attempt || !isControl || !BdRemote.isGetReport(message)) return
        accepted = true
        ignored = false
        restoreName() // ya reconocido, el móvil puede volver a llamarse como siempre
    }

    private fun onLost(id: Int, failed: Boolean) {
        if (id != attempt) return
        trace(if (failed) "La PS3 no responde" else "Conexión cerrada")
        disconnect()
        lastAttemptFailed = failed
    }

    fun disconnect() {
        attempt++
        channels?.close()
        channels = null
        queuedKey = null
        accepted = false
        awaitingAcceptance = false
        ignored = false
        main.removeCallbacks(acceptTimeout)
        KeepAliveService.stop(context)
        if (state == LinkState.CONNECTING || state == LinkState.CONNECTED) state = LinkState.IDLE
        restoreName()
    }

    /** La PS3 pregunta el nombre a quien conecta: el móvil usa el del mando mientras dura. */
    private fun takeRemoteName() {
        if (adapter?.isEnabled != true) return // apagado, Android no deja cambiarlo
        val current = adapter.name ?: return
        if (current == REMOTE_NAME) return
        prefs.edit().putString(KEY_ORIGINAL_NAME, current).apply()
        if (!adapter.setName(REMOTE_NAME)) trace("Android no ha dejado cambiar el nombre Bluetooth")
    }

    private fun restoreName() {
        val original = prefs.getString(KEY_ORIGINAL_NAME, null) ?: return
        if (!hasPermissions(context) || adapter?.isEnabled != true) return
        if (adapter.name != REMOTE_NAME || adapter.setName(original)) prefs.edit().remove(KEY_ORIGINAL_NAME).apply()
    }

    // endregion

    // region Botones

    fun press(key: RemoteKey) {
        if (!held.add(key)) return
        if (state == LinkState.CONNECTED) {
            send(held)
        } else {
            queuedKey = key
            connect()
        }
    }

    fun release(key: RemoteKey) {
        if (held.remove(key)) send(held)
    }

    /** Pulsación completa, para lectores de pantalla. */
    fun tap(key: RemoteKey) {
        press(key)
        main.postDelayed({ release(key) }, TAP_MS)
    }

    private fun send(keys: Set<RemoteKey>) {
        val target = channels ?: return
        val id = attempt
        val report = BdRemote.inputMessage(keys)
        if (calledWithBluetoothOn && keys.isNotEmpty() && !accepted && !awaitingAcceptance) {
            awaitingAcceptance = true
            main.postDelayed(acceptTimeout, ACCEPT_MS)
        }
        trace("Enviado: ${keys.joinToString("+").ifEmpty { "soltar" }}")
        io.execute {
            try {
                target.interrupt.outputStream.write(report)
            } catch (_: IOException) {
                main.post { onLost(id, failed = false) }
            }
        }
    }

    // endregion

    private fun trace(message: String) {
        Log.i(TAG, message)
        log += "${timeFormat.format(Date())}  $message"
        if (log.size > MAX_LOG) log.removeAt(0)
    }

    private fun hex(data: ByteArray) = data.joinToString(" ") { "%02X".format(it) }

    companion object {
        private const val TAG = "Ps3Remote"
        private const val CONSOLE_NAME = "PS3"
        private const val REMOTE_NAME = "BD Remote Control"
        private const val KEY_ADDRESS = "console_address"
        private const val KEY_NAME = "console_name"
        private const val KEY_ORIGINAL_NAME = "original_bluetooth_name"
        private const val CONNECT_WINDOW_MS = 40_000L
        private const val RETRY_MS = 1_500L
        private const val RENAME_MS = 1_500L
        private const val TAP_MS = 100L

        /** Margen para que la radio deje de anunciar el audio tras apagar el Bluetooth. */
        private const val SETTLE_MS = 500L

        /** Arrancando, la consola tarda unos 6 s en preguntar. */
        private const val ACCEPT_MS = 15_000L
        private const val MAX_LOG = 300

        val PERMISSIONS: Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyArray()

        fun hasPermissions(context: Context): Boolean = PERMISSIONS.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}
