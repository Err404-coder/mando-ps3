import struct
import unittest

import registrar_ps3 as r


def request(pdu, body, tid=7):
    return struct.pack(">BHH", pdu, tid, len(body)) + body


class SdpTest(unittest.TestCase):
    def collect(self, pattern, limit, mtu=672):
        full, state = b"", b"\x00"
        for _ in range(100):
            body = r.seq(*(r.uuid(u) for u in pattern)) + struct.pack(">H", limit) + r.seq(r.u32(0x0000FFFF)) + state
            reply = r.sdp_reply(request(0x06, body), mtu)
            kind, tid, size = struct.unpack_from(">BHH", reply)
            self.assertEqual((kind, tid, size), (0x07, 7, len(reply) - 5))
            self.assertLessEqual(len(reply), mtu)
            count = struct.unpack_from(">H", reply, 5)[0]
            full += reply[7:7 + count]
            state = reply[7 + count:]
            if state == b"\x00":
                return full
        self.fail("la respuesta no termina")

    def test_descriptor_igual_al_de_la_app(self):
        self.assertEqual(len(r.HID_DESCRIPTOR), 74)

    def test_hid_entero_y_partido_coinciden(self):
        whole = self.collect([0x1124], 0xFFFF)
        self.assertEqual(whole, self.collect([0x1124], 48, mtu=48 + 10))
        kind, body, end = r.read_element(whole, 0)
        self.assertEqual((kind, end), (6, len(whole)))
        records = r.children(body)
        self.assertEqual(len(records), 1)
        items = r.children(records[0][1])
        ids = [int.from_bytes(v, "big") for _, v in items[0::2]]
        self.assertEqual(ids, sorted(r.HID_RECORD))
        self.assertIn(r.HID_DESCRIPTOR, whole)

    def test_l2cap_publico_y_pnp(self):
        self.assertEqual(len(r.children(r.read_element(self.collect([0x1002], 0xFFFF), 0)[1])), 2)
        self.assertIn(r.u16(0x0306), self.collect([0x1200], 0xFFFF))
        self.assertEqual(self.collect([0x1108], 0xFFFF), r.seq())

    def test_uuid_de_128_bits(self):
        base = bytes.fromhex("0000112400001000800000805f9b34fb")
        self.assertEqual(r.wanted_uuids(b"\x1c" + base), {0x1124})

    def test_busqueda_y_atributos_por_separado(self):
        reply = r.sdp_reply(request(0x02, r.seq(r.uuid(0x1124)) + b"\x00\x10\x00"))
        self.assertEqual(reply[5:], bytes.fromhex("0001 0001 00010000 00"))
        body = struct.pack(">IH", 0x00010000, 0xFFFF) + r.seq(r.u16(0x0100)) + b"\x00"
        self.assertIn(b"BD Remote Control", r.sdp_reply(request(0x04, body)))
        missing = struct.pack(">IH", 99, 0xFFFF) + r.seq(r.u16(0x0100)) + b"\x00"
        self.assertEqual(r.sdp_reply(request(0x04, missing))[0], 0x01)


class HidTest(unittest.TestCase):
    def test_control(self):
        self.assertEqual(r.control_reply(b"\x41\x01"), r.RELEASED)
        self.assertEqual(r.control_reply(b"\x43\x03")[:2], b"\xa3\x03")
        self.assertEqual(r.control_reply(b"\x71"), b"\x00")
        self.assertIsNone(r.control_reply(b"\x15"))

    def test_informes(self):
        self.assertEqual(len(r.RELEASED), 13)
        self.assertEqual(len(r.START_ENTER), 13)

    def test_direccion(self):
        self.assertEqual(r.bytes_to_addr(r.addr_to_bytes("00:19:C1:2D:91:F2")), "00:19:C1:2D:91:F2")


if __name__ == "__main__":
    unittest.main()
