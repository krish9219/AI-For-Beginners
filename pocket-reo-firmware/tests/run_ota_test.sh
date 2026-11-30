#!/bin/sh
# Makes throw-away keys + signed packages, then runs the OTA core tests against them.
set -e
cd "$(dirname "$0")/.."
D=/tmp/ota_test; rm -rf $D; mkdir -p $D/keys
python3 - <<PY
import os, struct, hashlib
from cryptography.hazmat.primitives.asymmetric import ec, utils
from cryptography.hazmat.primitives import hashes, serialization
D="$D"
def key(name):
    k=ec.generate_private_key(ec.SECP256R1())
    open(f"{D}/{name}_public.bin","wb").write(k.public_key().public_bytes(serialization.Encoding.X962, serialization.PublicFormat.UncompressedPoint))
    return k
vendor, dev, other = key("vendor"), key("dev"), key("other")
fw = b"\xe9" + os.urandom(299999)
def pkg(path, k, ver, minfrom, keyid=0, hw=1):
    man = b"REOFW1"+bytes([hw,keyid])+struct.pack("<III",ver,minfrom,len(fw))+hashlib.sha256(fw).digest()
    r,s = utils.decode_dss_signature(k.sign(man, ec.ECDSA(hashes.SHA256())))
    open(path,"wb").write(man + r.to_bytes(32,"big")+s.to_bytes(32,"big") + fw)
pkg(f"{D}/pkg_310.reo", vendor, 0x030100, 0)
pkg(f"{D}/pkg_290.reo", vendor, 0x020900, 0)
pkg(f"{D}/pkg_320_min305.reo", vendor, 0x030200, 0x030005)
pkg(f"{D}/pkg_dev_310.reo", dev, 0x030100, 0, keyid=1)
PY
g++ -std=c++17 -O1 -Wall -Isrc tests/test_ota.cpp -o $D/test_ota -lmbedcrypto
$D/test_ota $D
