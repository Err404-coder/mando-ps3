package com.ps3remote.app.protocol

/**
 * Los 51 botones del mando BD de la PS3 (CECHZRC1).
 *
 * [code] viaja en el byte de "botón único". Los botones que la consola admite combinados llevan
 * además un bit en el mapa de 24 bits ([maskByte], [maskBit]).
 *
 * Fuente: https://fedoraproject.org/wiki/Features/PlayStationBDRemote
 */
enum class RemoteKey(val code: Int, val maskByte: Int = -1, val maskBit: Int = 0) {
    NUM_1(0x00),
    NUM_2(0x01),
    NUM_3(0x02),
    NUM_4(0x03),
    NUM_5(0x04),
    NUM_6(0x05),
    NUM_7(0x06),
    NUM_8(0x07),
    NUM_9(0x08),
    NUM_0(0x09),
    ENTER(0x0B, 2, 3),
    RETURN(0x0E),
    CLEAR(0x0F),
    EJECT(0x16),
    TOP_MENU(0x1A),
    TIME(0x28),
    PREV(0x30),
    NEXT(0x31),
    PLAY(0x32),
    SCAN_REV(0x33),
    SCAN_FWD(0x34),
    STOP(0x38),
    PAUSE(0x39),
    POPUP_MENU(0x40),
    PS(0x43, 2, 0),
    SELECT(0x50, 0, 0),
    L3(0x51, 0, 1),
    R3(0x52, 0, 2),
    START(0x53, 0, 3),
    UP(0x54, 0, 4),
    RIGHT(0x55, 0, 5),
    DOWN(0x56, 0, 6),
    LEFT(0x57, 0, 7),
    L2(0x58, 1, 0),
    R2(0x59, 1, 1),
    L1(0x5A, 1, 2),
    R1(0x5B, 1, 3),
    TRIANGLE(0x5C, 1, 4),
    CIRCLE(0x5D, 1, 5),
    CROSS(0x5E, 1, 6),
    SQUARE(0x5F, 1, 7),
    SLOW_REV(0x60),
    SLOW_FWD(0x61),
    SUBTITLE(0x63),
    AUDIO(0x64),
    ANGLE(0x65),
    DISPLAY(0x70),
    BLUE(0x80),
    RED(0x81),
    GREEN(0x82),
    YELLOW(0x83),
}
