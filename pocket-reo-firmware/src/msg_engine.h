#pragma once
// Message send / receive / ack logic with no radio or Arduino dependencies, so the same code
// is used by the firmware and by the PC simulation (tests/sim_messaging.cpp).
//
// Env supplies:  uint32_t newId();  uint32_t clock();  bool peerOnline(uint32_t now);
//   void txMsg(uint32_t id,uint8_t type,uint8_t b,const char *text);  void txAck(uint32_t id);
//   void onSendFailed();  void onDelivered(uint32_t id,uint32_t ms);  void onReceived(const Msg::Entry &e);
#include <stdint.h>
#include <string.h>
#include "messages.h"
#include "config.h"

namespace Msg {

template <class Env>
struct Engine {
    Env &env;
    Inbox &inbox;
    struct Out {
        bool active = false;
        uint32_t id = 0, until = 0, nextAt = 0, startedAt = 0;
        uint8_t type = 0, b = 0;
        char text[TEXT_CAP + 1] = {};
    } out;

    Engine(Env &e, Inbox &i) : env(e), inbox(i) {}

    enum Result { Sent, Busy };

    Result send(uint8_t type, uint8_t b, const char *text, uint32_t now) {
        if (out.active) return Busy;
        out = Out();
        out.active = true; out.id = env.newId(); out.type = type; out.b = b;
        out.startedAt = now; out.until = now + REO_MSG_BURST_MS; out.nextAt = now;
        sanitize(out.text, text, TEXT_CAP);
        Entry e; e.id = out.id; e.when = env.clock(); e.type = type; e.face = b; e.dir = 1; e.flag = 0;
        sanitize(e.text, out.text, TEXT_CAP);
        inbox.add(e); inbox.remember(out.id);
        return Sent;
    }

    void cancel() { out.active = false; }

    // Call every loop pass. Repeats the packet until it is acknowledged or the burst ends.
    void tick(uint32_t now) {
        if (!out.active) return;
        if (static_cast<int32_t>(now - out.until) >= 0) { out.active = false; env.onSendFailed(); return; }
        if (static_cast<int32_t>(now - out.nextAt) < 0) return;
        out.nextAt = now + (env.peerOnline(now) ? 250 : 70);
        env.txMsg(out.id, out.type, out.b, out.text);
    }

    void onAck(uint32_t id, uint32_t now) {
        if (!out.active || id != out.id) return;
        out.active = false;
        inbox.markDelivered(id);
        env.onDelivered(id, now - out.startedAt);
    }

    // Returns true if this was a NEW message (false for a retry we already hold).
    bool onMsg(uint32_t id, uint8_t type, uint8_t b, const char *text, uint32_t faceCount) {
        if (!id || type > Face) return false;
        env.txAck(id);                       // always ack: the sender may have missed our last ack
        if (inbox.seenId(id)) return false;
        inbox.remember(id);
        Entry e; e.id = id; e.when = env.clock(); e.type = type; e.dir = 0; e.flag = 0;
        e.face = (type == Face && b < faceCount) ? b : 0;
        sanitize(e.text, text, TEXT_CAP);
        inbox.add(e);
        env.onReceived(*inbox.newest(0));
        return true;
    }
};

}  // namespace Msg
