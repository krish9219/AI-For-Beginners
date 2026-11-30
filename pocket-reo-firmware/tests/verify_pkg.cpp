// Checks that a package made by tools/ota_sign.py is accepted using the firmware's embedded vendor key.
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <vector>
#include <iterator>
#include "ota_core.h"
#include "ota_crypto.h"
#include "ota_pubkey.h"
struct MemSink { std::vector<uint8_t> d; bool begin(size_t) { return true; } bool write(const uint8_t *p, size_t n) { d.insert(d.end(), p, p + n); return true; } bool finish() { return true; } void abort() {} };
int main(int argc, char **argv) {   // verify_pkg <package.reo> [current version, hex, default 030000]
    std::ifstream f(argv[1], std::ios::binary); std::vector<uint8_t> pkg((std::istreambuf_iterator<char>(f)), {});
    Ota::EcdsaVerifier v; v.vendorKey = REO_VENDOR_PUBKEY; MemSink s; Ota::Sha256 h; Ota::Receiver<MemSink, Ota::Sha256, Ota::EcdsaVerifier> r(s, h, v);
    Ota::Env e; e.batteryPct = 90; e.usb = e.switchOn = e.idle = e.authorized = true; e.currentVersion = argc > 2 ? (uint32_t)strtoul(argv[2], nullptr, 16) : 0x00030000; e.maxSize = 0x1E0000;
    if (r.begin(pkg.data(), Ota::BEGIN_LEN, e) != Ota::Ok) { printf("BEGIN rejected: %s\n", Ota::errText(r.lastErr)); return 1; }
    for (size_t o = Ota::BEGIN_LEN, seq = 0; o < pkg.size(); o += 240, ++seq) {
        size_t n = std::min<size_t>(240, pkg.size() - o); std::vector<uint8_t> fr(2 + n); fr[0] = seq; fr[1] = seq >> 8; memcpy(&fr[2], &pkg[o], n);
        if (r.data(fr.data(), fr.size()) != Ota::Ok) { printf("data rejected\n"); return 1; }
    }
    if (r.end() != Ota::Ok) { printf("END rejected: %s\n", Ota::errText(r.lastErr)); return 1; }
    printf("ota_sign.py package accepted with the embedded vendor key (%u bytes, version 0x%06x)\n", (unsigned)s.d.size(), r.m.version);
    return 0;
}
