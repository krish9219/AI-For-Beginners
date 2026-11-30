// OTA core tests with REAL signatures.  Run via tests/run_ota_test.sh (it makes keys + packages first).
#include <cstdio>
#include <cstdlib>
#include <vector>
#include <string>
#include <fstream>
#include "ota_core.h"
#include "ota_crypto.h"

static int fails = 0;
#define CHECK(c) do { if (!(c)) { printf("FAIL line %d: %s\n", __LINE__, #c); ++fails; } } while (0)

static std::vector<uint8_t> load(const std::string &p) {
    std::ifstream f(p, std::ios::binary);
    if (!f) { printf("cannot open %s\n", p.c_str()); exit(2); }
    return std::vector<uint8_t>((std::istreambuf_iterator<char>(f)), {});
}

struct MemSink {
    std::vector<uint8_t> data; bool began = false, finished = false, aborted = false; bool failWrite = false, failBegin = false;
    bool begin(size_t) { if (failBegin) return false; began = true; data.clear(); return true; }
    bool write(const uint8_t *p, size_t n) { if (failWrite) return false; data.insert(data.end(), p, p + n); return true; }
    bool finish() { finished = true; return true; }
    void abort() { aborted = true; }
};

using Rx = Ota::Receiver<MemSink, Ota::Sha256, Ota::EcdsaVerifier>;

static Ota::Env goodEnv(uint32_t cur = 0x00030000) {
    Ota::Env e; e.batteryPct = 80; e.usb = true; e.switchOn = true; e.idle = true; e.authorized = true;
    e.currentVersion = cur; e.maxSize = 0x1E0000; return e;
}

// stream the firmware part of a package in 240-byte chunks
static Ota::Err stream(Rx &rx, const std::vector<uint8_t> &pkg, size_t chunk = 240, size_t from = 0, uint16_t seq0 = 0) {
    std::vector<uint8_t> fw(pkg.begin() + Ota::BEGIN_LEN + from, pkg.end());
    uint16_t seq = seq0;
    for (size_t off = 0; off < fw.size(); off += chunk) {
        const size_t n = std::min(chunk, fw.size() - off);
        std::vector<uint8_t> f(2 + n); f[0] = seq & 255; f[1] = seq >> 8; memcpy(&f[2], &fw[off], n);
        Ota::Err e = rx.data(f.data(), f.size());
        if (e != Ota::Ok) return e;
        ++seq;
    }
    return Ota::Ok;
}

int main(int argc, char **argv) {
    const std::string d = argc > 1 ? argv[1] : "/tmp/ota_test";
    auto vendorPub = load(d + "/vendor_public.bin"), devPub = load(d + "/dev_public.bin"), otherPub = load(d + "/other_public.bin");
    auto pkg = load(d + "/pkg_310.reo"), pkgOld = load(d + "/pkg_290.reo"), pkgMin = load(d + "/pkg_320_min305.reo"), pkgDev = load(d + "/pkg_dev_310.reo");
    auto fwOriginal = std::vector<uint8_t>(pkg.begin() + Ota::BEGIN_LEN, pkg.end());

    Ota::EcdsaVerifier ver; ver.vendorKey = vendorPub.data();
    MemSink sink; Ota::Sha256 sha; Rx rx(sink, sha, ver);
    const Ota::Env env = goodEnv();

    // 1) happy path: installs exactly the signed image
    CHECK(rx.begin(pkg.data(), Ota::BEGIN_LEN, env) == Ota::Ok && rx.state == Rx::Receiving);
    CHECK(stream(rx, pkg) == Ota::Ok);
    CHECK(rx.progressPct() == 100 && rx.end() == Ota::Ok && rx.state == Rx::Done);
    CHECK(sink.finished && sink.data == fwOriginal);

    // 2) every precondition, each on its own
    auto expect = [&](Ota::Env e, Ota::Err want) { MemSink s; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(pkg.data(), Ota::BEGIN_LEN, e) == want); CHECK(!s.began); };
    { Ota::Env e = env; e.authorized = false; expect(e, Ota::NotAuthorized); }
    { Ota::Env e = env; e.idle = false; expect(e, Ota::NotIdle); }
    { Ota::Env e = env; e.switchOn = false; expect(e, Ota::SwitchOff); }
    { Ota::Env e = env; e.usb = false; expect(e, Ota::NotCharging); }
    { Ota::Env e = env; e.batteryPct = 49; expect(e, Ota::LowBattery); }
    { Ota::Env e = env; e.batteryPct = 50; MemSink s; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(pkg.data(), Ota::BEGIN_LEN, e) == Ota::Ok); }   // exactly 50 % is allowed
    { Ota::Env e = env; e.maxSize = 1000; expect(e, Ota::TooBig); }

    // 3) version rules
    { MemSink s; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(pkgOld.data(), Ota::BEGIN_LEN, env) == Ota::Downgrade); }
    { MemSink s; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(pkg.data(), Ota::BEGIN_LEN, goodEnv(0x00030100)) == Ota::Downgrade); }   // same version
    { MemSink s; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(pkgMin.data(), Ota::BEGIN_LEN, env) == Ota::TooOldToUpdate); }           // needs 3.0.5 first
    { Ota::Env e = goodEnv(0x00030005); MemSink s; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(pkgMin.data(), Ota::BEGIN_LEN, e) == Ota::Ok); }
    { Ota::Env e = goodEnv(0x00030100); e.devMode = true; MemSink s; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(pkg.data(), Ota::BEGIN_LEN, e) == Ota::Ok); }   // dev mode may reinstall

    // 4) signatures: tampered manifest, tampered signature, wrong key, truncated frame, bad magic
    for (size_t pos : {8u, 16u, 25u, 52u, 80u, 115u}) {
        auto bad = pkg; bad[pos] ^= 1;
        MemSink s; Ota::Sha256 h; Rx r(s, h, ver);
        Ota::Err e = r.begin(bad.data(), Ota::BEGIN_LEN, env);
        CHECK(e == Ota::BadSignature || e == Ota::Downgrade || e == Ota::TooBig || e == Ota::TooOldToUpdate || e == Ota::WrongHardware);
        CHECK(!s.began);
    }
    { Ota::EcdsaVerifier v2; v2.vendorKey = otherPub.data(); MemSink s; Ota::Sha256 h; Rx r(s, h, v2); CHECK(r.begin(pkg.data(), Ota::BEGIN_LEN, env) == Ota::BadSignature); }
    { MemSink s; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(pkg.data(), Ota::BEGIN_LEN - 1, env) == Ota::BadFrame); }
    { auto bad = pkg; bad[0] = 'X'; MemSink s; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(bad.data(), Ota::BEGIN_LEN, env) == Ota::BadMagic); }
    { auto bad = pkg; bad[6] = 2; MemSink s; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(bad.data(), Ota::BEGIN_LEN, env) == Ota::WrongHardware); }

    // 5) developer key: refused unless developer mode is on AND a key is enrolled
    { Ota::EcdsaVerifier v2; v2.vendorKey = vendorPub.data(); v2.devKey = devPub.data(); MemSink s; Ota::Sha256 h; Rx r(s, h, v2);
      CHECK(r.begin(pkgDev.data(), Ota::BEGIN_LEN, env) == Ota::KeyNotAllowed);                         // normal mode
      Ota::Env e = env; e.devMode = true; CHECK(r.begin(pkgDev.data(), Ota::BEGIN_LEN, e) == Ota::KeyNotAllowed);   // no key enrolled
      e.devKeyEnrolled = true; CHECK(r.begin(pkgDev.data(), Ota::BEGIN_LEN, e) == Ota::Ok);
      Ota::EcdsaVerifier v3; v3.vendorKey = vendorPub.data(); MemSink s3; Ota::Sha256 h3; Rx r3(s3, h3, v3);   // enrolled flag but wrong key material
      CHECK(r3.begin(pkgDev.data(), Ota::BEGIN_LEN, e) == Ota::BadSignature); }

    // 6) payload attacks: one flipped bit anywhere in the image is caught by the signed hash and NOTHING is installed
    for (size_t pos : {0u, 1u, 5000u, 150000u}) {
        auto bad = pkg; bad[Ota::BEGIN_LEN + pos] ^= 0x40;
        MemSink s; Ota::Sha256 h; Rx r(s, h, ver);
        CHECK(r.begin(bad.data(), Ota::BEGIN_LEN, env) == Ota::Ok && stream(r, bad) == Ota::Ok);
        CHECK(r.end() == Ota::HashMismatch && !s.finished && s.aborted && r.state == Rx::Idle);
    }
    { auto shortPkg = std::vector<uint8_t>(pkg.begin(), pkg.end() - 1000);                 // truncated transfer
      MemSink s; Ota::Sha256 h; Rx r(s, h, ver); r.begin(pkg.data(), Ota::BEGIN_LEN, env); stream(r, shortPkg);
      CHECK(r.end() == Ota::SizeMismatch && !s.finished); }
    { auto longPkg = pkg; longPkg.insert(longPkg.end(), 300, 0xAA);                       // extra bytes
      MemSink s; Ota::Sha256 h; Rx r(s, h, ver); r.begin(pkg.data(), Ota::BEGIN_LEN, env);
      CHECK(stream(r, longPkg) == Ota::TooBig && !s.finished); }

    // 7) transfer behaviour: out-of-order, resume, write failure, abort, data before BEGIN
    { MemSink s; Ota::Sha256 h; Rx r(s, h, ver); r.begin(pkg.data(), Ota::BEGIN_LEN, env);
      uint8_t f[10] = {5, 0, 1, 2, 3, 4, 5, 6, 7, 8};
      CHECK(r.data(f, sizeof f) == Ota::OutOfOrder && r.nextSeq == 0);                      // reports where to resume
      CHECK(stream(r, pkg, 240, 0, 0) == Ota::Ok && r.end() == Ota::Ok); }
    { MemSink s; Ota::Sha256 h; Rx r(s, h, ver); r.begin(pkg.data(), Ota::BEGIN_LEN, env);   // resume after a dropped link
      std::vector<uint8_t> fw(pkg.begin() + Ota::BEGIN_LEN, pkg.end()); uint16_t seq = 0; size_t off = 0;
      for (; off < 24000; off += 240, ++seq) { std::vector<uint8_t> f(242); f[0] = seq; f[1] = seq >> 8; memcpy(&f[2], &fw[off], 240); CHECK(r.data(f.data(), f.size()) == Ota::Ok); }
      CHECK(stream(r, pkg, 240, off, seq) == Ota::Ok && r.end() == Ota::Ok && s.data == fwOriginal); }
    { MemSink s; s.failWrite = true; Ota::Sha256 h; Rx r(s, h, ver); r.begin(pkg.data(), Ota::BEGIN_LEN, env);
      CHECK(stream(r, pkg) == Ota::WriteFailed && r.state == Rx::Idle && s.aborted); }
    { MemSink s; s.failBegin = true; Ota::Sha256 h; Rx r(s, h, ver); CHECK(r.begin(pkg.data(), Ota::BEGIN_LEN, env) == Ota::NoSpace && r.state == Rx::Idle); }
    { MemSink s; Ota::Sha256 h; Rx r(s, h, ver); r.begin(pkg.data(), Ota::BEGIN_LEN, env); r.abort(Ota::ChargerRemoved);
      CHECK(r.state == Rx::Idle && s.aborted && r.lastErr == Ota::ChargerRemoved); uint8_t f[4] = {0, 0, 1, 2}; CHECK(r.data(f, 4) == Ota::NotStarted && r.end() == Ota::NotStarted); }
    { MemSink s; Ota::Sha256 h; Rx r(s, h, ver); uint8_t f[4] = {0, 0, 1, 2}; CHECK(r.data(f, 4) == Ota::NotStarted); }
    { MemSink s; Ota::Sha256 h; Rx r(s, h, ver); r.begin(pkg.data(), Ota::BEGIN_LEN, env); stream(r, pkg, 240, 0, 0);   // a new BEGIN restarts cleanly
      CHECK(r.begin(pkg.data(), Ota::BEGIN_LEN, env) == Ota::Ok && r.received == 0 && s.aborted); }

    printf(fails ? "OTA TESTS FAILED (%d)\n" : "ota tests: all passed\n", fails);
    return fails ? 1 : 0;
}
