// PC simulation of two Pocket Reos exchanging messages over a lossy radio, with the receiver
// asleep in the deep-sleep listen cycle.   g++ -std=c++17 -O2 -Isrc tests/sim_messaging.cpp -o /tmp/sim && /tmp/sim
#include <cstdio>
#include <cstdlib>
#include <random>
#include <vector>
#include <algorithm>
#include "msg_engine.h"

static int fails = 0;
#define CHECK(c) do { if (!(c)) { printf("FAIL line %d: %s\n", __LINE__, #c); ++fails; } } while (0)

struct Net;
struct Dev {
    Msg::Inbox inbox;
    Net *net = nullptr; Dev *peer = nullptr;
    uint32_t idSeed = 1;
    bool awake = true;
    // log
    int received = 0, delivered = 0, failed = 0, acksSent = 0, txCount = 0;
    uint32_t deliveredMs = 0;
};
struct Net {
    double loss; std::mt19937 rng; uint32_t now = 0;
    struct Pkt { uint32_t at; bool isAck; uint32_t id; uint8_t type, b; char text[Msg::TEXT_CAP + 1]; Dev *to; };
    std::vector<Pkt> q;
    bool drop() { return std::uniform_real_distribution<double>(0, 1)(rng) < loss; }
};

struct Env {
    Dev &d;
    uint32_t newId() { return d.idSeed++ * 2654435761u | 1; }
    uint32_t clock() { return 0; }
    bool peerOnline(uint32_t) { return d.peer->awake; }
    void txMsg(uint32_t id, uint8_t type, uint8_t b, const char *text) {
        ++d.txCount;
        if (d.net->drop()) return;
        Net::Pkt p{d.net->now + 2, false, id, type, b, {}, d.peer}; strncpy(p.text, text, sizeof p.text - 1); d.net->q.push_back(p);
    }
    void txAck(uint32_t id) {
        ++d.acksSent;
        if (d.net->drop()) return;
        d.net->q.push_back({d.net->now + 2, true, id, 0, 0, {}, d.peer});
    }
    void onSendFailed() { ++d.failed; }
    void onDelivered(uint32_t, uint32_t ms) { ++d.delivered; d.deliveredMs = ms; }
    void onReceived(const Msg::Entry &) { ++d.received; }
};

struct Trial { bool delivered; uint32_t ms; int received; int txCount; };

// Receiver sleeps in cycles: wakes every PERIOD, radio ready after `ready` ms, listens `window` ms.
// If it hears a message it stays awake (the firmware keeps booting normally).
static Trial run(double loss, uint32_t seed, uint32_t period, uint32_t ready, uint32_t window, bool receiverAsleep) {
    Net net; net.loss = loss; net.rng.seed(seed);
    Dev a, b; a.net = b.net = &net; a.peer = &b; b.peer = &a; a.idSeed = seed + 1; b.idSeed = seed + 7;
    Env ea{a}, eb{b};
    Msg::Engine<Env> A(ea, a.inbox), B(eb, b.inbox);
    const uint32_t phase = net.rng() % period;           // where in the sleep cycle the user presses send
    uint32_t stayAwakeFrom = 0xFFFFFFFF;
    if (!receiverAsleep) b.awake = true;
    A.send(Msg::Text, 3, "Thinking of you", 0);
    for (uint32_t t = 0; t < REO_MSG_BURST_MS + 500; ++t) {
        net.now = t;
        A.tick(t);
        // wake schedule: B wakes at (k*period - phase); radio listens [wake+ready, wake+ready+window)
        bool listening = !receiverAsleep || t >= stayAwakeFrom;
        if (receiverAsleep && !listening) {
            const uint32_t cyc = (t + phase) % period;
            listening = cyc >= ready && cyc < ready + window;
        }
        b.awake = listening && (!receiverAsleep || t >= stayAwakeFrom);
        for (size_t i = 0; i < net.q.size();) {
            if (net.q[i].at > t) { ++i; continue; }
            Net::Pkt p = net.q[i]; net.q.erase(net.q.begin() + i);
            if (p.to == &b && !p.isAck) {
                if (!listening) continue;                 // radio off: packet lost
                if (stayAwakeFrom == 0xFFFFFFFF) stayAwakeFrom = t;
                B.onMsg(p.id, p.type, p.b, p.text, 36);
            } else if (p.to == &a && p.isAck) A.onAck(p.id, t);
        }
        if (a.delivered || a.failed) break;
    }
    return {a.delivered > 0, a.deliveredMs, b.received, a.txCount};
}

int main() {
    // 1) both awake, clean channel: delivered immediately, exactly one copy
    Trial t = run(0.0, 1, 3000, 150, 220, false);
    CHECK(t.delivered && t.received == 1 && t.ms < 10);
    // 2) retries never create duplicates even when acks are lost (receiver acks every copy)
    int dup = 0, lost = 0;
    for (uint32_t s = 1; s <= 3000; ++s) { Trial x = run(0.4, s, 3000, 150, 220, false); if (x.received > 1) ++dup; if (x.received == 0) ++lost; }
    CHECK(dup == 0);
    printf("awake receiver, 40%% loss: duplicates=%d, never received=%d of 3000\n", dup, lost);

    // 3) sleeping receiver in each power mode (the sender cannot know the mode: it always keeps trying REO_MSG_BURST_MS)
    for (uint32_t periodS : {3u, 6u, (uint32_t)REO_DEEP_PERIOD_S}) {
        printf("\nreceiver asleep, peek period %u s (Normal 3 / Battery saver 6 / Deep saver 20), listen window %u ms, sender burst %u ms:\n",
               (unsigned)periodS, (unsigned)REO_LISTEN_WINDOW_MS, (unsigned)REO_MSG_BURST_MS);
        printf("  radio loss   delivered   median latency   p95 latency   packets sent\n");
        const double losses[] = {0.0, 0.1, 0.2, 0.3};
        for (double L : losses) {
            const int N = 3000; int ok = 0; std::vector<uint32_t> lat; long tx = 0;
            for (int s = 1; s <= N; ++s) {
                Trial x = run(L, s * 7919u, periodS * 1000, 150, REO_LISTEN_WINDOW_MS, true);
                tx += x.txCount; if (x.delivered) { ++ok; lat.push_back(x.ms); }
            }
            std::sort(lat.begin(), lat.end());
            printf("  %5.0f%%      %6.2f%%      %5u ms        %5u ms       %5.1f\n", L * 100, 100.0 * ok / N,
                   lat.empty() ? 0 : lat[lat.size() / 2], lat.empty() ? 0 : lat[lat.size() * 95 / 100], (double)tx / N);
            if (L <= 0.1) CHECK(100.0 * ok / N >= 99.0);
            if (L == 0.0) CHECK(ok == N);
        }
    }
    // 4) the burst is longer than the longest sleep period plus a listen window, so a clean channel always succeeds
    CHECK(REO_MSG_BURST_MS > REO_DEEP_PERIOD_S * 1000 + REO_LISTEN_WINDOW_MS);
    printf(fails ? "\nMESSAGING SIM FAILED (%d)\n" : "\nmessaging sim: all checks passed\n", fails);
    return fails ? 1 : 0;
}
