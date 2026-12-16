package com.ps3remote.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class BdRemoteTest {
    private fun hex(held: Set<RemoteKey>) = BdRemote.report(held).joinToString(" ") { "%02X".format(it) }

    private fun hexOf(data: ByteArray?) = data!!.joinToString(" ") { "%02X".format(it) }

    @Test
    fun `sin botones coincide con la captura del mando real`() {
        // Captura publicada: A1 01 00 00 00 FF FF FF FF FF FF 00 05 (A1 = DATA/Input, 01 = id)
        assertEquals("00 00 00 FF FF FF FF FF FF 00 05", hex(emptySet()))
    }

    @Test
    fun `boton de reproduccion viaja solo como codigo`() {
        assertEquals("00 00 00 32 FF FF FF FF FF 01 05", hex(setOf(RemoteKey.PLAY)))
    }

    @Test
    fun `boton de mando viaja como codigo y como bit`() {
        assertEquals("00 10 00 5C FF FF FF FF FF 01 05", hex(setOf(RemoteKey.TRIANGLE)))
        assertEquals("80 00 00 57 FF FF FF FF FF 01 05", hex(setOf(RemoteKey.LEFT)))
        assertEquals("00 00 01 43 FF FF FF FF FF 01 05", hex(setOf(RemoteKey.PS)))
        assertEquals("00 00 08 0B FF FF FF FF FF 01 05", hex(setOf(RemoteKey.ENTER)))
    }

    @Test
    fun `varios botones a la vez solo usan el mapa de bits`() {
        assertEquals("08 00 08 FF FF FF FF FF FF 01 05", hex(setOf(RemoteKey.START, RemoteKey.ENTER)))
    }

    @Test
    fun `hay 51 botones sin codigos ni bits repetidos`() {
        assertEquals(51, RemoteKey.entries.size)
        assertEquals(51, RemoteKey.entries.map { it.code }.toSet().size)
        val masked = RemoteKey.entries.filter { it.maskByte >= 0 }
        assertEquals(18, masked.size)
        assertEquals(18, masked.map { it.maskByte to it.maskBit }.toSet().size)
    }

    @Test
    fun `el mensaje lleva la cabecera de la captura del mando real`() {
        assertEquals("A1 01 00 00 00 FF FF FF FF FF FF 00 05", hexOf(BdRemote.inputMessage(emptySet())))
    }

    @Test
    fun `contesta a los mensajes de control`() {
        assertEquals("00", hexOf(BdRemote.controlReply(byteArrayOf(0x71))))
        assertEquals("00", hexOf(BdRemote.controlReply(byteArrayOf(0x53, 1, 2))))
        assertEquals("A3 04" + " 00".repeat(11), hexOf(BdRemote.controlReply(byteArrayOf(0x43, 4))))
        assertEquals("A1 01 00 00 00 FF FF FF FF FF FF 00 05", hexOf(BdRemote.controlReply(byteArrayOf(0x41, 1))))
        // Lo que la PS3 real pregunta a su mando tras el primer botón.
        val question = byteArrayOf(0x49, 0x01, 0x10, 0x00)
        assertEquals(true, BdRemote.isGetReport(question))
        assertEquals("A1 01 00 00 00 FF FF FF FF FF FF 00 05", hexOf(BdRemote.controlReply(question)))
        assertEquals(false, BdRemote.isGetReport(byteArrayOf(0x71)))
        assertEquals(null, BdRemote.controlReply(byteArrayOf(0x15)))
        assertEquals(null, BdRemote.controlReply(byteArrayOf()))
    }
}
