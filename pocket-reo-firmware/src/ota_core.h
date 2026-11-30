#pragma once
// Phone-mediated firmware update (OTA) core: no radio, no flash, no Arduino. Unit-tested on a PC
// (tests/test_ota.cpp) with real ECDSA signatures, then used unchanged by the firmware.
//
// The phone app downloads a signed package (52-byte manifest + 64-byte signature + firmware image) and
// streams it to the pet over BLE. The pet checks, in this order:
//   authorised BLE bond -> idle -> slide switch ON -> USB charger present -> battery >= 50 %
//   -> manifest sane (hardware rev, size, version rules) -> ECDSA-P256 signature -> then writes the image,
//   hashing as it goes, and only installs it if the SHA-256 equals the signed one.
#include <stdint.h>
#include <string.h>

namespace Ota {

constexpr uint8_t HW_REV = 1;
constexpr uint8_t MIN_BATTERY_PCT = 50;
constexpr size_t MANIFEST_LEN = 52;
constexpr size_t SIG_LEN = 64;
constexpr size_t BEGIN_LEN = MANIFEST_LEN + SIG_LEN;     // payload of the BEGIN command

enum Err : uint8_t {
    Ok = 0, BadFrame, BadMagic, WrongHardware, BadSignature, KeyNotAllowed, Downgrade, TooOldToUpdate,
    TooBig, LowBattery, NotCharging, SwitchOff, NotIdle, NotAuthorized, NoSpace, OutOfOrder, WriteFailed,
    HashMismatch, InstallFailed, Timeout, Aborted, ChargerRemoved, SizeMismatch, NotStarted
};

inline const char *errText(Err e) {
    static const char *const t[] = {"ok", "bad frame", "bad magic", "wrong hardware", "bad signature", "key not allowed",
        "downgrade refused", "update an older step first", "image too big", "battery below 50%", "connect the charger",
        "switch is OFF", "pet is busy", "not authorised", "no space", "out of order", "flash write failed",
        "hash mismatch", "install failed", "timed out", "aborted", "charger removed", "size mismatch", "not started"};
    return e < sizeof t / sizeof t[0] ? t[e] : "?";
}

struct Env {                       // what the firmware knows at the moment BEGIN arrives
    uint8_t batteryPct = 0;
    bool usb = false, switchOn = false, idle = false, authorized = false;
    bool devMode = false, devKeyEnrolled = false;
    uint32_t currentVersion = 0;   // 0x00MMmmpp
    uint32_t maxSize = 0;          // size of the free app slot
};

struct Manifest {
    uint8_t hw = 0, keyId = 0;     // keyId 0 = vendor key, 1 = developer key (needs developer mode)
    uint32_t version = 0, minFrom = 0, size = 0;
    uint8_t sha[32] = {};
};

inline uint32_t rd32(const uint8_t *p) { return p[0] | (uint32_t)p[1] << 8 | (uint32_t)p[2] << 16 | (uint32_t)p[3] << 24; }
inline void wr32(uint8_t *p, uint32_t v) { p[0] = v; p[1] = v >> 8; p[2] = v >> 16; p[3] = v >> 24; }

inline bool parseManifest(const uint8_t *p, size_t n, Manifest &m) {
    if (n != MANIFEST_LEN || memcmp(p, "REOFW1", 6) != 0) return false;
    m.hw = p[6]; m.keyId = p[7];
    m.version = rd32(p + 8); m.minFrom = rd32(p + 12); m.size = rd32(p + 16);
    memcpy(m.sha, p + 20, 32);
    return true;
}
inline void buildManifest(uint8_t *out, const Manifest &m) {
    memcpy(out, "REOFW1", 6); out[6] = m.hw; out[7] = m.keyId;
    wr32(out + 8, m.version); wr32(out + 12, m.minFrom); wr32(out + 16, m.size);
    memcpy(out + 20, m.sha, 32);
}

// The standard rules every phone-style updater follows: charger connected, enough battery, device not busy.
inline Err preconditions(const Env &e) {
    if (!e.authorized) return NotAuthorized;
    if (!e.idle) return NotIdle;
    if (!e.switchOn) return SwitchOff;
    if (!e.usb) return NotCharging;
    if (e.batteryPct < MIN_BATTERY_PCT) return LowBattery;
    return Ok;
}

inline Err checkManifest(const Manifest &m, const Env &e) {
    if (m.hw != HW_REV) return WrongHardware;
    if (m.size < 4096 || m.size > e.maxSize) return TooBig;
    if (m.keyId > 1) return KeyNotAllowed;
    if (m.keyId == 1 && !(e.devMode && e.devKeyEnrolled)) return KeyNotAllowed;   // developer-signed images need developer mode
    if (!e.devMode) {
        if (m.version <= e.currentVersion) return Downgrade;                       // anti-rollback (same version too)
        if (e.currentVersion < m.minFrom) return TooOldToUpdate;                   // forces the intermediate step
    }
    return Ok;
}

// Sink: bool begin(size_t); bool write(const uint8_t*, size_t); bool finish(); void abort();
// Hasher: void start(); void update(const uint8_t*, size_t); void finish(uint8_t out[32]);
// Verifier: bool verify(uint8_t keyId, const uint8_t *msg, size_t n, const uint8_t sig[64]);
template <class Sink, class Hasher, class Verifier>
class Receiver {
public:
    enum State : uint8_t { Idle, Receiving, Done };
    Receiver(Sink &s, Hasher &h, Verifier &v) : sink(s), hash(h), ver(v) {}

    State state = Idle;
    Manifest m;
    uint32_t received = 0;
    uint16_t nextSeq = 0;
    Err lastErr = Ok;

    // frame = manifest(52) + signature(64)
    Err begin(const uint8_t *frame, size_t n, const Env &env) {
        if (state == Receiving) abort(Aborted);
        state = Idle; received = 0; nextSeq = 0;
        if (n != BEGIN_LEN) return lastErr = BadFrame;
        Err e = preconditions(env);
        if (e != Ok) return lastErr = e;
        if (!parseManifest(frame, MANIFEST_LEN, m)) return lastErr = BadMagic;
        e = checkManifest(m, env);
        if (e != Ok) return lastErr = e;
        if (!ver.verify(m.keyId, frame, MANIFEST_LEN, frame + MANIFEST_LEN)) return lastErr = BadSignature;
        if (!sink.begin(m.size)) return lastErr = NoSpace;
        hash.start();
        state = Receiving;
        return lastErr = Ok;
    }

    // frame = seq(u16 LE) + payload
    Err data(const uint8_t *frame, size_t n) {
        if (state != Receiving) return NotStarted;
        if (n < 3) return BadFrame;
        const uint16_t seq = frame[0] | (uint16_t)frame[1] << 8;
        if (seq != nextSeq) return OutOfOrder;                       // caller reports nextSeq so the phone can resume
        const size_t len = n - 2;
        if (received + len > m.size) { abort(TooBig); return TooBig; }
        if (!sink.write(frame + 2, len)) { abort(WriteFailed); return WriteFailed; }
        hash.update(frame + 2, len);
        received += len; ++nextSeq;
        return Ok;
    }

    Err end() {
        if (state != Receiving) return NotStarted;
        if (received != m.size) { abort(SizeMismatch); return SizeMismatch; }
        uint8_t h[32];
        hash.finish(h);
        if (memcmp(h, m.sha, 32) != 0) { abort(HashMismatch); return HashMismatch; }   // nothing is installed
        if (!sink.finish()) { abort(InstallFailed); return InstallFailed; }
        state = Done;
        return lastErr = Ok;
    }

    void abort(Err why = Aborted) {
        if (state == Receiving) sink.abort();
        state = Idle; lastErr = why;
    }
    uint8_t progressPct() const { return m.size ? (uint8_t)((uint64_t)received * 100 / m.size) : 0; }

private:
    Sink &sink; Hasher &hash; Verifier &ver;
};

}  // namespace Ota
