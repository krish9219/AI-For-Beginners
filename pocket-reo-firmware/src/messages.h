#pragma once
// Pair messaging data: preset phrases, the write-a-message wheel, and the inbox.
// Pure C++ (no Arduino) so it can be unit-tested on a PC: tests/test_messages.cpp
#include <stdint.h>
#include <string.h>

namespace Msg {

constexpr uint8_t MAX_TEXT = 22;      // characters in one message
constexpr size_t TEXT_CAP = MAX_TEXT + 1;   // buffer size passed to sanitize(): 22 chars + NUL
constexpr uint8_t MAX_COMPOSE = 20;   // characters you can type on the wheel
constexpr uint8_t INBOX_N = 8;        // messages kept (sent + received, newest first)
constexpr uint8_t SEEN_N = 8;         // recent message ids remembered to drop retries

enum Type : uint8_t { Text = 0, Face = 1 };

// Quick messages. Keep each <= 21 characters so it fits two lines on the OLED.
constexpr const char *presets[] = {
    "Hi!", "Miss you", "Love you", "Thinking of you", "Good morning", "Good night",
    "Come play!", "Wanna play?", "On my way", "I'm hungry", "So sleepy", "Ha ha ha",
    "You win!", "Rematch?", "Thank you", "Sorry", "Big hug!", "Be right back",
    "Where are you?", "Yay!", "I'm bored", "Smile!"
};
constexpr int presetCount = sizeof(presets) / sizeof(presets[0]);

// The write-a-message wheel: tilt to move, tap to add, the last three entries are controls.
constexpr char wheel[] = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 .,!?'-";
constexpr int wheelChars = sizeof(wheel) - 1;
constexpr int wheelDel = wheelChars, wheelSend = wheelChars + 1, wheelBack = wheelChars + 2;
constexpr int wheelCount = wheelChars + 3;

// Keep only printable ASCII; stop at the NUL. Always leaves dst NUL-terminated.
inline void sanitize(char *dst, const char *src, size_t cap) {
    size_t n = 0;
    for (; src && src[n] && n + 1 < cap; ++n) {
        const unsigned char c = (unsigned char)src[n];
        dst[n] = (c >= 32 && c < 127) ? (char)c : '?';
    }
    dst[n] = 0;
    // (cap bytes are always written up to and including the NUL)
}

struct Entry {                 // 36 bytes
    uint32_t id = 0;
    uint32_t when = 0;         // unix seconds, 0 = clock was not set
    uint8_t type = Text;
    uint8_t face = 0;
    uint8_t dir = 0;           // 0 received, 1 sent
    uint8_t flag = 0;          // received: read?   sent: delivered?
    char text[MAX_TEXT + 2] = {};
};
static_assert(sizeof(Entry) == 36, "Entry layout");

struct Inbox {
    uint16_t crc = 0;
    uint8_t head = 0;          // slot the NEXT message is written to
    uint8_t count = 0;
    uint8_t seenHead = 0;
    uint8_t pad[3] = {};
    uint32_t seen[SEEN_N] = {};
    Entry e[INBOX_N];

    // k = 0 is the newest message. Returns nullptr past the end.
    const Entry *newest(int k) const {
        if (k < 0 || k >= count) return nullptr;
        return &e[(head + INBOX_N - 1 - k) % INBOX_N];
    }
    Entry *newestMut(int k) { return const_cast<Entry *>(newest(k)); }

    Entry *add(const Entry &x) {
        Entry &slot = e[head];
        slot = x;
        head = (head + 1) % INBOX_N;
        if (count < INBOX_N) ++count;
        return &slot;
    }
    int unread() const {
        int n = 0;
        for (int k = 0; k < count; ++k) { const Entry *p = newest(k); if (p->dir == 0 && !p->flag) ++n; }
        return n;
    }
    bool seenId(uint32_t id) const {
        for (uint32_t s : seen) if (s == id) return true;
        return false;
    }
    void remember(uint32_t id) { seen[seenHead] = id; seenHead = (seenHead + 1) % SEEN_N; }
    // A sent message was acknowledged by the peer.
    bool markDelivered(uint32_t id) {
        for (int k = 0; k < count; ++k) { Entry *p = newestMut(k); if (p->dir == 1 && p->id == id) { p->flag = 1; return true; } }
        return false;
    }
    void markAllRead() { for (int k = 0; k < count; ++k) { Entry *p = newestMut(k); if (p->dir == 0) p->flag = 1; } }

    static uint16_t crcOf(const uint8_t *p, size_t n) {
        uint16_t c = 0xFFFF;
        while (n--) { c ^= (uint16_t)(*p++) << 8; for (int k = 0; k < 8; ++k) c = (c & 0x8000) ? (c << 1) ^ 0x1021 : (c << 1); }
        return c;
    }
    void seal() { crc = 0; crc = crcOf((const uint8_t *)this, sizeof *this); }
    // Validate a record read back from flash. Returns false if it must be discarded.
    bool valid() const {
        Inbox t = *this; t.crc = 0;
        if (crcOf((const uint8_t *)&t, sizeof t) != crc) return false;
        if (head >= INBOX_N || count > INBOX_N || seenHead >= SEEN_N) return false;
        for (const Entry &x : e) if (x.text[MAX_TEXT + 1] != 0 || x.type > Face || x.dir > 1) return false;
        return true;
    }
};

// "HH:MM" from unix seconds, or "--:--" when the clock was never set.
inline void clockText(char *out, size_t n, uint32_t when) {
    if (!when || n < 6) { strncpy(out, "--:--", n); if (n) out[n - 1] = 0; return; }
    const uint32_t s = when % 86400;
    out[0] = '0' + (s / 3600) / 10; out[1] = '0' + (s / 3600) % 10; out[2] = ':';
    out[3] = '0' + ((s / 60) % 60) / 10; out[4] = '0' + ((s / 60) % 60) % 10; out[5] = 0;
}

}  // namespace Msg
