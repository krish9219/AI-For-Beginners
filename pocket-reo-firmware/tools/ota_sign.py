#!/usr/bin/env python3
"""Turn a firmware .bin into a signed OTA package + the update.json the phone app shows.

  python3 tools/ota_sign.py release/PocketReo-3.1.0-firmware.bin --version 3.1.0 --min-from 3.0.0 \
          --notes "Faster pairing, new faces" --key keys/vendor_private.pem

Package layout:  manifest(52) + signature(64) + firmware.   Manifest: "REOFW1", hw, keyId, version u32, minFrom u32,
size u32, sha256(32).  Signature: ECDSA-P256 over SHA-256(manifest), raw r||s (64 bytes).
"""
import argparse, hashlib, json, os, struct
from cryptography.hazmat.primitives.asymmetric import ec, utils
from cryptography.hazmat.primitives import hashes, serialization

def ver(s):
    a, b, c = (int(x) for x in s.split("."))
    return (a << 16) | (b << 8) | c

ap = argparse.ArgumentParser()
ap.add_argument("firmware"); ap.add_argument("--version", required=True); ap.add_argument("--min-from", default="0.0.0")
ap.add_argument("--key", required=True); ap.add_argument("--key-id", type=int, default=0, choices=[0, 1])
ap.add_argument("--hw", type=int, default=1); ap.add_argument("--notes", default=""); ap.add_argument("--out", default=None)
a = ap.parse_args()
fw = open(a.firmware, "rb").read()
assert fw[0] == 0xE9, "not an ESP32 app image (first byte must be 0xE9)"
man = b"REOFW1" + bytes([a.hw, a.key_id]) + struct.pack("<III", ver(a.version), ver(a.min_from), len(fw)) + hashlib.sha256(fw).digest()
assert len(man) == 52
priv = serialization.load_pem_private_key(open(a.key, "rb").read(), None)
der = priv.sign(man, ec.ECDSA(hashes.SHA256()))
r, s = utils.decode_dss_signature(der)
sig = r.to_bytes(32, "big") + s.to_bytes(32, "big")
out = a.out or f"PocketReo-{a.version}.reo"
open(out, "wb").write(man + sig + fw)
info = {"version": a.version, "minFrom": a.min_from, "hardware": a.hw, "size": len(fw),
        "sha256": hashlib.sha256(fw).hexdigest(), "package": os.path.basename(out),
        "packageSha256": hashlib.sha256(man + sig + fw).hexdigest(), "notes": a.notes}
json.dump(info, open(os.path.splitext(out)[0] + ".json", "w"), indent=2)
print(out, len(man + sig + fw), "bytes;", os.path.splitext(out)[0] + ".json")
