#!/usr/bin/env python3
"""Registra el móvil en la PS3 como mando BD, una sola vez, usando el Bluetooth del PC.

La PS3 solo encuentra su mando con una búsqueda Bluetooth limitada que Android no contesta. Este
programa la contesta en lugar del móvil: adopta durante unos minutos la dirección Bluetooth del
móvil y se presenta como "BD Remote Control". La consola apunta esa dirección y, desde entonces, el
que se conecta es el móvil.

Se ejecuta como root en Linux (WSL vale). Solo usa la biblioteca estándar y el Bluetooth del kernel.
"""
import argparse
import ctypes
import os
import select
import socket
import struct
import sys
import time

NAME = "BD Remote Control"
PIN = b"0000"
PSM_SDP, PSM_CONTROL, PSM_INTERRUPT = 1, 17, 19

HID_DESCRIPTOR = bytes.fromhex(
    "05010905a1018501150026ff007508950b0600ff0901810085 01950b0901b100"
    "8502950b0901b1008503950b0901b1008504950b0901b1008505950b0901b1008506950b0901b100c000"
)
RELEASED = bytes.fromhex("a1 01 000000 ffffffffffff 00 05")
START_ENTER = bytes.fromhex("a1 01 080008 ffffffffffff 01 05")


def log(text):
    print(time.strftime("%H:%M:%S"), text, flush=True)


# --- SDP: la ficha del mando real, publicada en la wiki de Fedora ---------------------------------

def _sized(kind, body):
    if len(body) < 256:
        return bytes([kind << 3 | 5, len(body)]) + body
    return bytes([kind << 3 | 6]) + struct.pack(">H", len(body)) + body


def u8(v): return bytes([0x08, v])
def u16(v): return b"\x09" + struct.pack(">H", v)
def u32(v): return b"\x0a" + struct.pack(">I", v)
def uuid(v): return b"\x19" + struct.pack(">H", v)
def text(v): return _sized(4, v if isinstance(v, bytes) else v.encode())
def flag(v): return bytes([0x28, v])
def seq(*items): return _sized(6, b"".join(items))


LANGUAGE = seq(u16(0x656E), u16(0x006A), u16(0x0100))
HID_RECORD = {
    0x0000: u32(0x00010000),
    0x0001: seq(uuid(0x1124)),
    0x0004: seq(seq(uuid(0x0100), u16(PSM_CONTROL)), seq(uuid(0x0011))),
    0x0005: seq(uuid(0x1002)),
    0x0006: LANGUAGE,
    0x0009: seq(seq(uuid(0x1124), u16(0x0100))),
    0x000D: seq(seq(seq(uuid(0x0100), u16(PSM_INTERRUPT)), seq(uuid(0x0011)))),
    0x0100: text(NAME),
    0x0101: text(NAME),
    0x0102: text("Sony Computer Entertainment Inc"),
    0x0200: u16(0x0100),
    0x0201: u16(0x0111),
    0x0202: u8(0x0C),
    0x0203: u8(0x21),
    0x0204: flag(1),
    0x0205: flag(1),
    0x0206: seq(seq(u8(0x22), text(HID_DESCRIPTOR))),
    0x0207: seq(seq(u16(0x0409), u16(0x0100))),
    0x0208: flag(0),
    0x0209: flag(1),
    0x020A: flag(1),
    0x020B: u16(0x0100),
    0x020C: u16(0x1F40),
    0x020D: flag(0),
    0x020E: flag(0),
}
PNP_RECORD = {
    0x0000: u32(0x00010001),
    0x0001: seq(uuid(0x1200)),
    0x0005: seq(uuid(0x1002)),
    0x0009: seq(seq(uuid(0x1200), u16(0x0103))),
    0x0200: u16(0x0103),
    0x0201: u16(0x054C),
    0x0202: u16(0x0306),
    0x0203: u16(0x0100),
    0x0204: flag(1),
    0x0205: u16(0x0002),
}
RECORDS = [
    (0x00010000, {0x1124, 0x0100, 0x0011, 0x1002}, HID_RECORD),
    (0x00010001, {0x1200, 0x1002}, PNP_RECORD),
]


def read_element(data, pos):
    """Devuelve (tipo, contenido, posición siguiente) de un elemento SDP."""
    kind, size = data[pos] >> 3, data[pos] & 7
    pos += 1
    if kind == 0:
        return kind, b"", pos
    if size <= 4:
        length = 1 << size
    elif size == 5:
        length, pos = data[pos], pos + 1
    elif size == 6:
        length, pos = struct.unpack_from(">H", data, pos)[0], pos + 2
    else:
        length, pos = struct.unpack_from(">I", data, pos)[0], pos + 4
    return kind, data[pos:pos + length], pos + length


def children(body):
    pos, found = 0, []
    while pos < len(body):
        kind, value, pos = read_element(body, pos)
        found.append((kind, value))
    return found


def wanted_uuids(body):
    """UUID pedidos, reducidos a 16 bits (los de 32 y 128 llevan el valor en los bytes 2 y 3)."""
    return {int.from_bytes(v if len(v) == 2 else v[2:4], "big") for kind, v in children(body) if kind == 3}


def wanted_ranges(body):
    ranges = []
    for _, value in children(body):
        number = int.from_bytes(value, "big")
        ranges.append((number, number) if len(value) == 2 else (number >> 16, number & 0xFFFF))
    return ranges


def attribute_list(record, ranges):
    body = b"".join(u16(i) + v for i, v in sorted(record.items()) if any(a <= i <= b for a, b in ranges))
    return seq(body)


def sdp_reply(request, mtu=672):
    pdu, tid, _ = struct.unpack_from(">BHH", request)
    body = request[5:]

    def error(code):
        return struct.pack(">BHHH", 0x01, tid, 2, code)

    def paged(reply_id, full, limit, continuation):
        """Parte la respuesta; la continuación es la posición desde la que seguir."""
        start = struct.unpack(">H", continuation[1:3])[0] if continuation[0] == 2 else 0
        chunk = full[start:start + min(limit, mtu - 10)]
        end = start + len(chunk)
        more = b"\x02" + struct.pack(">H", end) if end < len(full) else b"\x00"
        payload = struct.pack(">H", len(chunk)) + chunk + more
        return struct.pack(">BHH", reply_id, tid, len(payload)) + payload

    if pdu == 0x02:  # búsqueda de servicios
        _, pattern, _ = read_element(body, 0)
        handles = [h for h, uuids, _ in RECORDS if wanted_uuids(pattern) <= uuids]
        payload = struct.pack(">HH", len(handles), len(handles)) + b"".join(struct.pack(">I", h) for h in handles) + b"\x00"
        return struct.pack(">BHH", 0x03, tid, len(payload)) + payload
    if pdu == 0x04:  # atributos de un servicio
        handle, limit = struct.unpack_from(">IH", body)
        _, ids, pos = read_element(body, 6)
        record = next((r for h, _, r in RECORDS if h == handle), None)
        if record is None:
            return error(0x0002)
        return paged(0x05, attribute_list(record, wanted_ranges(ids)), limit, body[pos:])
    if pdu == 0x06:  # búsqueda y atributos a la vez
        _, pattern, pos = read_element(body, 0)
        limit = struct.unpack_from(">H", body, pos)[0]
        _, ids, pos = read_element(body, pos + 2)
        ranges, uuids = wanted_ranges(ids), wanted_uuids(pattern)
        full = seq(*(attribute_list(r, ranges) for _, u, r in RECORDS if uuids <= u))
        return paged(0x07, full, limit, body[pos:])
    return error(0x0003)


def control_reply(message):
    """Respuesta del canal de control HID, o None si no lleva."""
    kind, param = message[0] >> 4, message[0] & 0x0F
    if kind == 0x4:  # GET_REPORT
        report_type = param & 3
        report_id = message[1] if len(message) > 1 else 1
        if report_type == 1:
            return RELEASED
        return bytes([0xA0 | report_type, report_id]) + bytes(11)
    if kind == 0x6:  # GET_PROTOCOL: informe
        return b"\xa0\x01"
    if kind in (0x5, 0x7, 0x9):  # SET_REPORT, SET_PROTOCOL, SET_IDLE
        return b"\x00"
    return None


# --- Control del adaptador por el canal de gestión del kernel -------------------------------------

class Mgmt:
    CMD_COMPLETE, CMD_STATUS = 0x0001, 0x0002
    INDEX_ADDED, CONNECTED, DISCONNECTED, PIN_REQUEST, CONFIRM_REQUEST = 0x0004, 0x000B, 0x000C, 0x000E, 0x000F

    def __init__(self, index):
        self.index = index
        self.pending = []
        self.sock = socket.socket(socket.AF_BLUETOOTH, socket.SOCK_RAW, socket.BTPROTO_HCI)
        # Python no sabe elegir el canal de gestión (3), así que el bind va por libc.
        address = struct.pack("<HHH", socket.AF_BLUETOOTH, 0xFFFF, 3)
        libc = ctypes.CDLL(None, use_errno=True)
        if libc.bind(self.sock.fileno(), address, len(address)):
            raise OSError(ctypes.get_errno(), "no se puede abrir el canal de gestión Bluetooth")

    def event(self, timeout):
        if not select.select([self.sock], [], [], timeout)[0]:
            return None
        data = self.sock.recv(4096)
        code, index, _ = struct.unpack_from("<HHH", data)
        return code, index, data[6:]

    def command(self, code, payload=b"", what="", must=True):
        self.sock.send(struct.pack("<HHH", code, self.index, len(payload)) + payload)
        limit = time.time() + 15
        while time.time() < limit:
            event = self.event(1)
            if event is None:
                continue
            kind, index, data = event
            if kind in (self.CMD_COMPLETE, self.CMD_STATUS) and index == self.index:
                done, status = struct.unpack_from("<HB", data)
                if done == code:
                    if status and must:
                        raise RuntimeError(f"{what or hex(code)}: el adaptador responde error 0x{status:02x}")
                    return status, data[3:]
            self.pending.append(event)
        raise RuntimeError(f"{what or hex(code)}: el adaptador no responde")

    def address(self):
        _, info = self.command(0x0004, what="leer el adaptador")
        return bytes_to_addr(info[:6])

    def set_address(self, address):
        self.command(0x0005, b"\x00", "apagar")
        self.command(0x0039, addr_to_bytes(address), "cambiar la dirección")
        # El kernel retira el adaptador y lo vuelve a poner ya con la dirección nueva.
        limit = time.time() + 15
        while time.time() < limit:
            event = self.event(1)
            if event and event[0] == self.INDEX_ADDED and event[1] == self.index:
                break
        for _ in range(10):
            time.sleep(0.5)
            try:
                if self.address() == address:
                    return
            except RuntimeError:
                pass
        raise RuntimeError("el adaptador no ha aceptado la dirección nueva")


def addr_to_bytes(address):
    return bytes.fromhex(address.replace(":", ""))[::-1]


def bytes_to_addr(data):
    return ":".join(f"{b:02X}" for b in data[::-1])


def become_remote(mgmt):
    mgmt.command(0x0005, b"\x00", "apagar")
    mgmt.command(0x002A, b"\x01", "activar Bluetooth clásico", must=False)
    mgmt.command(0x000D, b"\x00", "desactivar BLE", must=False)
    mgmt.command(0x002D, b"\x00", "desactivar Secure Connections", must=False)
    mgmt.command(0x000B, b"\x00", "desactivar SSP", must=False)  # el mando real es Bluetooth 2.0
    mgmt.command(0x000A, b"\x00", "desactivar autenticación", must=False)
    mgmt.command(0x0009, b"\x01", "permitir emparejamiento", must=False)
    mgmt.command(0x000F, NAME.encode().ljust(249, b"\0") + b"BD Remote\0\0", "poner el nombre")
    mgmt.command(0x000E, bytes([0x05, 0x0C]), "poner la clase")
    mgmt.command(0x0005, b"\x01", "encender")
    mgmt.command(0x0007, b"\x01", "hacer conectable")


def be_discoverable(mgmt, seconds):
    # 2 = limitado: contesta a la búsqueda LIAC y añade el bit 0x2000 a la clase (0x00250C).
    mgmt.command(0x0006, struct.pack("<BH", 2, seconds), "hacer visible (limitado)")


def listen(psm):
    server = socket.socket(socket.AF_BLUETOOTH, socket.SOCK_SEQPACKET, socket.BTPROTO_L2CAP)
    # SOL_BLUETOOTH, BT_SECURITY, nivel bajo: sin autenticación con equipos anteriores a Bluetooth 2.1.
    server.setsockopt(274, 4, struct.pack("BB", 1, 0))
    server.bind((socket.BDADDR_ANY, psm))
    server.listen(4)
    return server


def run(mgmt, minutes):
    """Atiende a la consola hasta que abre los dos canales HID. Devuelve su dirección, o None."""
    servers = {listen(psm): psm for psm in (PSM_SDP, PSM_CONTROL, PSM_INTERRUPT)}
    clients, hid, registered_at, console = {}, {}, None, None
    deadline, visible_until = time.time() + minutes * 60, 0
    try:
        while time.time() < deadline:
            now = time.time()
            if registered_at and now - registered_at > 6:
                return console
            if not registered_at and now > visible_until:
                be_discoverable(mgmt, 120)
                visible_until = now + 115
                log("Visible como mando BD. Inicia el registro en la PS3.")
            for event in [mgmt.pending.pop(0) for _ in range(len(mgmt.pending))]:
                handle_event(mgmt, event)
            ready = select.select([mgmt.sock, *servers, *clients], [], [], 0.5)[0]
            for sock in ready:
                if sock is mgmt.sock:
                    handle_event(mgmt, mgmt.event(0))
                elif sock in servers:
                    client, (peer, *_) = sock.accept()
                    clients[client] = (servers[sock], peer.upper())
                    log(f"{peer.upper()} abre el canal {servers[sock]}")
                    if servers[sock] != PSM_SDP:
                        hid.setdefault(peer.upper(), {})[servers[sock]] = client
                        if len(hid[peer.upper()]) == 2 and not registered_at:
                            console, registered_at = peer.upper(), time.time()
                            interrupt = hid[console][PSM_INTERRUPT]
                            interrupt.send(START_ENTER)
                            interrupt.send(RELEASED)
                            log("La PS3 ha aceptado el mando. Esperando a que termine…")
                else:
                    psm, peer = clients[sock]
                    try:
                        data = sock.recv(4096)
                    except OSError:
                        data = b""
                    if not data:
                        log(f"{peer} cierra el canal {psm}")
                        clients.pop(sock)
                        if hid.get(peer, {}).get(psm) is sock:
                            hid[peer].pop(psm)
                        sock.close()
                        continue
                    log(f"canal {psm} recibe {data.hex(' ')}")
                    reply = sdp_reply(data) if psm == PSM_SDP else control_reply(data) if psm == PSM_CONTROL else None
                    if reply:
                        sock.send(reply)
        return console
    finally:
        for sock in [*clients, *servers]:
            sock.close()


def handle_event(mgmt, event):
    if not event:
        return
    kind, index, data = event
    if index != mgmt.index:
        return
    if kind == Mgmt.PIN_REQUEST:
        log(f"{bytes_to_addr(data[:6])} pide PIN: se contesta 0000")
        mgmt.sock.send(struct.pack("<HHH", 0x0016, mgmt.index, 24) + data[:7] + bytes([len(PIN)]) + PIN.ljust(16, b"\0") )
    elif kind == Mgmt.CONNECTED:
        log(f"{bytes_to_addr(data[:6])} se ha conectado")
    elif kind == Mgmt.DISCONNECTED:
        log(f"{bytes_to_addr(data[:6])} se ha desconectado (motivo {data[7]})")


def main():
    parser = argparse.ArgumentParser(description="Registra el móvil en la PS3 como mando BD")
    parser.add_argument("direccion", help="dirección Bluetooth del móvil")
    parser.add_argument("--hci", type=int, default=0)
    parser.add_argument("--minutos", type=int, default=10)
    parser.add_argument("--ensayo", action="store_true", help="prepara el adaptador, lo comprueba y sale")
    args = parser.parse_args()
    if os.geteuid():
        sys.exit("Hay que ejecutarlo como root.")

    mgmt = Mgmt(args.hci)
    original = mgmt.address()
    log("Adaptador listo")
    try:
        mgmt.set_address(args.direccion.upper())
        become_remote(mgmt)
        log("El PC usa ahora la dirección del móvil")
        if args.ensayo:
            be_discoverable(mgmt, 60)
            for psm in (PSM_SDP, PSM_CONTROL, PSM_INTERRUPT):
                listen(psm).close()
            os.system(f"hciconfig hci{args.hci} -a | grep -vi 'bd address'; hcitool -i hci{args.hci} cmd 0x03 0x0039")
            log("ENSAYO CORRECTO")
            return
        console = run(mgmt, args.minutos)
        if console:
            print(f"PS3={console}", flush=True)
        else:
            sys.exit("La PS3 no ha llegado a conectarse.")
    finally:
        try:
            mgmt.set_address(original)
            log("Dirección original del PC restaurada")
        except (OSError, RuntimeError) as error:
            log(f"No se ha podido restaurar la dirección: {error}. Se restaura sola al reiniciar el PC.")


if __name__ == "__main__":
    main()
