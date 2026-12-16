#!/usr/bin/env python3
"""Deja en el móvil una ficha de la PS3 con la que Android acepta hablarle sin autenticación.

La PS3 habla con su mando por canales L2CAP básicos y sin autenticar. Android 17 solo los abre hacia
equipos sin modo ERTM, como la PS3, si entre sus servicios consta SKIP_ERTM_UUID (véase
l2c_should_skip_ertm en la pila Bluetooth de Android). La consola no lo anuncia, así que el PC adopta
su dirección un momento, lo anuncia y se empareja con el móvil.

Llama el PC al móvil, y no al revés, porque una PS3 en reposo sigue escuchando en esa misma dirección
y podría contestar ella. Basta con que esté apagada con el mando; no hace falta desenchufarla.
"""
import argparse
import os
import select
import socket
import struct
import sys
import time
import uuid

import registrar_ps3 as r
from registrar_ps3 import Mgmt, log, seq, u16, u32

SKIP_ERTM_UUID = uuid.UUID("74ec2172-0bad-4d01-8f77-997b2be0722a")
NEW_LINK_KEY = 0x0009

RECORD = {
    0x0000: u32(0x00010000),
    0x0001: seq(b"\x1c" + SKIP_ERTM_UUID.bytes),
    0x0004: seq(seq(r.uuid(0x0100), u16(0x1001))),
    0x0005: seq(r.uuid(0x1002)),
}


def become_console(mgmt):
    mgmt.command(0x0005, b"\x00", "apagar")
    mgmt.command(0x0012, b"\x00\x00\x00", "olvidar claves", must=False)
    mgmt.command(0x002A, b"\x01", "activar Bluetooth clásico", must=False)
    mgmt.command(0x000B, b"\x01", "activar SSP", must=False)
    mgmt.command(0x000D, b"\x00", "desactivar BLE", must=False)
    mgmt.command(0x0018, b"\x03", "sin pantalla ni teclado", must=False)
    mgmt.command(0x0009, b"\x01", "permitir emparejamiento")
    mgmt.command(0x000F, b"PS3".ljust(249, b"\0") + b"PS3".ljust(11, b"\0"), "poner el nombre")
    mgmt.command(0x0005, b"\x01", "encender")
    mgmt.command(0x0007, b"\x01", "hacer conectable")


def call_phone(mgmt, phone):
    """Abre la conexión y la mantiene con un canal SDP; sobre ella se pide el emparejamiento."""
    for attempt in range(1, 6):
        link = socket.socket(socket.AF_BLUETOOTH, socket.SOCK_SEQPACKET, socket.BTPROTO_L2CAP)
        link.settimeout(12)
        try:
            link.connect((phone, r.PSM_SDP))
            break
        except OSError as error:
            log(f"el móvil no contesta (intento {attempt}): {error}")
            link.close()
            time.sleep(1)
    else:
        sys.exit("No se ha podido conectar con el móvil.")
    log("conectado con el móvil: ACEPTA EL AVISO que sale en su pantalla")
    request = r.addr_to_bytes(phone) + b"\x00\x03"  # Bluetooth clásico, sin pantalla ni teclado
    mgmt.sock.send(struct.pack("<HHH", 0x0019, mgmt.index, len(request)) + request)
    return link


def run(mgmt, phone, seconds):
    r.RECORDS[:] = [(0x00010000, {0x0100, 0x1002}, RECORD)]
    server, clients = r.listen(r.PSM_SDP), []
    link = call_phone(mgmt, phone)
    paired = served = False
    quiet_since, deadline = None, time.time() + seconds
    try:
        while time.time() < deadline:
            if paired and served and not clients and time.time() - quiet_since > 4:
                return True
            events = [mgmt.pending.pop(0) for _ in range(len(mgmt.pending))]
            for sock in select.select([mgmt.sock, server, *clients], [], [], 0.5)[0]:
                if sock is mgmt.sock:
                    events.append(mgmt.event(0))
                elif sock is server:
                    clients.append(server.accept()[0])
                else:
                    try:
                        data = sock.recv(4096)
                    except OSError:
                        data = b""
                    if data:
                        sock.send(r.sdp_reply(data))
                        served = True
                        log("el móvil ha leído la ficha")
                    else:
                        clients.remove(sock)
                        sock.close()
                    quiet_since = time.time()
            for event in events:
                if not event or event[1] != mgmt.index:
                    continue
                kind, _, data = event
                if kind == Mgmt.CONFIRM_REQUEST:
                    log("confirmando el emparejamiento")
                    mgmt.sock.send(struct.pack("<HHH", 0x001C, mgmt.index, 7) + data[:7])
                elif kind == Mgmt.CMD_COMPLETE and data[:2] == b"\x19\x00" and data[2]:
                    log(f"el móvil ha rechazado el emparejamiento (0x{data[2]:02x})")
                    return False
                elif kind == NEW_LINK_KEY:
                    paired, quiet_since = True, time.time()
                    log("emparejado")
                else:
                    r.handle_event(mgmt, event)
        return False
    finally:
        for sock in [link, server, *clients]:
            sock.close()


def main():
    parser = argparse.ArgumentParser(description="Escribe en el móvil la ficha de la PS3")
    parser.add_argument("ps3", help="dirección Bluetooth de la PS3")
    parser.add_argument("movil", help="dirección Bluetooth del móvil")
    parser.add_argument("--hci", type=int, default=0)
    parser.add_argument("--segundos", type=int, default=120)
    args = parser.parse_args()
    if os.geteuid():
        sys.exit("Hay que ejecutarlo como root.")
    mgmt = Mgmt(args.hci)
    original = mgmt.address()
    try:
        mgmt.set_address(args.ps3.upper())
        become_console(mgmt)
        if not run(mgmt, args.movil.upper(), args.segundos):
            sys.exit("El móvil no ha completado el emparejamiento.")
        log("FICHA GUARDADA")
    finally:
        try:
            mgmt.set_address(original)
            log("Dirección original del PC restaurada")
        except (OSError, RuntimeError) as error:
            log(f"No se ha podido restaurar la dirección: {error}. Se restaura sola al reiniciar el PC.")


if __name__ == "__main__":
    main()
