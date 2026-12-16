package com.ps3remote.app.protocol

/** Formato de los mensajes HID del mando BD original. */
object BdRemote {
    private const val REPORT_ID: Byte = 1
    private const val REPORT_SIZE = 11

    private const val NO_KEY = 0xFF
    private const val KEY_INDEX = 3
    private const val PRESSED_INDEX = 9
    private const val BATTERY_INDEX = 10
    private const val BATTERY_FULL = 0x05

    /**
     * Informe de entrada para los botones pulsados ahora mismo, sin cabecera ni id. Con cero o varios botones, el byte de botón único vale 0xFF y solo cuenta el mapa.
     */
    fun report(held: Set<RemoteKey>): ByteArray {
        val report = ByteArray(REPORT_SIZE) { NO_KEY.toByte() }
        for (i in 0 until KEY_INDEX) {
            report[i] = held.filter { it.maskByte == i }.fold(0) { mask, key -> mask or (1 shl key.maskBit) }.toByte()
        }
        report[KEY_INDEX] = (held.singleOrNull()?.code ?: NO_KEY).toByte()
        report[PRESSED_INDEX] = if (held.isEmpty()) 0 else 1
        report[BATTERY_INDEX] = BATTERY_FULL.toByte()
        return report
    }

    /** [report] listo para el canal de interrupción: cabecera DATA/Input e id delante. */
    fun inputMessage(held: Set<RemoteKey>): ByteArray = byteArrayOf(0xA1.toByte(), REPORT_ID) + report(held)

    fun isGetReport(message: ByteArray): Boolean = message.isNotEmpty() && message[0].toInt() shr 4 and 0x0F == 0x4

    /** Respuesta a un mensaje del canal de control, o null si no lleva. */
    fun controlReply(message: ByteArray): ByteArray? {
        val header = message.firstOrNull()?.toInt() ?: return null
        return when (header shr 4 and 0x0F) {
            0x4 -> { // GET_REPORT
                val type = header and 0x03
                if (type == 1) inputMessage(emptySet())
                // Se desconoce qué contesta el mando real a los informes "feature"; van a cero.
                else byteArrayOf((0xA0 or type).toByte(), message.getOrElse(1) { REPORT_ID }) + ByteArray(REPORT_SIZE)
            }
            0x6 -> byteArrayOf(0xA0.toByte(), 1) // GET_PROTOCOL: informes
            0x5, 0x7, 0x9 -> byteArrayOf(0) // SET_REPORT, SET_PROTOCOL, SET_IDLE: correcto
            else -> null
        }
    }
}
