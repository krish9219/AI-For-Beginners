#!/usr/bin/env python3
"""REFERENCE phone-side updater (a stand-in for what the Reo One app does). NOT TESTED ON A REAL PET.

  pip install bleak
  python3 tools/ota_push.py PocketReo-3.1.0.reo --name "Pocket Reo"

Before running: on the pet, switch ON, plug in the charger, battery >= 50 %, then Settings -> App Pair so it shows
the 6-digit passkey; the OS asks for it when pairing. Desktop BLE stacks differ in how they bond; on a phone the app does this.
Protocol: see docs/OTA_PROTOCOL.md.
"""
import argparse, asyncio, struct, sys
from bleak import BleakClient, BleakScanner

SVC = "da7e1300-4ee7-49b0-a913-29a94b245e10"
CTRL, DATA, INFO, DEV = (f"da7e130{i}-4ee7-49b0-a913-29a94b245e10" for i in (1, 2, 3, 4))
ERR = ["ok", "bad frame", "bad magic", "wrong hardware", "bad signature", "key not allowed", "downgrade refused",
       "update an older step first", "image too big", "battery below 50%", "connect the charger", "switch is OFF",
       "pet is busy", "not authorised", "no space", "out of order", "flash write failed", "hash mismatch",
       "install failed", "timed out", "aborted", "charger removed", "size mismatch", "not started"]

async def main(path, name):
    pkg = open(path, "rb").read()
    begin, fw = pkg[:116], pkg[116:]
    dev = await BleakScanner.find_device_by_name(name, timeout=15)
    if not dev: sys.exit("pet not found (is App Pair open?)")
    events = asyncio.Queue()
    async with BleakClient(dev) as c:
        await c.pair() if hasattr(c, "pair") else None
        info = await c.read_gatt_char(INFO)
        ver, hw, pct, flags = struct.unpack_from("<IBBB", info)
        print(f"pet firmware {ver>>16}.{(ver>>8)&255}.{ver&255}, battery {pct}%, flags {flags:#04x} (1 usb, 2 switch, 4 dev, 16 idle, 32 update-ready)")
        if not flags & 32: sys.exit("pet is not ready for an update (charger? switch ON? battery >= 50%? idle?)")
        await c.start_notify(CTRL, lambda _, d: events.put_nowait(bytes(d)))
        await c.write_gatt_char(CTRL, b"\x01" + begin, response=True)
        ev = await asyncio.wait_for(events.get(), 10)
        if ev[0] != 0x81 or ev[1]: sys.exit(f"BEGIN refused: {ERR[ev[1]]}")
        chunk = max(20, c.mtu_size - 3 - 2); seq = 0; off = 0
        while off < len(fw):
            part = fw[off:off + chunk]
            await c.write_gatt_char(DATA, struct.pack("<H", seq) + part, response=False)
            seq += 1; off += len(part)
            while not events.empty():
                ev = events.get_nowait()
                if ev[0] == 0x84:   # out of order: resume from the sequence the pet expects
                    seq = struct.unpack_from("<I", ev, 2)[0]; off = seq * chunk
                elif ev[0] == 0x83 and ev[1]: sys.exit(f"update stopped: {ERR[ev[1]]}")
            if seq % 64 == 0: print(f"\r{100*off//len(fw)}%", end="", flush=True); await asyncio.sleep(0)
        await c.write_gatt_char(CTRL, b"\x02", response=True)
        ev = await asyncio.wait_for(events.get(), 20)
        print("\n" + ("installed - the pet restarts" if ev[:2] == b"\x83\x00" else f"failed: {ERR[ev[1]]}"))

ap = argparse.ArgumentParser(); ap.add_argument("package"); ap.add_argument("--name", default="Pocket Reo")
a = ap.parse_args(); asyncio.run(main(a.package, a.name))
