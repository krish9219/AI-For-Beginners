// Host unit tests for messages.h:  g++ -std=c++17 -Isrc tests/test_messages.cpp -o /tmp/tm && /tmp/tm
#include <cstdio>
#include <cstring>
#include "messages.h"
using namespace Msg;
static int fails = 0;
#define CHECK(c) do { if (!(c)) { printf("FAIL line %d: %s\n", __LINE__, #c); ++fails; } } while (0)

static Entry mk(uint32_t id, uint8_t dir, const char *t) {
    Entry e; e.id = id; e.dir = dir; e.when = 1000 + id; sanitize(e.text, t, TEXT_CAP); return e;
}

int main() {
    // presets fit the packet and the screen
    for (int i = 0; i < presetCount; ++i) CHECK(strlen(presets[i]) <= 21);
    CHECK(presetCount >= 16);
    CHECK(wheelCount == 43 + 3);
    // sanitize: non-printables become '?', always NUL-terminated, never overflows
    char buf[8]; sanitize(buf, "ab\x01\xffz_long_text", sizeof buf);
    CHECK(strcmp(buf, "ab??z_l") == 0 && buf[7] == 0);
    char big[Msg::MAX_TEXT + 2]; sanitize(big, "0123456789012345678901234567890", TEXT_CAP);
    CHECK(strlen(big) == Msg::MAX_TEXT && big[Msg::MAX_TEXT + 1] == 0);   // 22 chars max

    // ring behaviour: newest first, overwrites oldest after INBOX_N
    Inbox in;
    CHECK(in.newest(0) == nullptr && in.unread() == 0);
    for (uint32_t i = 1; i <= 12; ++i) in.add(mk(i, i % 3 == 0, "hi"));
    CHECK(in.count == INBOX_N);
    CHECK(in.newest(0)->id == 12 && in.newest(7)->id == 5 && in.newest(8) == nullptr);
    // unread counts only received, unread messages
    int expectUnread = 0; for (uint32_t i = 5; i <= 12; ++i) if (i % 3 != 0) ++expectUnread;
    CHECK(in.unread() == expectUnread);
    in.markAllRead(); CHECK(in.unread() == 0);

    // delivery marks the right sent message only
    Inbox o; o.add(mk(100, 1, "a")); o.add(mk(101, 1, "b")); o.add(mk(102, 0, "c"));
    CHECK(o.markDelivered(101) && !o.markDelivered(555) && !o.markDelivered(102));
    CHECK(o.newest(1)->flag == 1 && o.newest(2)->flag == 0);

    // duplicate suppression: remembers the last SEEN_N ids, then forgets the oldest
    Inbox s;
    for (uint32_t i = 1; i <= SEEN_N; ++i) { CHECK(!s.seenId(i)); s.remember(i); }
    for (uint32_t i = 1; i <= SEEN_N; ++i) CHECK(s.seenId(i));
    s.remember(999); CHECK(s.seenId(999) && !s.seenId(1) && s.seenId(2));

    // flash record: CRC catches corruption, bad indexes are rejected
    Inbox p; p.add(mk(7, 0, "hello")); p.remember(7); p.seal();
    CHECK(p.valid());
    Inbox c = p; ((uint8_t *)&c)[40] ^= 0x10; CHECK(!c.valid());
    Inbox b = p; b.head = 99; b.seal(); CHECK(!b.valid());
    Inbox z = p; z.e[0].type = 9; z.seal(); CHECK(!z.valid());
    Inbox zero; zero.seal(); CHECK(zero.valid());
    uint8_t raw[sizeof(Inbox)]; memcpy(raw, &p, sizeof p);
    Inbox q; memcpy(&q, raw, sizeof q); CHECK(q.valid() && strcmp(q.newest(0)->text, "hello") == 0);

    // clock text
    char t[8]; clockText(t, sizeof t, 0); CHECK(strcmp(t, "--:--") == 0);
    clockText(t, sizeof t, 13 * 3600 + 5 * 60 + 59); CHECK(strcmp(t, "13:05") == 0);
    clockText(t, sizeof t, 86400 + 23 * 3600 + 59 * 60); CHECK(strcmp(t, "23:59") == 0);

    printf(fails ? "MESSAGE TESTS FAILED (%d)\n" : "message tests: all passed\n", fails);
    return fails ? 1 : 0;
}
