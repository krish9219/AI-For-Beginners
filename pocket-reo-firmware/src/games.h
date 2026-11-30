#pragma once

#include <Arduino.h>
#include <U8g2lib.h>
#include <esp_system.h>

namespace Games {

enum Type : uint8_t { Bop, Snake, Reaction, Rps, Dice, Tug, Catch, Count };
enum Phase : uint8_t { Offer, Ready, Play, Between, Done };
constexpr const char *names[] = {
    "Bop Battle", "Snake Race", "Reaction Duel", "Rock Paper Scissors",
    "Dice", "Tug-of-War", "Snack Catch"
};
constexpr int GW = 11, GH = 7, Body = 12;

// The lower-MAC unit owns this state. The other unit receives snapshots,
// sends inputs, and never independently declares a winner.
struct View {
    uint32_t at = 0, go = 0, seed = 0;
    uint8_t game = 0, phase = Offer, turn = 0, automatic = 0;
    uint8_t score[2] = {}, winner = 2, throwValue[2] = {};
    int16_t x = 0, y = 0;
    int8_t paddle[2] = {};
    uint8_t length[2] = {}, body[2][Body] = {}, food[2] = {};
};

struct Input {
    uint32_t knockAt = 0, energy = 0;
    uint16_t knock = 0, shake = 0;
    int8_t x = 0, y = 0;
    uint8_t turn = 0;
};

inline bool due(uint32_t now, uint32_t at) {
    return static_cast<int32_t>(now-at) >= 0;
}
inline uint32_t mix(uint32_t n) {
    n ^= n >> 16; n *= 0x7feb352dU; n ^= n >> 15;
    n *= 0x846ca68bU; return n ^ (n >> 16);
}
inline bool wall(int x, int y) {
    return x < 0 || x >= GW || y < 0 || y >= GH ||
           ((x == 3 || x == 7) && (y == 1 || y == 2 || y == 4 || y == 5));
}
inline uint8_t snack(uint32_t seed, int n) {
    uint8_t p = mix(seed + 7919U*n) % (GW*GH);
    while (wall(p%GW,p/GW) || p == 35) p = (p+1) % (GW*GH);
    return p;
}

class Match {
    uint32_t next = 0, start = 0, strike[2] = {}, smash[2] = {};
    uint16_t usedKnock[2] = {}, usedShake[2] = {};
    uint32_t baseline[2] = {};
    uint8_t hidden[2] = {}, round = 0, serve = 0;
    int vx = 0, vy = 0, direction[2] = {};
    bool struck[2] = {}, smashed[2] = {};
    int pace = 5;

    void snakeReset(int p) {
        v.length[p] = 3;
        v.body[p][0] = 35; v.body[p][1] = 34; v.body[p][2] = 33;
        direction[p] = 0;
    }

    bool stepFrom(int cell, int dir, int &out) const {
        const int x = cell%GW+(dir == 0)-(dir == 2);
        const int y = cell/GW+(dir == 1)-(dir == 3);
        if (wall(x,y)) return false;
        out = y*GW+x;
        return true;
    }

    bool occupied(int p, int cell, bool tail) const {
        for (int k = 0; k < v.length[p] - !tail; ++k)
            if (v.body[p][k] == cell) return true;
        return false;
    }

    int botDirection(int p) const {
        int queue[GW*GH], lead[GW*GH];
        for (int &a : lead) a = -1;
        int n = 0, r = 0, head = v.body[p][0];
        lead[head] = 4; queue[n++] = head;
        while (r < n) {
            int cur = queue[r++];
            for (int dir = 0; dir < 4; ++dir) {
                int cell;
                if (!stepFrom(cur,dir,cell) || lead[cell] >= 0 ||
                    occupied(p,cell,cell == v.food[p])) continue;
                lead[cell] = cur == head ? dir : lead[cur];
                if (cell == v.food[p]) return lead[cell];
                queue[n++] = cell;
            }
        }
        return n > 1 ? lead[queue[1]] : direction[p];
    }

    void snakeMove(int p, int dir) {
        if (((direction[p]+2)&3) != dir) direction[p] = dir;
        int cell;
        if (!stepFrom(v.body[p][0],direction[p],cell) ||
            occupied(p,cell,cell == v.food[p])) {
            snakeReset(p);
            return;
        }
        if (cell == v.food[p]) {
            if (v.length[p] < Body) ++v.length[p];
            v.food[p] = snack(v.seed,++v.score[p]);
        }
        for (int k = v.length[p]-1; k > 0; --k) v.body[p][k] = v.body[p][k-1];
        v.body[p][0] = cell;
    }

    void finish(uint8_t winner, uint32_t now) {
        v.winner = winner; v.phase = Done; v.at = now;
    }

    void point(int p, uint8_t limit, uint32_t now) {
        if (p >= 0 && ++v.score[p] >= limit) {
            finish(p,now);
        } else {
            v.phase = Between; v.at = now + 1100;
        }
    }

    void turnSetup(uint32_t at) {
        ++v.turn; v.at = at; next = at; ++round;
        memset(hidden,0,sizeof hidden);
        memset(struck,0,sizeof struck);
        memset(smashed,0,sizeof smashed);
        memset(v.throwValue,0,sizeof v.throwValue);
        switch (v.game) {
            case Bop:
                v.x = 128; v.y = 21; vx = (serve++ & 1) ? pace : -pace;
                vy = (mix(v.seed+round)&1) ? 2 : -2;
                break;
            case Reaction: v.go = at + 550 + mix(v.seed+round)%1850; break;
            case Catch: v.x = 7 + mix(v.seed+round)%113; v.y = 0; break;
            default: break;
        }
    }

public:
    View v;

    void open(Type game, bool automatic, uint8_t relationship) {
        *this = Match();
        v.game = game; v.automatic = automatic; v.seed = esp_random();
        // Rivals get a fast ball and short paddles, Couples a slower ball.
        pace = relationship == 3 ? 8 : (relationship == 2 ? 4 : 6);
        v.paddle[0] = v.paddle[1] = 21;
        if (game == Snake)
            for (int p = 0; p < 2; ++p) { snakeReset(p); v.food[p] = snack(v.seed,0); }
    }

    void arm(uint32_t now) {
        start = now + 3000;
        turnSetup(start);
        v.phase = Ready;
    }

    void tick(uint32_t now, const Input (&in)[2]) {
        if (v.phase == Offer || v.phase == Done) return;
        if (due(now,start+(v.automatic ? REO_AUTO_MS : 90000))) {
            finish(v.score[0] == v.score[1] ? 2 : (v.score[1] > v.score[0]),now);
            return;
        }
        if (v.phase == Between) {
            if (due(now,v.at)) { turnSetup(now+(v.game == Reaction ? 3000 : 400)); v.phase = Ready; }
            return;
        }
        if (v.phase == Ready) {
            if (!due(now,v.at)) return;
            v.phase = Play;
            for (int p = 0; p < 2; ++p) baseline[p] = in[p].energy;
        }

        bool knock[2] = {}, shake[2] = {};
        for (int p = 0; p < 2; ++p) {
            if (in[p].turn != v.turn) continue;
            knock[p] = usedKnock[p] != in[p].knock;
            shake[p] = usedShake[p] != in[p].shake;
            usedKnock[p] = in[p].knock;
            usedShake[p] = in[p].shake;
        }

        if (v.game == Reaction) {
            for (int p = 0; p < 2; ++p) {
                const uint32_t t = in[p].knockAt;
                if (!struck[p] && knock[p] && due(t,v.go) &&
                    !due(t,v.go+2600) && !due(t,now+16) && !due(now,t+350)) {
                    strike[p] = t; struck[p] = true;
                }
            }
            if ((struck[0] && struck[1]) ||
                (struck[0] && due(now,strike[0]+350)) ||
                (struck[1] && due(now,strike[1]+350)) || due(now,v.go+2950)) {
                const int32_t gap = static_cast<int32_t>(strike[0]-strike[1]);
                const int winner = struck[0] && struck[1] ? (abs(gap) <= 20 ? -1 : gap > 0)
                                  : (struck[0] ? 0 : struck[1] ? 1 : -1);
                point(winner,3,now);
            }
            return;
        }

        if (v.game == Rps || v.game == Dice) {
            for (int p = 0; p < 2; ++p) {
                if (!hidden[p] && (shake[p] || (v.automatic && due(now,v.at+650+350*p)))) {
                    if (v.game == Dice) hidden[p] = 1+esp_random()%6;
                    else if (v.automatic || abs(in[p].x) < 25) hidden[p] = 1+esp_random()%3;
                    else hidden[p] = in[p].x < 0 ? 1 : 3;
                }
            }
            if (hidden[0] && hidden[1]) {
                v.throwValue[0] = hidden[0]; v.throwValue[1] = hidden[1];
                int p = -1;
                if (hidden[0] != hidden[1])
                    p = v.game == Dice ? hidden[1] > hidden[0] :
                        (hidden[0]+3-hidden[1])%3 != 1;
                point(p,3,now);
            } else if (due(now,v.at+10000)) {
                point(-1,3,now);
            }
            return;
        }

        if (v.game == Tug) {
            const int a = min(static_cast<uint32_t>(10000),in[0].energy-baseline[0]);
            const int b = min(static_cast<uint32_t>(10000),in[1].energy-baseline[1]);
            v.x = constrain((a-b)/12,-55,55);
            if (due(now,v.at+10000)) {
                if (a != b) v.score[b>a] = 1;
                finish(a == b ? 2 : (b > a),now);
            }
            return;
        }

        for (int p = 0; p < 2; ++p) {
            if (knock[p]) { smash[p] = now; smashed[p] = true; }
        }
        if (!due(now,next)) return;
        if (v.game == Bop) {
            next = now+37;
            const int half = pace == 8 ? 6 : (pace == 4 ? 12 : 9);
            for (int p = 0; p < 2; ++p) {
                int target = v.automatic ? v.y+((mix(now/430+p)&7)-3L) : 21+in[p].y/6;
                target = constrain(target,half,43-half);
                v.paddle[p] += constrain(target-v.paddle[p],-3,3);
            }
            v.y += vy;
            if (v.y <= 0 || v.y >= 43) { vy = -vy; v.y = constrain(v.y,0,43); }
            v.x += vx;
            if (v.x <= 5 || v.x >= 250) {
                const int p = v.x >= 250;
                if (abs(v.y-v.paddle[p]) > half) {
                    point(1-p,5,now);
                } else {
                    const int speed = pace + ((smashed[p] && !due(now,smash[p]+420)) ? 5 : 0);
                    vx = p ? -speed : speed;
                    v.x = p ? 249 : 6;
                    vy = constrain((v.y-v.paddle[p])/2,-5,5);
                    if (!vy) vy = p ? -1 : 1;
                }
            }
        } else if (v.game == Snake) {
            next = now+(v.automatic ? 210 : 255);
            for (int p = 0; p < 2; ++p) {
                int dir = direction[p];
                if (v.automatic) dir = botDirection(p);
                else if (abs(in[p].x) > 24 || abs(in[p].y) > 24)
                    dir = abs(in[p].x) >= abs(in[p].y) ? (in[p].x > 0 ? 0 : 2) :
                          (in[p].y > 0 ? 1 : 3);
                snakeMove(p,dir);
                if (smashed[p] && !due(now,smash[p]+300) && v.score[p] < 10)
                    snakeMove(p,dir);
                smashed[p] = false;
            }
            if (v.score[0] >= 10 || v.score[1] >= 10)
                finish(v.score[0] == v.score[1] ? 2 : (v.score[1] > v.score[0]),now);
        } else if (v.game == Catch) {
            next = now+40;
            for (int p = 0; p < 2; ++p) {
                int target = v.automatic ? v.x+static_cast<int>(mix(v.seed+round+p*71)%37)-18 :
                             64+in[p].x/2;
                target = constrain(target,5,122);
                v.paddle[p] += constrain(target-v.paddle[p],-7,7);
            }
            v.y += 2;
            if (v.y >= 41) {
                for (int p = 0; p < 2; ++p) if (abs(v.x-v.paddle[p]) <= 11) ++v.score[p];
                if (v.score[0] >= 10 || v.score[1] >= 10)
                    finish(v.score[0] == v.score[1] ? 2 : (v.score[1] > v.score[0]),now);
                else { ++round; v.x = 7+mix(v.seed+round)%113; v.y = 0; }
            }
        }
    }
};

inline void draw(U8G2 &d, const View &v, unsigned p, uint32_t hostNow, bool rival) {
    char line[24];
    const char *throws[] = {"-", "Rock", "Paper", "Scissors"};
    d.drawStr(0,9,names[v.game]);
    snprintf(line,sizeof line,"%u:%u%s",v.score[p],v.score[1-p],v.automatic?" A":"");
    d.drawStr(94,9,line);
    if (v.phase == Done) {
        d.drawStr(24,31,v.winner == 2 ? "DRAW" : (v.winner == p ? "I WIN!" : "YOU WIN!"));
        d.drawStr(4,53,rival ? "Knock: REMATCH!" : "Knock: rematch");
        return;
    }
    if (v.phase == Offer) { d.drawStr(2,31,"Waiting for peer"); return; }
    if (v.phase == Ready && !due(hostNow,v.at)) {
        snprintf(line,sizeof line,"%lu",static_cast<unsigned long>((v.at-hostNow+999)/1000));
        d.drawStr(58,33,line); return;
    }
    switch (v.game) {
        case Bop: {
            const int y = 15+v.paddle[p], half = rival ? 6 : 9;
            d.drawHLine(0,14,128); d.drawHLine(0,59,128);
            d.drawVLine(p ? 126 : 1,y-half,2*half+1);
            const int x = v.x - 128*static_cast<int>(p);
            if (x >= 0 && x < 128) d.drawDisc(x,15+v.y,2);
            else d.drawStr(p ? 3 : 114,36,p ? "<" : ">");
            break;
        }
        case Snake:
            for (int y = 0; y < GH; ++y) for (int x = 0; x < GW; ++x)
                if (wall(x,y)) d.drawFrame(24+x*7,13+y*7,7,7);
            for (int k = 0; k < v.length[p] && k < Body; ++k) {
                int a = v.body[p][k];
                d.drawBox(25+a%GW*7,14+a/GW*7,k ? 4 : 6,k ? 4 : 6);
            }
            d.drawDisc(27+v.food[p]%GW*7,16+v.food[p]/GW*7,2);
            break;
        case Reaction:
            d.drawStr(22,37,v.phase == Between ? "Next round" :
                          due(hostNow,v.go) ? "GO! Knock!" : "Wait...");
            break;
        case Rps: case Dice:
            if (v.throwValue[0] && v.throwValue[1]) {
                if (v.game == Dice)
                    snprintf(line,sizeof line,"You %u / Peer %u",v.throwValue[p],v.throwValue[1-p]);
                else
                    snprintf(line,sizeof line,"%s / %s",throws[v.throwValue[p]&3],
                             throws[v.throwValue[1-p]&3]);
                d.drawStr(3,34,line);
            } else {
                d.drawStr(15,30,"Shake to throw");
                if (v.game == Rps) d.drawStr(1,48,"L: Rock R: Scissors");
            }
            break;
        case Tug:
            snprintf(line,sizeof line,"%lu s",static_cast<unsigned long>(
                due(hostNow,v.at+10000) ? 0 : (v.at+10999-hostNow)/1000));
            d.drawStr(49,26,line);
            d.drawHLine(6,38,116); d.drawVLine(64,31,15);
            d.drawBox(61+(p ? v.x : -v.x),34,7,9);
            d.drawStr(24,59,"Shake to pull");
            break;
        case Catch:
            d.drawDisc(v.x,13+v.y,3); d.drawHLine(v.paddle[p]-10,57,21);
            break;
        default: break;
    }
}
}
