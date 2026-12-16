package com.ps3remote.app.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Property
import java.io.IOException
import java.lang.reflect.Method

/**
 * Canales L2CAP clásicos sin autenticación ni cifrado, como los que abre el mando BD original.
 *
 * El perfil oficial (BluetoothHidDevice) exige autenticación siempre, y la PS3 no contesta a ella.
 * La función que los abre existe en Android pero no es pública. [Property] la encuentra porque hace
 * la búsqueda desde dentro del sistema.
 */
internal object HidChannel {
    const val CONTROL = 17
    const val INTERRUPT = 19

    private val factory: Method? by lazy {
        runCatching {
            Property.of(Class::class.java, Array<Method>::class.java, "declaredMethods")
                .get(BluetoothDevice::class.java)
                .first { it.name == "createInsecureL2capSocket" }
        }.getOrNull()
    }

    val isAvailable: Boolean get() = factory != null

    /** Bloquea hasta conectar. */
    @SuppressLint("MissingPermission")
    fun open(device: BluetoothDevice, psm: Int): BluetoothSocket {
        val create = factory ?: throw IOException("Android no ofrece canales L2CAP clásicos")
        val socket = create.invoke(device, psm) as BluetoothSocket
        try {
            socket.connect()
        } catch (e: IOException) {
            runCatching { socket.close() }
            throw e
        }
        return socket
    }
}
