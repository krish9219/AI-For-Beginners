#include <Arduino.h>
#include <Wire.h>
#include <WiFi.h>
#include <Preferences.h>
#include <NimBLEDevice.h>
#include <U8g2lib.h>
#include <esp_now.h>
#include <esp_wifi.h>
#include <esp_system.h>
#include <esp_timer.h>
#include <esp_task_wdt.h>
#include <esp_sleep.h>
#include <esp_ota_ops.h>
#include <Update.h>
#include <driver/gpio.h>
#include <sys/time.h>
#include <freertos/FreeRTOS.h>
#include <freertos/queue.h>
#include <time.h>
#include <cmath>
#include <cstring>

#include "config.h"
#include "battery.h"
#include "faces.h"
#include "games.h"
#include "messages.h"
#include "ui_msg.h"
#include "msg_engine.h"
#include "charge_logic.h"
#include "ui_power.h"
#include "ota_core.h"
#include "ota_crypto.h"
#include "ota_pubkey.h"
#include "power_modes.h"
#include "ui_about.h"
#include "find_core.h"
constexpr int ABOUT_PAGES = UiAbout::PAGES;

// Keep a freshly installed image on probation until it has run healthily for 8 s (see otaTick).
extern "C" bool verifyRollbackLater() { return true; }

namespace {
using Games::due;

constexpr uint32_t VERSION = 0x52454F30;   // "REO" + 0x30 = firmware 3.0 (pairing + flash signature)
constexpr uint32_t CLOCK_MIN = 946684800UL;    // 2000-01-01
constexpr uint32_t CLOCK_MAX = 4102444799UL;   // End of 2099
constexpr uint8_t broadcast[6] = {255,255,255,255,255,255};
constexpr const char *relations[] = {"Friends","Siblings","Couple","Rivals"};
constexpr const char *rootMenu[] = {"Faces","Games","Messages","Clock","Battery","Settings"};
constexpr const char *settingsMenu[] = {
    "Gender","Vibration","Sound","Brightness","Motion wake","Power mode","Auto saver","Msg alerts",
    "App Pair","About","Pair day","Unpair","Back"
};
enum SettingsItem : uint8_t { SGender, SVibration, SSound, SBrightness, SMotion, SPower, SAutoSaver, SMsgAlert,
                              SAppPair, SAbout, SPairDay, SUnpair, SBack, SCount };
static_assert(SCount == sizeof settingsMenu / sizeof settingsMenu[0], "settings items and labels differ");
constexpr const char *gameMenuItems[] = {
    Games::names[0], Games::names[1], Games::names[2], Games::names[3],
    Games::names[4], Games::names[5], Games::names[6], "Back"
};
constexpr uint8_t brightness[] = {12,35,75,145,255};

// Flash record. Explicit layout (no hidden padding) and a CRC16 so a
// corrupted or half-written record is rejected instead of half-trusted.
struct Config {
    uint32_t version = VERSION;
    uint32_t clockHint = 0, pairingDate = 0;
    uint32_t link = 0, relRevision = 0;
    uint32_t wins = 0, losses = 0;
    uint32_t lastResult = 0, pendingResult = 0;
    uint8_t peer[6] = {};
    uint16_t grudge = 0;
    uint8_t face = 0, girl = 0, relation = 0, vibration = 1, light = 2;
    uint8_t relWriter = 0, relPending = 0, pendingWinner = 2;
    uint8_t sound = 1;
    uint8_t motionWakeOff = 0;   // 0 = wake the screen on a deliberate pick-up
    uint8_t powerMode = 0;       // PowerModes::Mode: 0 Normal, 1 Battery saver, 2 Deep saver, 3 Always on (developer)
    uint8_t msgQuiet = 0;        // 1 = incoming messages arrive silently
    uint16_t crc = 0;
    uint8_t devMode = 0;         // 1 = developer mode (set from the phone app): accepts developer-signed updates
    uint8_t autoSaverOff = 0;    // 1 = never switch to a saver mode automatically at low battery
};
static_assert(sizeof(Config) == 60, "Config layout changed: bump VERSION");
Config cfg;
Msg::Inbox inbox;   // sent + received messages (persisted in flash)
ChargeLogic::Tracker chargeTracker;   // USB / charging state (updated from the battery readings)

#ifdef REO_HARD_SWITCH
inline bool switchOn() { return true; }      // v3.0 wiring: the switch cuts power, nothing to read
inline bool usbPresent() { return false; }
inline bool stableLevel(int) { return false; }
#else
inline bool switchOn() { return digitalRead(REO_SWITCH_PIN) == HIGH; }
inline bool usbPresent() { return digitalRead(REO_VBUS_PIN) == HIGH; }
// Two reads 5 ms apart that must agree (contact bounce, a plug being inserted).
bool stableLevel(int pin) {
    bool a = digitalRead(pin) == HIGH;
    for (int i = 0; i < 3; ++i) { delay(5); const bool b = digitalRead(pin) == HIGH; if (b == a) return a; a = b; }
    return a;
}
#endif
Preferences prefs;
bool flashOK = false, dirty = false;
uint32_t dirtyAt = 0;

enum Screen : uint8_t {
    Home, Menu, FaceMenu, GameMenu, ClockPage, ClockEdit, Battery,
    Settings, Gender, MotorSetting, SoundSetting, LightSetting, AppPair, PairDay,
    ConfirmUnpair, PairScan, PairPicker, Invite, Game,
    MotionSetting, PowerSetting, MsgAlertSetting,
    MsgMenu, MsgPick, MsgCompose, MsgFace, MsgInbox, MsgView, MsgSending, Updating,
    AutoSaverSetting, About
};
Screen screen = Home;
int cursor = 0, clockField = 0;
struct tm editClock = {};
bool panelOK = false, awake = true;
uint32_t litAt = 0, drawAt = 0, lastInteract = 0;
uint32_t aliveAt = 0, panelRetryAt = 0, splashUntil = 0;
uint32_t noticeUntil = 0;
const char *notice = nullptr;
uint8_t mood = 0;
uint32_t moodUntil = 0;

U8G2_SSD1306_128X64_NONAME_F_HW_I2C oled(
    U8G2_R0,U8X8_PIN_NONE,REO_SCL_PIN,REO_SDA_PIN);
bool motorOn = false;

// ---- power mode in force (the user's choice, deepened automatically at low battery) --------------------------------
PowerModes::Auto autoSaver;
RTC_DATA_ATTR uint8_t rtcAutoLevel = 0;      // survives deep sleep, so the right peek period is used while napping
PowerModes::Mode curMode() {
    PowerModes::Mode u = static_cast<PowerModes::Mode>(cfg.powerMode);
    if (u == PowerModes::AlwaysOn && !cfg.devMode) u = PowerModes::Normal;   // "Always on" is a developer option
    return PowerModes::effective(u,autoSaver.level,!cfg.autoSaverOff);
}
const PowerModes::Params &mp() { return PowerModes::params(curMode()); }
void applyContrast() {
    if (panelOK) oled.setContrast(brightness[PowerModes::brightnessIndex(cfg.light,curMode())]);
}

bool touchPrev = false;
uint32_t touchEdgeAt = 0;        // time of the last accepted tap
uint32_t touchHighSamples = 0;   // HIGH samples seen since boot (diagnostic)
// v2.2: Menu hold — time GPIO 4 went HIGH on this press, and whether
// the hold already opened the Menu (so it fires once per press).
uint32_t touchHighSince = 0;
bool holdFired = false;
bool tapAccepted = false, tapWasAwake = true;
constexpr uint32_t REO_MENU_HOLD_MS = 2000;
uint8_t pulses = 0;
uint32_t motorAt = 0;

// The system clock is backed by the RTC timer, so it keeps running through deep sleep.
// It resets to 1970 on a real power loss (slide switch off, flat battery): "time needs setting".
uint32_t nowClock() {
    const time_t t = time(nullptr);
    return (t >= static_cast<time_t>(CLOCK_MIN) && static_cast<uint64_t>(t) <= CLOCK_MAX) ? static_cast<uint32_t>(t) : 0;
}


void dbg(const char *msg) { Serial.println(msg); }

void changed() {
    if (!dirty) dirtyAt = millis();
    dirty = true;
}

uint16_t crc16(const uint8_t *p, size_t n) {
    uint16_t c = 0xFFFF;
    while (n--) { c ^= (uint16_t)(*p++) << 8; for (int k = 0; k < 8; ++k) c = (c & 0x8000) ? (c << 1) ^ 0x1021 : (c << 1); }
    return c;
}

void saveConfig() {
    if (!dirty || !flashOK) return;
    cfg.crc = 0; cfg.crc = crc16(reinterpret_cast<const uint8_t *>(&cfg), sizeof cfg);
    if (prefs.putBytes("config",&cfg,sizeof cfg) == sizeof cfg) dirty = false;
    else { Serial.println("Reo: config save failed"); dirtyAt = millis(); }
}

void setClock(uint32_t t) {
    cfg.clockHint = t;
    const timeval tv = {static_cast<time_t>(t),0};
    settimeofday(&tv,nullptr);
    changed();
}

constexpr uint8_t REO_SOUND_CHANNEL = 0;  // LEDC channel; nothing else uses LEDC
constexpr uint8_t REO_SOUND_DUTY = 64;    // 64/255 = ~25% on: quiet-ish
constexpr uint8_t REO_SOUND_DUTY_SOFT = 48;  // softer still, for a pat
struct SoundNote { uint16_t freq; uint16_t durMs; uint8_t duty; };
constexpr uint8_t SOUND_QUEUE_LEN = 10;
SoundNote soundQueue[SOUND_QUEUE_LEN];
uint8_t soundHead = 0, soundTail = 0, soundCount = 0;
uint32_t soundNoteUntil = 0;
bool soundPlaying = false;

uint32_t ringUntil = 0;           // Find my Reo: ringing until this time (0 = not ringing). A ring sounds even when muted.
bool soundOn() { return cfg.sound != 0 || ringUntil != 0; }

void soundSilence() {
    ledcWriteTone(REO_SOUND_CHANNEL,0);
    ledcWrite(REO_SOUND_CHANNEL,0);
    soundPlaying = false;
}

void soundEnqueue(uint16_t freq, uint16_t durMs, uint8_t duty) {
    if (!soundOn() || soundCount >= SOUND_QUEUE_LEN) return;
    soundQueue[soundTail] = {freq,durMs,duty};
    soundTail = (soundTail+1)%SOUND_QUEUE_LEN;
    ++soundCount;
}

void soundGap(uint16_t ms) { soundEnqueue(0,ms,0); }  // silent gap note

void soundTick(uint32_t now) {
    if (!soundOn()) {  // muted: stop at once and drop any queued tune
        if (soundPlaying || soundCount) { soundSilence(); soundCount = 0; soundHead = soundTail = 0; }
        return;
    }
    if (soundPlaying && !due(now,soundNoteUntil)) return;
    if (soundPlaying) {  // this note finished: silence briefly, move on
        soundSilence();
        soundHead = (soundHead+1)%SOUND_QUEUE_LEN;
        --soundCount;
    }
    if (!soundCount) return;
    const SoundNote &n = soundQueue[soundHead];
    if (n.freq) {
        ledcWriteTone(REO_SOUND_CHANNEL,n.freq);
        ledcWrite(REO_SOUND_CHANNEL,n.duty);
    }
    soundPlaying = true;
    soundNoteUntil = now+n.durMs;
}

void soundTap()  { if (!soundOn() || !mp().feedback) return; Serial.println("Reo: sound tap 1200Hz 60ms"); soundEnqueue(1200,60,REO_SOUND_DUTY); }
void soundWake() { if (!soundOn() || !mp().feedback) return; Serial.println("Reo: sound wake 880->1320Hz"); soundEnqueue(880,90,REO_SOUND_DUTY); soundEnqueue(1320,120,REO_SOUND_DUTY); }
void soundLowBattery() {
    if (!soundOn()) return;
    Serial.println("Reo: sound low battery 3x beep");
    for (uint8_t i = 0; i < 3; ++i) { soundEnqueue(660,80,REO_SOUND_DUTY); if (i < 2) soundGap(80); }
}
void soundPair() {
    if (!soundOn()) return;
    Serial.println("Reo: sound pair connected tune");
    soundEnqueue(880,100,REO_SOUND_DUTY); soundEnqueue(1108,100,REO_SOUND_DUTY);
    soundEnqueue(1319,100,REO_SOUND_DUTY); soundEnqueue(1760,140,REO_SOUND_DUTY);
}
void soundWin() {
    if (!soundOn()) return;
    Serial.println("Reo: sound game win tune");
    soundEnqueue(523,110,REO_SOUND_DUTY); soundEnqueue(659,110,REO_SOUND_DUTY);
    soundEnqueue(784,110,REO_SOUND_DUTY); soundEnqueue(1047,180,REO_SOUND_DUTY);
}
void soundLose() {
    if (!soundOn()) return;
    Serial.println("Reo: sound game lose 392->262Hz");
    soundEnqueue(392,140,REO_SOUND_DUTY); soundEnqueue(262,220,REO_SOUND_DUTY);
}
void soundMessage() {
    if (!soundOn()) return;
    Serial.println("Reo: sound message chime");
    soundEnqueue(784,90,REO_SOUND_DUTY); soundEnqueue(988,90,REO_SOUND_DUTY); soundEnqueue(1319,160,REO_SOUND_DUTY);
}
void soundSent() {
    if (!soundOn()) return;
    soundEnqueue(1047,60,REO_SOUND_DUTY_SOFT); soundEnqueue(1319,90,REO_SOUND_DUTY_SOFT);
}
void soundPat()   { if (!soundOn() || !mp().feedback) return; Serial.println("Reo: sound pat soft chirp"); soundEnqueue(1000,50,REO_SOUND_DUTY_SOFT); }
void soundSmack() { if (!soundOn() || !mp().feedback) return; Serial.println("Reo: sound smack low buzz"); soundEnqueue(180,150,REO_SOUND_DUTY); }

void feedbackForce(uint8_t times) {   // message alerts and the like: always, even in Deep saver
    if (!cfg.vibration) return;
    Serial.println("Reo: motor buzz");
    pulses = times;
    motorAt = millis();
}

void feedback(uint8_t times) {        // taps, menu moves: silent in Deep saver
    if (!mp().feedback) return;
    soundTap();
    if (!cfg.vibration) return;
    Serial.println("Reo: motor buzz");
    pulses = times;
    motorAt = millis();
}

void motorTick(uint32_t now) {
    if (cfg.vibration && !due(now,motorAt)) return;
    if (motorOn) {
        digitalWrite(REO_MOTOR_PIN,LOW);
        motorOn = false; motorAt = now+105;
    } else if (pulses && cfg.vibration) {
        --pulses; motorOn = true;
        digitalWrite(REO_MOTOR_PIN,HIGH); motorAt = now+105;
    } else if (!cfg.vibration) {
        pulses = 0;
    }
}

// Forward declarations: touchTick() (below) calls these, but their
// definitions come later in this file. Without these lines the
// compiler would say "wake/knock was not declared in this scope".
void wake(uint32_t now);
void knock(uint32_t now);
void page(Screen next, uint32_t now, int selection = 0);
void retreat(uint32_t now);



bool handleTap(uint32_t now) {
    if (touchEdgeAt && now - touchEdgeAt < 250) return false;
    touchEdgeAt = now;
    lastInteract = now;
    tapWasAwake = awake;
    Serial.println("Reo: wake by touch");
    wake(now);
    // v2.3: diagnostic — which screen this tap landed on, so a Menu tap
    // that does nothing can be told apart from a tap that never arrived.
    Serial.printf("Reo: tap screen=%d\n", (int)screen);
    soundWake();
    if (screen == Home) feedback(1);
    return true;
}

inline void doHold(uint32_t now) {
    holdFired = true;
    lastInteract = now;
    if (screen == Home) {
        Serial.println("Reo: menu open by hold");
        feedback(2);  // double buzz (+ chirp) so the open is felt, not just seen
        page(Menu,now,0);
    } else {
        Serial.printf("Reo: back by hold from %d\n", (int)screen);
        feedback(1);  // single buzz (+ chirp) so the back is felt, not just seen
        retreat(now);
    }
}

void stopRing(uint32_t now);   // Find my Reo (defined with the BLE code)
void touchTick(uint32_t now) {
    const bool level = digitalRead(REO_TOUCH_PIN) == HIGH;
    if (level) ++touchHighSamples;
    if (level != touchPrev) {
        // Level-change log: this line alone proves whether a press
        // ever reaches GPIO 4 at all, even if wake() then failed.
        Serial.printf("Reo: touch level %d->%d\n", touchPrev ? 1 : 0, level ? 1 : 0);
        touchPrev = level;
        if (level && ringUntil) {                        // a touch while ringing means "found it": stop, nothing else
            stopRing(now);
            touchHighSince = 0; holdFired = false; tapAccepted = false;
            return;
        }
        if (level) {
            touchHighSince = now; holdFired = false;
            tapAccepted = handleTap(now); return;
        }
        if (tapAccepted && !holdFired && touchHighSince &&
            now - touchHighSince >= REO_MENU_HOLD_MS)
            doHold(now);
        else if (tapAccepted && !holdFired && touchHighSince &&
            now - touchHighSince < REO_MENU_HOLD_MS && screen != Home)
            knock(now);  // short press (< 2 s) selects now
        else if (tapAccepted && !holdFired && touchHighSince && tapWasAwake && screen == Home &&
                 now - touchHighSince < REO_MENU_HOLD_MS && inbox.unread() > 0) {
            Serial.println("Reo: tap on Home with unread message -> inbox");
            page(MsgInbox,now,0);
        }
        touchHighSince = 0; holdFired = false; tapAccepted = false;
        return;
    }
    // Level-triggered wake: if the pin is HIGH right now and the face
    // is asleep, wake it — covers a press whose rising edge was missed.
    // Measure the press from this first observed HIGH tick, so the
    // hold clock and the short-press check still work for it.
    if (level && !awake) {
        if (!touchHighSince) touchHighSince = now;
        tapAccepted = handleTap(now);
    }
    if (level && !holdFired && touchHighSince && awake &&
        now - touchHighSince >= REO_MENU_HOLD_MS)
        doHold(now);
}

void wake(uint32_t now) {
    Faces::noteWake(now);
    litAt = now;
    drawAt = now;
    if (!awake) {
        awake = true;
        if (panelOK) oled.setPowerSave(0);
    }
}

void show(const char *text, uint32_t now, uint32_t duration = 1700) {
    Serial.printf("Reo: notice: %s\n", text);
    notice = text; noticeUntil = now+duration; wake(now);
}

void express(uint8_t face, uint32_t now) {
    mood = face; moodUntil = now+2600; wake(now);
}

void page(Screen next, uint32_t now, int selection) {
    screen = next; cursor = selection; wake(now);
    if (next == SoundSetting)
        Serial.printf("Reo: sound screen, cursor=%d\n", selection);
}

// Radio callbacks only copy bounded records. No drawing, flash or game logic.
enum Kind : uint8_t {
    Discover = 1, PairVote, PairCommit, PairAck, Heart, Unpair,
    Ask, OfferGame, AcceptGame, State, Control, CancelGame, Result, ResultAck,
    MsgData, MsgAck
};

struct Packet {
    uint32_t signature = VERSION;
    uint32_t link = 0, id = 0, t = 0, echo = 0, echoRx = 0;
    uint32_t revision = 0, date = 0;
    uint8_t kind = 0, a = 0, b = 0, flags = 0;
    Games::View view;
    Games::Input input;
    char text[Msg::MAX_TEXT + 2] = {};   // message text (kind Msg), NUL-terminated
};
static_assert(sizeof(Packet) <= 250,"ESP-NOW v1 frame is too large");

struct Reception { uint8_t mac[6]; uint32_t at; Packet p; };
struct Signal { uint8_t mac[6]; int8_t rssi; };
QueueHandle_t radioQueue = nullptr, signalQueue = nullptr;
uint8_t myMac[6] = {};
bool radioOK = false;

void receiveRadio(const uint8_t *mac, const uint8_t *data, int len) {
    if (len != static_cast<int>(sizeof(Packet)) || !radioQueue) return;
    Reception r;
    memcpy(r.mac,mac,6); memcpy(&r.p,data,sizeof r.p); r.at = millis();
    if (r.p.signature == VERSION) xQueueSend(radioQueue,&r,0);
}

void receiveSignal(void *buf, wifi_promiscuous_pkt_type_t type) {
    if (!signalQueue || type != WIFI_PKT_MGMT) return;
    const auto *r = static_cast<const wifi_promiscuous_pkt_t *>(buf);
    if (r->rx_ctrl.sig_len < 42) return;
    const uint8_t *p = r->payload;
    // Management action, Espressif vendor OUI, ESP-NOW vendor element.
    if ((p[0]&0xfc) != 0xd0 || p[24] != 127 || p[25] != 0x18 ||
        p[26] != 0xfe || p[27] != 0x34 || p[32] != 221 ||
        p[34] != 0x18 || p[35] != 0xfe || p[36] != 0x34 || p[37] != 4) return;
    Signal s;
    memcpy(s.mac,p+10,6); s.rssi = r->rx_ctrl.rssi;
    xQueueSend(signalQueue,&s,0);
}

bool same(const uint8_t *a, const uint8_t *b) { return memcmp(a,b,6) == 0; }
bool paired() { return cfg.link != 0; }
bool host() { return memcmp(myMac,cfg.peer,6) < 0; }
unsigned player() { return host() ? 0 : 1; }

bool addPeer(const uint8_t *mac) {
    if (esp_now_is_peer_exist(mac)) return true;
    esp_now_peer_info_t info = {};
    memcpy(info.peer_addr,mac,6);
    info.channel = REO_CHANNEL; info.ifidx = WIFI_IF_STA;
    return esp_now_add_peer(&info) == ESP_OK;
}

void sendTo(const uint8_t *mac, Packet &p) {
    if (radioOK && addPeer(mac))
        esp_now_send(mac,reinterpret_cast<const uint8_t *>(&p),sizeof p);
}

Packet message(Kind kind, uint32_t id = 0) {
    Packet p;
    p.kind = kind; p.link = cfg.link; p.id = id; p.t = millis();
    return p;
}

void sendPeer(Packet &p) {
    if (paired()) sendTo(cfg.peer,p);
}

uint32_t nonzeroRandom() {
    const uint32_t r = esp_random();
    return r ? r : 1;
}

uint32_t lastPeer = 0, peerBeat = 0, beatRx = 0, heartbeatAt = 0;
uint32_t offsetAt = 0, signalAt = 0;
int32_t remoteOffset = 0;
int bestRtt = 1000, peerRssi = -127;
bool peerStill = false, peerClose = false, haveOffset = false, havePeer = false;

bool online(uint32_t now) { return havePeer && now-lastPeer < 2700; }
bool aligned(uint32_t now) { return haveOffset && now-offsetAt < 2500; }
bool nearby(uint32_t now) {
    return signalAt && now-signalAt < 2200 && peerRssi >= -66;
}
uint32_t hostTime(uint32_t t) { return host() ? t : t+remoteOffset; }

uint8_t candidate[6] = {}, retired[6] = {};
uint32_t wave = 0, waveUntil = 0, candidateWave = 0, pairKey = 0;
uint32_t pairUntil = 0, pairSendAt = 0, remoteDate = 0, commitDate = 0;
uint32_t retiredLink = 0, retireUntil = 0, retireSendAt = 0;
int localVote = -1, peerVote = -1, commitVote = -1;
bool candidateLower = false;

void resetPairing() {
    if (candidateWave && radioOK && (!paired() || !same(cfg.peer,candidate)))
        esp_now_del_peer(candidate);
    wave = candidateWave = pairKey = 0;
    localVote = peerVote = commitVote = -1;
    remoteDate = commitDate = 0;
}

void startWave(uint32_t now) {
    if (paired() || !radioOK || wave || screen != Home) return;
    wave = nonzeroRandom(); waveUntil = now+4600; pairSendAt = now;
    page(PairScan,now);
}

void keepPair(int relationship, uint32_t date, uint32_t now) {
    cfg.link = pairKey;
    memcpy(cfg.peer,candidate,6);
    cfg.relation = relationship; cfg.pairingDate = date;
    cfg.relRevision = 1; cfg.relWriter = 0; cfg.relPending = 0;
    cfg.lastResult = cfg.pendingResult = 0;
    havePeer = haveOffset = false; signalAt = 0; bestRtt = 1000; peerRssi = -127;
    changed(); saveConfig();
    page(Home,now);
    express(relationship == 2 ? 3 : relationship == 1 ? 23 :
            relationship == 3 ? 29 : 27,now);
    show("Paired!",now); feedback(2); soundPair();
}

void pairingRx(const Reception &r, uint32_t now) {
    const Packet &p = r.p;
    if (same(r.mac,myMac)) return;
    if (p.kind == PairCommit && paired() && same(r.mac,cfg.peer) &&
        p.link == cfg.link && p.a < 4) {
        Packet ack = message(PairAck); sendPeer(ack); return;
    }
    if (!wave || paired()) return;
    if (p.kind == Discover && p.id && !due(now,waveUntil)) {
        if (!candidateWave) {
            memcpy(candidate,r.mac,6); candidateWave = p.id;
            candidateLower = memcmp(candidate,myMac,6) < 0;
            const uint32_t a = candidateLower ? candidateWave : wave;
            const uint32_t b = candidateLower ? wave : candidateWave;
            pairKey = Games::mix(a ^ Games::mix(b));
            if (!pairKey) pairKey = 1;
            pairUntil = now+35000;
            page(PairPicker,now); feedback(2);
        }
        return;
    }
    if (!candidateWave || !same(candidate,r.mac) || p.link != pairKey ||
        p.id != candidateWave || due(now,pairUntil)) return;
    if (p.kind == PairVote && p.a < 4) {
        peerVote = p.a;
        remoteDate = p.date >= CLOCK_MIN && p.date <= CLOCK_MAX ? p.date : 0;
    } else if (p.kind == PairVote && p.a == 255) {
        peerVote = -1;
    } else if (p.kind == PairCommit && candidateLower && p.a < 4 && p.a == localVote) {
        keepPair(p.a,p.date >= CLOCK_MIN && p.date <= CLOCK_MAX ? p.date : 0,now);
        Packet ack = message(PairAck,wave); sendPeer(ack);
        resetPairing();
    } else if (p.kind == PairAck && !candidateLower && commitVote >= 0) {
        keepPair(commitVote,commitDate,now); resetPairing();
    }
}

void pairingTick(uint32_t now) {
    if (!wave) return;
    if (due(now,candidateWave ? pairUntil : waveUntil)) {
        resetPairing(); page(Home,now); show("No pairing agreement",now); return;
    }
    if (!due(now,pairSendAt)) return;
    pairSendAt = now+150;
    if (!due(now,waveUntil)) {
        Packet p = message(Discover,wave); p.link = 0; sendTo(broadcast,p);
    }
    if (!candidateWave) return;
    if (!candidateLower && localVote >= 0 && localVote == peerVote && commitVote < 0) {
        commitVote = localVote;
        commitDate = nowClock() ? nowClock() : remoteDate;
    }
    Packet p = message(commitVote < 0 ? PairVote : PairCommit,wave);
    p.link = pairKey; p.a = commitVote < 0 ? localVote : commitVote;
    p.date = commitVote < 0 ? nowClock() : commitDate;
    sendTo(candidate,p);
}


// ---------------------------------------------------------------- pair messaging
// Send: the packet is repeated every 70 ms (250 ms if the peer is known awake) until the
// peer acknowledges it or 4.6 s pass - longer than one deep-sleep listen period, so a peer
// that is napping still wakes up, hears it and acks. Receive: always ack (the sender may have
// missed the last ack), keep each message once (dedupe by id), save to the inbox.
bool inboxDirty = false;
uint32_t inboxDirtyAt = 0, msgViewUntil = 0;
int msgViewIndex = 0;
char composeBuf[Msg::MAX_COMPOSE + 1] = {};
uint8_t composeLen = 0;
void inboxChanged() { if (!inboxDirty) inboxDirtyAt = millis(); inboxDirty = true; }

void saveInbox(bool force = false) {
    if (!inboxDirty || !flashOK) return;
    if (!force && millis() - inboxDirtyAt < 3000) return;
    inbox.seal();
    if (prefs.putBytes("inbox",&inbox,sizeof inbox) == sizeof inbox) inboxDirty = false;
    else { Serial.println("Reo: inbox save failed"); inboxDirtyAt = millis(); }
}

void loadInbox() {
    if (!flashOK || !prefs.isKey("inbox") || prefs.getBytesLength("inbox") != sizeof(Msg::Inbox)) return;
    Msg::Inbox t;
    if (prefs.getBytes("inbox",&t,sizeof t) == sizeof t && t.valid()) inbox = t;
    else Serial.println("Reo: inbox record invalid; starting empty");
}

void notifyReceived(const Msg::Entry &e, uint32_t now);

// Connects the (PC-tested) message engine to the real radio and screens.
struct RadioEnv {
    uint32_t now = 0;
    uint32_t newId() { return nonzeroRandom(); }
    uint32_t clock() { return nowClock(); }
    bool peerOnline(uint32_t t) { return online(t); }
    void txMsg(uint32_t id, uint8_t type, uint8_t b, const char *text) {
        Packet p = message(MsgData,id);
        p.a = type; p.b = b;
        Msg::sanitize(p.text,text,Msg::TEXT_CAP);
        sendPeer(p);
    }
    void txAck(uint32_t id) { Packet ack = message(MsgAck,id); sendPeer(ack); }
    void onSendFailed() {
        Serial.println("Reo: msg not delivered (no ack)");
        show("Not delivered",now);
        if (screen == MsgSending) { page(Home,now); express(4,now); }
    }
    void onDelivered(uint32_t id, uint32_t ms) {
        Serial.printf("Reo: msg delivered id=%08lx in %lu ms\n",(unsigned long)id,(unsigned long)ms);
        inboxChanged();
        if (screen == MsgSending) { page(Home,now); express(3,now); }
        feedback(1); soundSent();
    }
    void onReceived(const Msg::Entry &e) { inboxChanged(); notifyReceived(e,now); }
};
RadioEnv radioEnv;
Msg::Engine<RadioEnv> msgEngine(radioEnv,inbox);

bool sendMsg(uint8_t type, uint8_t b, const char *text, uint32_t now) {
    if (!paired()) { show("Not paired",now); return false; }
    if (!radioOK) { show("Radio unavailable",now); return false; }
    radioEnv.now = now;
    if (msgEngine.send(type,b,text,now) == Msg::Engine<RadioEnv>::Busy) { show("Still sending",now); return false; }
    inboxChanged();
    Serial.printf("Reo: msg send id=%08lx type=%u \"%s\"\n",(unsigned long)msgEngine.out.id,type,msgEngine.out.text);
    page(MsgSending,now);
    return true;
}

void cancelSend(uint32_t now) {
    if (!msgEngine.out.active) return;
    msgEngine.cancel();
    Serial.println("Reo: msg send cancelled");
    (void)now;
}

void msgTick(uint32_t now) {
    if (!msgEngine.out.active) return;
    if (!paired()) { msgEngine.cancel(); return; }
    radioEnv.now = now;
    msgEngine.tick(now);
}

bool interruptible() {
    return screen == Home || screen == Menu || screen == FaceMenu || screen == GameMenu ||
           screen == ClockPage || screen == Battery || screen == Settings || screen == Gender ||
           screen == MotorSetting || screen == SoundSetting || screen == LightSetting ||
           screen == MotionSetting || screen == PowerSetting || screen == MsgAlertSetting ||
           screen == PairDay || screen == MsgMenu || screen == MsgPick || screen == MsgFace ||
           screen == MsgInbox || screen == MsgView;
}

void notifyReceived(const Msg::Entry &e, uint32_t now) {
    Serial.printf("Reo: msg received id=%08lx type=%u \"%s\"\n",(unsigned long)e.id,e.type,e.text);
    if (!cfg.msgQuiet) { feedbackForce(2); soundMessage(); }
    wake(now);
    if (interruptible()) {
        msgViewIndex = 0; msgViewUntil = now + 9000;
        screen = MsgView; cursor = 0;
        inbox.markAllRead(); inboxChanged();
        if (e.type == Msg::Face) { mood = e.face; moodUntil = now + 6000; }
    }
}

void msgRx(const Packet &p, uint32_t now) {
    radioEnv.now = now;
    msgEngine.onMsg(p.id,p.a,p.b,p.text,Faces::count);
}

void msgAckRx(const Packet &p, uint32_t now) {
    radioEnv.now = now;
    msgEngine.onAck(p.id,now);
}

Games::Match match;
Games::View view;
Games::Input ownInput, remoteInput;
uint32_t gameId = 0, requestId = 0, gameDeadline = 0, gameSendAt = 0;
uint32_t cancelId = 0, cancelUntil = 0, cancelAt = 0, nextAuto = 0;
uint32_t resultSendAt = 0;
bool invited = false, accepted = false, active = false;
bool finalRecorded = false, pendingMatchAuto = false;
uint8_t selectedGame = 0;

bool still(uint32_t now);
void closeApp(uint32_t now);

void clearGame(uint32_t now, bool notifyPeer) {
    if (notifyPeer && (gameId || requestId)) {
        cancelId = gameId ? gameId : requestId; cancelUntil = now+2200; cancelAt = now;
    }
    if (!notifyPeer && (gameId || requestId)) {
        cancelId = gameId ? gameId : requestId; cancelUntil = now+2200;
        cancelAt = cancelUntil;
    }
    invited = accepted = active = false;
    gameId = requestId = 0;
    nextAuto = now+90000;
    page(Home,now);
}

void forgetPeer(uint32_t now, bool tell) {
    if (!paired()) return;
    if (tell) {
        memcpy(retired,cfg.peer,6); retiredLink = cfg.link;
        retireUntil = now+2500; retireSendAt = now;
    } else if (radioOK) {
        esp_now_del_peer(cfg.peer);
    }
    clearGame(now,false); resetPairing();
    cfg.link = cfg.pairingDate = cfg.pendingResult = cfg.lastResult = 0;
    cfg.relPending = 0; cfg.relRevision = 0;
    memset(cfg.peer,0,6);
    havePeer = haveOffset = false; signalAt = 0; peerRssi = -127; bestRtt = 1000;
    changed(); saveConfig(); show("Unpaired",now);
}

void recordResult(uint32_t id, uint8_t winner) {
    if (cfg.lastResult == id) return;
    cfg.lastResult = id;
    if (winner < 2) {
        if (winner == player()) ++cfg.wins;
        else ++cfg.losses;
    }
    changed(); saveConfig();
}

bool autoReady(uint32_t now) {
    return online(now) && nearby(now) && peerClose && peerStill &&
           still(now) && screen == Home && due(now,nextAuto) &&
           !wave && !cfg.pendingResult && !Battery::low() && mp().autoPlay;
}

void hostOffer(uint8_t game, bool automatic, uint32_t id, uint32_t now) {
    match.open(static_cast<Games::Type>(game),automatic,cfg.relation);
    view = match.v;
    gameId = id; requestId = 0; accepted = false; active = true; invited = false;
    ownInput = Games::Input(); remoteInput = Games::Input(); finalRecorded = false;
    gameDeadline = now+8000; gameSendAt = now;
    page(Game,now);
}

void beginRequest(uint8_t game, uint32_t now) {
    if (!mp().games) { show("Not in Deep saver",now); return; }
    if (!paired() || !online(now)) { show("Peer not available",now); return; }
    if (cfg.pendingResult) { show("Syncing last result",now); return; }
    if (game == Games::Reaction && !aligned(now)) { show("Syncing duel clocks",now); return; }
    selectedGame = game;
    if (host()) hostOffer(game,false,nonzeroRandom(),now);
    else {
        requestId = nonzeroRandom(); gameId = 0;
        active = true; accepted = false;
        gameDeadline = now+9000; gameSendAt = now;
        view = Games::View(); view.game = game;
        page(Game,now);
    }
}

void acceptOffer(uint32_t now) {
    if (host()) {
        hostOffer(selectedGame,false,requestId,now);
    } else {
        invited = false; active = accepted = true; finalRecorded = false;
        ownInput = Games::Input(); remoteInput = Games::Input();
        gameDeadline = now+8500; gameSendAt = now;
        page(Game,now);
    }
}

bool goodView(const Games::View &v) {
    return v.game < Games::Count && v.phase <= Games::Done && v.winner <= 2 &&
           v.automatic <= 1 && v.length[0] <= Games::Body && v.length[1] <= Games::Body &&
           v.throwValue[0] <= 6 && v.throwValue[1] <= 6;
}

void gameRx(const Packet &p, uint32_t now) {
    if (!p.id) return;
    if (!mp().games && (p.kind == Ask || p.kind == OfferGame)) return;   // Deep saver: no game invitations
    if (p.kind == Result && !host() && p.a <= 2) {
        recordResult(p.id,p.a);
        if (!dirty) { Packet ack = message(ResultAck,p.id); sendPeer(ack); }
        if (active && p.id == gameId) {
            view.winner = p.a; view.phase = Games::Done;
            gameDeadline = now+8000;
        }
        return;
    }
    if (p.kind == ResultAck && host() && p.id == cfg.pendingResult) {
        cfg.pendingResult = 0; changed(); return;
    }
    if (p.kind == CancelGame && (p.id == gameId || p.id == requestId)) {
        clearGame(now,false); show("Peer left game",now); return;
    }
    if (p.id == cancelId && !due(now,cancelUntil)) return;

    if (p.kind == Ask && host() && !active && !invited && !cfg.pendingResult &&
        p.a < Games::Count && (screen == Home || screen == GameMenu) &&
        (p.a != Games::Reaction || aligned(now))) {
        selectedGame = p.a; requestId = p.id; invited = true;
        gameDeadline = now+8000; page(Invite,now); feedback(1);
    } else if (p.kind == OfferGame && !host() && goodView(p.view) &&
               p.view.phase == Games::Offer &&
               (p.view.game != Games::Reaction || aligned(now))) {
        if (gameId && gameId == p.id) return;
        if (accepted || (active && !requestId)) return;
        if (p.view.automatic && !autoReady(now)) return;
        if (!p.view.automatic && !requestId && screen != Home && screen != GameMenu) return;
        const bool consent = p.view.automatic || (requestId && p.view.game == selectedGame);
        gameId = p.id; requestId = 0; view = p.view; selectedGame = view.game;
        gameDeadline = now+7500;
        if (consent) acceptOffer(now);
        else { invited = true; page(Invite,now); feedback(1); }
    } else if (p.kind == AcceptGame && host() && active && p.id == gameId &&
               match.v.phase == Games::Offer) {
        accepted = true;
        match.arm(now); view = match.v;
        gameSendAt = now; gameDeadline = now+100000;
    } else if (p.kind == State && !host() && active && accepted && p.id == gameId &&
               goodView(p.view) && p.view.game == view.game && p.view.phase >= Games::Ready) {
        if (view.phase != Games::Done) {
            view = p.view;
            gameDeadline = now+(view.phase == Games::Done ? 8000 : 3200);
        }
    } else if (p.kind == Control && host() && active && accepted && p.id == gameId) {
        remoteInput = p.input;
        remoteInput.x = constrain(remoteInput.x,-100,100);
        remoteInput.y = constrain(remoteInput.y,-100,100);
    }
}

void heartbeatRx(const Reception &r, uint32_t now) {
    const Packet &p = r.p;
    peerBeat = p.t; beatRx = r.at;
    peerStill = p.flags & 1; peerClose = p.flags & 2;
    if ((p.flags & 4) && p.echo) {
        const int32_t rtt = static_cast<int32_t>(r.at-p.echo) -
                            static_cast<int32_t>(p.t-p.echoRx);
        if (rtt >= 0 && rtt <= 110 &&
            (!aligned(now) || rtt <= bestRtt+8)) {
            remoteOffset = (static_cast<int32_t>(p.echoRx-p.echo)+
                            static_cast<int32_t>(p.t-r.at))/2;
            offsetAt = now; haveOffset = true; bestRtt = rtt;
        }
    }
    if (p.a < 4 && p.b < 2) {
        const bool newer = p.revision > cfg.relRevision ||
                           (p.revision == cfg.relRevision && p.b > cfg.relWriter);
        if (newer) {
            cfg.relRevision = p.revision; cfg.relWriter = p.b;
            cfg.relation = p.a; cfg.relPending = 0; changed();
            show("Relationship updated",now);
        } else if (p.revision == cfg.relRevision && p.b == cfg.relWriter &&
                   p.a == cfg.relation && cfg.relPending) {
            cfg.relPending = 0; changed();
        }
    }
}

void radioTick(uint32_t now) {
    if (!radioOK) return;
    Signal s;
    for (int n = 0; n < 12 && signalQueue && xQueueReceive(signalQueue,&s,0); ++n) {
        if (paired() && same(s.mac,cfg.peer) && s.rssi < 0) {
            peerRssi = signalAt ? (3*peerRssi+s.rssi)/4 : s.rssi;
            signalAt = now;
        }
    }
    Reception r;
    for (int n = 0; n < 14 && xQueueReceive(radioQueue,&r,0); ++n) {
        if (r.p.kind <= PairAck) { pairingRx(r,now); continue; }
        if (!paired() || !same(r.mac,cfg.peer) || r.p.link != cfg.link) continue;
        havePeer = true; lastPeer = r.at;
        if (r.p.kind == Heart) heartbeatRx(r,now);
        else if (r.p.kind == MsgData) msgRx(r.p,now);
        else if (r.p.kind == MsgAck) msgAckRx(r.p,now);
        else if (r.p.kind == Unpair) forgetPeer(now,false);
        else gameRx(r.p,now);
    }
    if (paired() && due(now,heartbeatAt)) {
        heartbeatAt = now+420;
        Packet p = message(Heart);
        p.echo = peerBeat; p.echoRx = beatRx;
        p.flags = (still(now) && screen == Home && due(now,nextAuto) ? 1 : 0)
                  | (nearby(now) ? 2 : 0) | (havePeer ? 4 : 0);
        p.a = cfg.relation; p.b = cfg.relWriter; p.revision = cfg.relRevision;
        sendPeer(p);
    }
    if (retiredLink && due(now,retireUntil)) {
        if (!paired() || !same(retired,cfg.peer)) esp_now_del_peer(retired);
        retiredLink = 0;
    }
    if (retiredLink && due(now,retireSendAt)) {
        retireSendAt = now+180;
        Packet p = message(Unpair); p.link = retiredLink; sendTo(retired,p);
    }
    pairingTick(now);
}

void gameTick(uint32_t now) {
    if (paired() && cfg.pendingResult && !dirty && due(now,resultSendAt)) {
        resultSendAt = now+550;
        Packet p = message(Result,cfg.pendingResult); p.a = cfg.pendingWinner; sendPeer(p);
    }
    if (paired() && cancelId && !due(now,cancelUntil) && due(now,cancelAt)) {
        cancelAt = now+120;
        Packet p = message(CancelGame,cancelId); sendPeer(p);
    }
    if (!invited && !active && host() && autoReady(now)) {
        const uint8_t choices[] = {Games::Bop,Games::Snake,Games::Rps,Games::Dice,Games::Catch};
        hostOffer(choices[esp_random()%5],true,nonzeroRandom(),now);
    }
    if (!invited && !active) return;
    if (view.phase == Games::Done && active && due(now,gameDeadline)) {
        clearGame(now,false); return;
    }
    if (view.phase != Games::Done && (!online(now) || due(now,gameDeadline))) {
        clearGame(now,true); show("Game timed out",now); return;
    }
    if (!active) return;

    if (host() && accepted) {
        Games::Input in[2] = {ownInput,remoteInput};
        match.tick(now,in);
        view = match.v;
        if (view.phase == Games::Done && !finalRecorded) {
            finalRecorded = true;
            gameDeadline = now+8000;
            cfg.pendingResult = gameId; cfg.pendingWinner = view.winner;
            recordResult(gameId,view.winner);
            resultSendAt = now;
            feedback(view.winner == 0 ? 2 : 1);
            // v2.0: win tune if I won, low two-note if I lost; a draw
            // (winner 2) gets just the chirp from feedback() above.
            if (view.winner == player()) soundWin();
            else if (view.winner < 2) soundLose();
        }
    }
    if (!due(now,gameSendAt)) return;
    gameSendAt = now+65;
    if (host()) {
        Packet p = message(accepted ? State : OfferGame,gameId);
        p.view = view; sendPeer(p);
    } else if (requestId) {
        Packet p = message(Ask,requestId); p.a = selectedGame; sendPeer(p);
    } else if (view.phase == Games::Offer) {
        Packet p = message(AcceptGame,gameId); sendPeer(p);
    } else if (view.phase != Games::Done) {
        Packet p = message(Control,gameId); p.input = ownInput; sendPeer(p);
    }
}

constexpr uint8_t APP_VERSION = 0x12, APP_MASK = 0x3f;
struct AppFrame { uint8_t b[12]; };
QueueHandle_t appQueue = nullptr;
NimBLEServer *bleServer = nullptr;
NimBLECharacteristic *bleValue = nullptr;
portMUX_TYPE appMux = portMUX_INITIALIZER_UNLOCKED;
AppFrame appSnapshot = {};
bool appWindow = false;
uint32_t appUntil = 0, passkey = 0, appEpoch = 0;
uint16_t appHandle = 0xffff;
struct AppWrite { AppFrame frame; uint32_t epoch; uint16_t handle; };
constexpr uint32_t APP_MS = 60000;

// ---------------------------------------------------------------- Find my Reo (find_core.h): beacon + ring
// Outside App Pair the pet now advertises briefly every Find::periodS() seconds so the owner's phone can see where it
// is and ask it to ring. Only a phone that already bonded through App Pair can connect during a beacon, and that
// "find connection" may only ring / stop ringing. The switch is kept in its own flash key (Config layout unchanged).
bool findOff = false;                 // owner switched the beacon off in the app
bool phoneKnown = false;              // a phone has bonded through App Pair at least once (no phone: no beacon)
volatile bool phoneBondedNow = false; // set from the BLE task, saved by findTick()
bool findAdv = false;                 // a find beacon is on the air
uint32_t findAdvUntil = 0, nextBeaconAt = 0;
volatile uint32_t findConnAt = 0;
volatile uint16_t findHandle = 0xffff;
volatile uint8_t ringReqS = 0;
volatile bool ringStopReq = false;
uint32_t ringNoteAt = 0;

uint32_t appTime(const AppFrame &f) {
    return uint32_t(f.b[8]) | uint32_t(f.b[9])<<8 |
           uint32_t(f.b[10])<<16 | uint32_t(f.b[11])<<24;
}

bool validWrite(const AppFrame &f) {
    const auto *b = f.b;
    const uint8_t m = b[1];
    const uint32_t clock = appTime(f);
    return b[0] == APP_VERSION && m && !(m & ~APP_MASK) && b[7] == 0 &&
        (!(m & 1) || b[2] < Faces::count) && (!(m & 2) || b[3] <= 1) &&
        (!(m & 4) || b[4] < 4) && (!(m & 8) || b[5] <= 1) &&
        (!(m & 16) || b[6] < sizeof brightness) &&
        (!(m & 32) || (clock >= CLOCK_MIN && clock <= CLOCK_MAX));
}

void otaAbortOnDisconnect();   // defined with the OTA code below

class AppServerCallbacks : public NimBLEServerCallbacks {
    void onConnect(NimBLEServer *s, ble_gap_conn_desc *desc) override {
        bool allow;
        portENTER_CRITICAL(&appMux);
        allow = appWindow && appHandle == 0xffff;
        if (allow) appHandle = desc->conn_handle;
        else if (findAdv && !appWindow && findHandle == 0xffff) {   // a find connection (must prove its bond, see below)
            allow = true; findHandle = desc->conn_handle; findConnAt = millis();
        }
        portEXIT_CRITICAL(&appMux);
        if (!allow) s->disconnect(desc->conn_handle);
    }

    void onDisconnect(NimBLEServer *, ble_gap_conn_desc *desc) override {
        otaAbortOnDisconnect();
        portENTER_CRITICAL(&appMux);
        if (appHandle == desc->conn_handle) appHandle = 0xffff;
        if (findHandle == desc->conn_handle) findHandle = 0xffff;
        portEXIT_CRITICAL(&appMux);
    }

    uint32_t onPassKeyRequest() override {
        portENTER_CRITICAL(&appMux);
        const bool open = appWindow;
        const uint32_t pin = passkey;
        portEXIT_CRITICAL(&appMux);
        // New pairing only through App Pair: during a find beacon, a fresh random key that nobody can see makes it fail.
        return open ? pin : 100000 + (esp_random() % 900000);
    }

    void onAuthenticationComplete(ble_gap_conn_desc *desc) override {
        if (!desc->sec_state.encrypted || !desc->sec_state.authenticated ||
            !desc->sec_state.bonded) bleServer->disconnect(desc->conn_handle);
        else if (appWindow && desc->conn_handle == appHandle) phoneBondedNow = true;
    }
};

class AppValueCallbacks : public NimBLECharacteristicCallbacks {
    bool authorized(ble_gap_conn_desc *d) {
        return d->sec_state.encrypted && d->sec_state.authenticated &&
               d->sec_state.bonded && appWindow && d->conn_handle == appHandle;
    }

    void onRead(NimBLECharacteristic *c, ble_gap_conn_desc *desc) override {
        AppFrame f = {};
        portENTER_CRITICAL(&appMux);
        if (authorized(desc)) f = appSnapshot;
        portEXIT_CRITICAL(&appMux);
        c->setValue(f.b,sizeof f.b);
    }

    void onWrite(NimBLECharacteristic *c, ble_gap_conn_desc *desc) override {
        AppWrite w = {};
        AppFrame readback = {};
        bool allow;
        portENTER_CRITICAL(&appMux);
        allow = authorized(desc);
        w.handle = desc->conn_handle; w.epoch = appEpoch;
        if (allow) readback = appSnapshot;
        portEXIT_CRITICAL(&appMux);
        const auto value = c->getValue();
        if (allow && value.size() == sizeof w.frame.b) {
            memcpy(w.frame.b,value.data(),sizeof w.frame.b);
            if (validWrite(w.frame)) xQueueSend(appQueue,&w,0);
        }
        c->setValue(readback.b,sizeof readback.b);
    }
};

AppServerCallbacks appCallbacks;
AppValueCallbacks valueCallbacks;

// ---------------------------------------------------------------- v3.2 app protocol: status + extra settings + messages
// Same rules as the settings characteristic: bonded, authenticated, encrypted link, App Pair window open, the one allowed
// connection. BLE callbacks only copy bytes; everything is applied in appTick() on the main loop.
constexpr uint8_t EXT_VERSION = 0x01, EXT_MASK = 0x3f;
struct ExtFrame { uint8_t b[24]; };
ExtFrame extSnapshot = {};
uint8_t extPending[8] = {};
bool extHasPending = false;
struct MsgFrame { uint8_t b[40]; };
MsgFrame msgSnapshot = {};
uint8_t msgSelect = 0;                          // inbox entry the next read returns (0 = newest)
uint8_t msgCmd[2 + Msg::TEXT_CAP] = {};
uint8_t msgCmdLen = 0;
volatile uint32_t appActivityAt = 0;            // last authorised read/write (keeps the window open while the app is in use)
NimBLECharacteristic *bleExt = nullptr, *bleMsg = nullptr;

class ExtCallbacks : public NimBLECharacteristicCallbacks {
public:
    void onRead(NimBLECharacteristic *c, ble_gap_conn_desc *desc) override {
        ExtFrame f = {};
        portENTER_CRITICAL(&appMux);
        if (bleAuthorizedApp(desc)) { f = extSnapshot; appActivityAt = millis(); }
        portEXIT_CRITICAL(&appMux);
        c->setValue(f.b,sizeof f.b);
    }
    void onWrite(NimBLECharacteristic *c, ble_gap_conn_desc *desc) override {
        const auto v = c->getValue();
        const uint8_t *p = reinterpret_cast<const uint8_t *>(v.data());
        uint8_t secs = 0;
        const Find::Cmd fc = Find::parse(p,v.size(),secs);
        if (fc != Find::None) {                      // ring / stop: the owner's bonded phone, on a find or app connection
            portENTER_CRITICAL(&appMux);
            if (desc->sec_state.encrypted && desc->sec_state.authenticated && desc->sec_state.bonded &&
                (desc->conn_handle == findHandle || (appWindow && desc->conn_handle == appHandle))) {
                if (fc == Find::Ring) ringReqS = secs; else ringStopReq = true;
            }
            portEXIT_CRITICAL(&appMux);
            return;
        }
        portENTER_CRITICAL(&appMux);
        if (bleAuthorizedApp(desc) && v.size() == sizeof extPending && p[0] == EXT_VERSION && p[1] && !(p[1] & ~EXT_MASK) &&
            p[2] <= 3 && p[3] <= 1 && p[4] <= 1 && p[5] <= 1 && p[6] <= 1 && p[7] <= 1) {
            memcpy(extPending,p,sizeof extPending); extHasPending = true; appActivityAt = millis();
        }
        portEXIT_CRITICAL(&appMux);
    }
    static bool bleAuthorizedApp(ble_gap_conn_desc *d) {
        return d->sec_state.encrypted && d->sec_state.authenticated && d->sec_state.bonded &&
               appWindow && d->conn_handle == appHandle;
    }
};

class MsgCallbacks : public NimBLECharacteristicCallbacks {
    void onRead(NimBLECharacteristic *c, ble_gap_conn_desc *desc) override {
        MsgFrame f = {};
        portENTER_CRITICAL(&appMux);
        if (ExtCallbacks::bleAuthorizedApp(desc)) { f = msgSnapshot; appActivityAt = millis(); }
        portEXIT_CRITICAL(&appMux);
        c->setValue(f.b,sizeof f.b);
    }
    void onWrite(NimBLECharacteristic *c, ble_gap_conn_desc *desc) override {
        const auto v = c->getValue();
        const uint8_t *p = reinterpret_cast<const uint8_t *>(v.data());
        const size_t n = v.size();
        portENTER_CRITICAL(&appMux);
        if (ExtCallbacks::bleAuthorizedApp(desc) && n) {
            appActivityAt = millis();
            if (p[0] == 0x01 && n == 2 && p[1] < Msg::INBOX_N) msgSelect = p[1];
            else if ((p[0] == 0x02 && n >= 3 && n <= sizeof msgCmd) || (p[0] == 0x03 && n == 1)) {
                memcpy(msgCmd,p,n); msgCmdLen = (uint8_t)n;
            }
        }
        portEXIT_CRITICAL(&appMux);
    }
};
ExtCallbacks extCallbacks;
MsgCallbacks msgCallbacks;

// ---------------------------------------------------------------- over-the-air update (phone -> pet over BLE)
// The pet never needs the internet or Wi-Fi credentials: the phone app downloads a signed package and streams it.
// Rules (core logic is unit-tested on a PC, see ota_core.h): authorised bond, idle, switch ON, charger connected,
// battery >= 50 %, vendor (or developer-mode) signature, hash checked before install, automatic rollback.
struct FlashSink {
    bool begin(size_t n) { return Update.begin(n,U_FLASH); }
    bool write(const uint8_t *p, size_t n) { return Update.write(const_cast<uint8_t *>(p),n) == n; }
    bool finish() { return Update.end(false) && !Update.hasError(); }
    void abort() { Update.abort(); }
};
FlashSink otaSink;
Ota::Sha256 otaSha;
Ota::EcdsaVerifier otaVerifier;
Ota::Receiver<FlashSink,Ota::Sha256,Ota::EcdsaVerifier> otaRx(otaSink,otaSha,otaVerifier);
SemaphoreHandle_t otaMux = nullptr;
NimBLECharacteristic *otaCtrl = nullptr;
uint8_t devKey[65];
bool devKeyEnrolled = false;
uint32_t otaLastDataAt = 0, otaRebootAt = 0;
volatile uint8_t devCmd = 0, devArg = 0;       // deferred developer-mode requests (handled in loop, not in the BLE task)
uint8_t devKeyNew[65];
Ota::Err otaLastError = Ota::Ok;
bool rollbackMarked = false;

bool bleAuthorized(ble_gap_conn_desc *d) {
    return d->sec_state.encrypted && d->sec_state.authenticated && d->sec_state.bonded &&
           appWindow && d->conn_handle == appHandle;
}

bool otaIdle() {
    return !active && !invited && !wave && !msgEngine.out.active && screen != Game && screen != PairScan &&
           screen != PairPicker && screen != Invite;
}

Ota::Env otaEnv(bool authorized) {
    Ota::Env e;
    e.batteryPct = Battery::pct();
    e.usb = usbPresent();
    e.switchOn = switchOn();
    e.idle = otaIdle();
    e.authorized = authorized;
    e.devMode = cfg.devMode != 0;
    e.devKeyEnrolled = devKeyEnrolled;
    e.currentVersion = REO_FW_VERSION;
    const esp_partition_t *next = esp_ota_get_next_update_partition(nullptr);
    e.maxSize = next ? next->size : 0;
    return e;
}

void notifyOta(uint8_t evt, uint8_t err, uint32_t value) {
    if (!otaCtrl) return;
    uint8_t b[6] = {evt,err};
    Ota::wr32(b+2,value);
    otaCtrl->setValue(b,sizeof b);
    otaCtrl->notify();
}

class OtaCtrlCallbacks : public NimBLECharacteristicCallbacks {
    void onWrite(NimBLECharacteristic *c, ble_gap_conn_desc *desc) override {
        const auto v = c->getValue();
        const uint8_t *p = reinterpret_cast<const uint8_t *>(v.data());
        const size_t n = v.size();
        if (!n) return;
        const bool auth = bleAuthorized(desc);
        xSemaphoreTake(otaMux,portMAX_DELAY);
        switch (p[0]) {
            case 0x01: {   // BEGIN: manifest + signature
                otaVerifier.vendorKey = REO_VENDOR_PUBKEY;
                otaVerifier.devKey = devKeyEnrolled ? devKey : nullptr;
                const Ota::Err e = otaRx.begin(p+1,n-1,otaEnv(auth));
                otaLastError = e;
                if (e == Ota::Ok) otaLastDataAt = millis();
                notifyOta(0x81,e,0);
                break;
            }
            case 0x02: {   // END: verify hash, install
                const Ota::Err e = auth ? otaRx.end() : Ota::NotAuthorized;
                otaLastError = e;
                if (e == Ota::Ok) otaRebootAt = millis() + 2500;
                notifyOta(0x83,e,0);
                break;
            }
            case 0x03: otaRx.abort(Ota::Aborted); otaLastError = Ota::Aborted; notifyOta(0x83,Ota::Aborted,0); break;
        }
        xSemaphoreGive(otaMux);
    }
};

class OtaDataCallbacks : public NimBLECharacteristicCallbacks {
    void onWrite(NimBLECharacteristic *c, ble_gap_conn_desc *desc) override {
        if (!bleAuthorized(desc)) return;
        const auto v = c->getValue();
        xSemaphoreTake(otaMux,portMAX_DELAY);
        const Ota::Err e = otaRx.data(reinterpret_cast<const uint8_t *>(v.data()),v.size());
        if (e == Ota::Ok) {
            otaLastDataAt = millis();
            if ((otaRx.nextSeq & 63) == 0) notifyOta(0x82,Ota::Ok,otaRx.received);   // progress every ~15 KB
        } else if (e == Ota::OutOfOrder) {
            notifyOta(0x84,e,otaRx.nextSeq);                                            // tells the phone where to resume
        } else if (e != Ota::NotStarted) {
            otaLastError = e; notifyOta(0x83,e,0);
        }
        xSemaphoreGive(otaMux);
    }
};

class OtaInfoCallbacks : public NimBLECharacteristicCallbacks {
    void onRead(NimBLECharacteristic *c, ble_gap_conn_desc *desc) override {
        uint8_t b[14] = {};
        const Ota::Env e = otaEnv(bleAuthorized(desc));
        Ota::wr32(b,REO_FW_VERSION);
        b[4] = Ota::HW_REV; b[5] = e.batteryPct;
        b[6] = (e.usb ? 1 : 0) | (e.switchOn ? 2 : 0) | (e.devMode ? 4 : 0) | (devKeyEnrolled ? 8 : 0) | (e.idle ? 16 : 0) |
               (Ota::preconditions(e) == Ota::Ok ? 32 : 0);
        Ota::wr32(b+7,e.maxSize);
        b[11] = otaLastError;
        c->setValue(b,sizeof b);
    }
};

class OtaDevCallbacks : public NimBLECharacteristicCallbacks {
    void onWrite(NimBLECharacteristic *c, ble_gap_conn_desc *desc) override {
        if (!bleAuthorized(desc)) return;
        const auto v = c->getValue();
        const uint8_t *p = reinterpret_cast<const uint8_t *>(v.data());
        if (v.size() == 2 && p[0] == 0x10) { devArg = p[1] ? 1 : 0; devCmd = 0x10; }               // developer mode on/off
        else if (v.size() == 66 && p[0] == 0x11 && p[1] == 0x04) { memcpy(devKeyNew,p+1,65); devCmd = 0x11; }   // enrol key
        else if (v.size() == 1 && p[0] == 0x12) devCmd = 0x12;                                      // forget key
    }
};
OtaCtrlCallbacks otaCtrlCallbacks;
OtaDataCallbacks otaDataCallbacks;
OtaInfoCallbacks otaInfoCallbacks;
OtaDevCallbacks otaDevCallbacks;

bool otaBusy() { return otaRx.state == decltype(otaRx)::Receiving; }

void otaAbortOnDisconnect() {
    if (!otaMux) return;
    xSemaphoreTake(otaMux,portMAX_DELAY);
    if (otaBusy()) { otaRx.abort(Ota::Aborted); otaLastError = Ota::Aborted; }
    xSemaphoreGive(otaMux);
}

// Runs in loop(): developer-mode requests, charger / timeout watchdogs, the Updating screen, the reboot.
void otaTick(uint32_t now) {
    if (devCmd) {
        const uint8_t cmd = devCmd; devCmd = 0;
        if (cmd == 0x10) { cfg.devMode = devArg; changed(); Serial.printf("Reo: developer mode %s\n",cfg.devMode ? "ON" : "OFF"); }
        else if (cmd == 0x11 && cfg.devMode) {
            memcpy(devKey,devKeyNew,65); devKeyEnrolled = true;
            if (flashOK) prefs.putBytes("devkey",devKey,sizeof devKey);
            Serial.println("Reo: developer key enrolled");
        } else if (cmd == 0x12) {
            devKeyEnrolled = false; if (flashOK) prefs.remove("devkey");
            Serial.println("Reo: developer key removed");
        }
    }
    if (!otaMux) return;
    xSemaphoreTake(otaMux,portMAX_DELAY);
    if (otaBusy()) {
        appUntil = now + APP_MS;                    // keep the BLE window open while a transfer runs
        litAt = lastInteract = now;
        if (!usbPresent()) { otaRx.abort(Ota::ChargerRemoved); otaLastError = Ota::ChargerRemoved; notifyOta(0x83,Ota::ChargerRemoved,0); }
        else if (due(now,otaLastDataAt + 20000)) { otaRx.abort(Ota::Timeout); otaLastError = Ota::Timeout; notifyOta(0x83,Ota::Timeout,0); }
        else if (screen != Updating) { wake(now); screen = Updating; cursor = 0; }
    } else if (screen == Updating && !otaRebootAt) {
        screen = Home; cursor = 0;
        if (otaLastError != Ota::Ok) show(Ota::errText(otaLastError),now);
    }
    xSemaphoreGive(otaMux);
    if (otaRebootAt) {
        screen = Updating; litAt = now; wake(now);
        if (due(now,otaRebootAt)) { Serial.println("Reo: update installed, restarting into the new firmware"); Serial.flush(); ESP.restart(); }
    }
    if (!rollbackMarked && now > 8000) {            // the new image proved itself for 8 s: cancel the automatic rollback
        rollbackMarked = true;
        if (esp_ota_mark_app_valid_cancel_rollback() == ESP_OK) Serial.println("Reo: new firmware confirmed (rollback cancelled)");
    }
}

// Starts the BLE stack and creates the services once (App Pair and the find beacon share them).
void bleInit() {
    if (!bleServer) {
        NimBLEDevice::init("Pocket Reo");
        NimBLEDevice::setMTU(247);   // 244-byte payloads: ~20-50 kB/s on a phone link
        // Require LE Secure Connections, not authenticated legacy pairing.
        ble_hs_cfg.sm_sc = 1;
        ble_hs_cfg.sm_mitm = 1;
        ble_hs_cfg.sm_bonding = 1;
        NimBLEDevice::setSecurityAuth(true,true,true);
        NimBLEDevice::setSecurityIOCap(BLE_HS_IO_DISPLAY_ONLY);
        bleServer = NimBLEDevice::createServer();
        bleServer->advertiseOnDisconnect(false);
        bleServer->setCallbacks(&appCallbacks,false);
        auto *service = bleServer->createService(REO_SETTINGS_SERVICE);
        bleValue = service->createCharacteristic(REO_SETTINGS_VALUE,
            NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::READ_ENC | NIMBLE_PROPERTY::READ_AUTHEN |
            NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_ENC | NIMBLE_PROPERTY::WRITE_AUTHEN);
        bleValue->setCallbacks(&valueCallbacks);
        bleExt = service->createCharacteristic(REO_SETTINGS_EXT,
            NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::READ_ENC | NIMBLE_PROPERTY::READ_AUTHEN |
            NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_ENC | NIMBLE_PROPERTY::WRITE_AUTHEN);
        bleExt->setCallbacks(&extCallbacks);
        bleMsg = service->createCharacteristic(REO_SETTINGS_MSG,
            NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::READ_ENC | NIMBLE_PROPERTY::READ_AUTHEN |
            NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_ENC | NIMBLE_PROPERTY::WRITE_AUTHEN | NIMBLE_PROPERTY::NOTIFY);
        bleMsg->setCallbacks(&msgCallbacks);
        service->start();
        // Update service: authenticated, encrypted writes only (same passkey bond as the settings service)
        auto *otaSvc = bleServer->createService(REO_OTA_SERVICE);
        otaCtrl = otaSvc->createCharacteristic(REO_OTA_CTRL,
            NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_ENC | NIMBLE_PROPERTY::WRITE_AUTHEN | NIMBLE_PROPERTY::NOTIFY);
        otaCtrl->setCallbacks(&otaCtrlCallbacks);
        auto *otaData = otaSvc->createCharacteristic(REO_OTA_DATA,
            NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_NR | NIMBLE_PROPERTY::WRITE_ENC | NIMBLE_PROPERTY::WRITE_AUTHEN);
        otaData->setCallbacks(&otaDataCallbacks);
        auto *otaInfo = otaSvc->createCharacteristic(REO_OTA_INFO,
            NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::READ_ENC | NIMBLE_PROPERTY::READ_AUTHEN);
        otaInfo->setCallbacks(&otaInfoCallbacks);
        auto *otaDev = otaSvc->createCharacteristic(REO_OTA_DEV,
            NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_ENC | NIMBLE_PROPERTY::WRITE_AUTHEN);
        otaDev->setCallbacks(&otaDevCallbacks);
        otaSvc->start();
        NimBLEDevice::getAdvertising()->setMinInterval(Find::ADV_INTERVAL_MS * 16 / 10);   // units of 0.625 ms
        NimBLEDevice::getAdvertising()->setMaxInterval(Find::ADV_INTERVAL_MS * 16 / 10);
    }
}

// Advertising for App Pair: the settings service, name in the scan response.
void setAdvPairing() {
    auto *adv = NimBLEDevice::getAdvertising();
    adv->stop();
    NimBLEAdvertisementData ad, sr;
    ad.setFlags(BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP);
    ad.setCompleteServices(NimBLEUUID(REO_SETTINGS_SERVICE));
    sr.setName("Pocket Reo");
    adv->setAdvertisementData(ad);
    adv->setScanResponseData(sr);
    adv->setScanResponse(true);
}

// Advertising for the find beacon: flags + manufacturer record + name in one packet, no scan response.
void setAdvFind(uint8_t pct, uint8_t flags) {
    auto *adv = NimBLEDevice::getAdvertising();
    adv->stop();
    const uint8_t *a = NimBLEDevice::getAddress().getNative();          // little endian
    const uint8_t mac[6] = {a[5],a[4],a[3],a[2],a[1],a[0]};
    uint8_t p[Find::PAYLOAD_LEN];
    Find::payload(p,mac,pct,flags);
    NimBLEAdvertisementData ad, sr;
    ad.setFlags(BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP);
    ad.setManufacturerData(std::string(reinterpret_cast<const char *>(p),sizeof p));
    ad.setName("Pocket Reo");
    adv->setAdvertisementData(ad);
    adv->setScanResponseData(sr);
    adv->setScanResponse(false);
}

bool openApp(uint32_t now) {
    if (!appQueue) { show("BLE queue unavailable",now); return false; }
    bleInit();
    if (findAdv) { NimBLEDevice::getAdvertising()->stop(); findAdv = false; }
    setAdvPairing();
    // NimBLE on this target is SC-capable. Disable legacy pairing at build
    // time as well when the library exposes its pairing feature switches.
    uint32_t r;
    do { r = esp_random(); } while (r >= 4294800000UL);
    const uint32_t pin = 100000+(r%900000);
    NimBLEDevice::setSecurityPasskey(pin);
    portENTER_CRITICAL(&appMux);
    passkey = pin; ++appEpoch; appWindow = true;
    portEXIT_CRITICAL(&appMux);
    appUntil = now+APP_MS;
    NimBLEDevice::getAdvertising()->start();
    page(AppPair,now);
    return true;
}

void closeApp(uint32_t now) {
    if (!appWindow) return;
    portENTER_CRITICAL(&appMux);
    appWindow = false; ++appEpoch;
    const uint16_t handle = appHandle;
    portEXIT_CRITICAL(&appMux);
    NimBLEDevice::getAdvertising()->stop();
    if (handle != 0xffff) bleServer->disconnect(handle);
    if (screen == AppPair) page(Settings,now,SAppPair);
}

void startRing(uint8_t secs, uint32_t now) {
    Serial.printf("Reo: find: ringing for %u s\n", secs);
    ringUntil = now + secs * 1000UL; if (!ringUntil) ringUntil = 1;
    ringNoteAt = now;
    wake(now);
}

void stopRing(uint32_t now) {
    if (!ringUntil) return;
    Serial.println("Reo: find: ring stopped");
    ringUntil = 0;
    soundSilence(); soundCount = 0; soundHead = soundTail = 0; pulses = 0;
    show("Found me!",now,1500);
}

// Beacon scheduling, ring requests from the phone, and the ring itself.
void findTick(uint32_t now) {
    if (phoneBondedNow) {
        phoneBondedNow = false;
        if (!phoneKnown) { phoneKnown = true; if (flashOK) prefs.putUChar("phone",1); }
    }
    uint8_t req; bool stopReq;
    portENTER_CRITICAL(&appMux);
    req = ringReqS; ringReqS = 0; stopReq = ringStopReq; ringStopReq = false;
    portEXIT_CRITICAL(&appMux);
    if (req) startRing(req,now);
    if (stopReq) stopRing(now);
    if (ringUntil) {
        if (due(now,ringUntil)) stopRing(now);
        else if (due(now,ringNoteAt)) {                          // a bright three-note chime, a double buzz, "Here I am!"
            ringNoteAt = now + 1400;
            soundEnqueue(1568,90,REO_SOUND_DUTY); soundEnqueue(1976,90,REO_SOUND_DUTY); soundEnqueue(2349,170,REO_SOUND_DUTY);
            if (cfg.vibration) { pulses = 2; motorAt = now; }
            show("Here I am!",now,1500);
            express(2,now);
        }
    }
    const uint16_t fh = findHandle;
    if (fh != 0xffff && !ringUntil && findConnAt && now - findConnAt > Find::HOLD_MS) {   // nothing asked: drop it
        findConnAt = 0;
        bleServer->disconnect(fh);
    }
    if (findAdv && (due(now,findAdvUntil) || appWindow || fh != 0xffff)) {
        if (!appWindow && fh == 0xffff) NimBLEDevice::getAdvertising()->stop();
        findAdv = false;
        nextBeaconAt = now + Find::periodS(curMode()) * 1000UL;
    }
    if (!findAdv && !appWindow && !findOff && phoneKnown && switchOn() && !otaBusy() && fh == 0xffff && due(now,nextBeaconAt)) {
        bleInit();
        setAdvFind(Battery::pct(),(chargeTracker.s == ChargeLogic::Charging ? Find::Charging : 0) |
                                  (ringUntil ? Find::Ringing : 0) | (Battery::low() ? Find::LowBattery : 0));
        findAdv = true; findAdvUntil = now + Find::WINDOW_MS;
        NimBLEDevice::getAdvertising()->start();
    }
}

void appExtTick(uint32_t now);
void appTick(uint32_t now) {
    if (appWindow && appHandle != 0xffff && appActivityAt && now - appActivityAt < 30000 &&
        static_cast<int32_t>(now + 30000 - appUntil) > 0)
        appUntil = now + 30000;                     // the app is in use: keep the window open (closes 30 s after the last request)
    if (appWindow && due(now,appUntil)) closeApp(now);
    appExtTick(now);
    AppWrite w;
    for (unsigned i = 0; i < 4 && appQueue && xQueueReceive(appQueue,&w,0); ++i) {
        portENTER_CRITICAL(&appMux);
        const bool allowed = appWindow && w.epoch == appEpoch && w.handle == appHandle;
        portEXIT_CRITICAL(&appMux);
        if (!allowed) continue;
        const auto *b = w.frame.b;
        const uint8_t m = b[1];
        if ((m & 1) && cfg.face != b[2]) { cfg.face = b[2]; moodUntil = now; changed(); }
        if ((m & 2) && cfg.girl != b[3]) { cfg.girl = b[3]; changed(); }
        if ((m & 4) && cfg.relation != b[4]) {
            cfg.relation = b[4];
            if (paired()) {
                ++cfg.relRevision; cfg.relWriter = player(); cfg.relPending = 1;
            }
            changed();
        }
        if ((m & 8) && cfg.vibration != b[5]) { cfg.vibration = b[5]; changed(); }
        if ((m & 16) && cfg.light != b[6]) {
            cfg.light = b[6]; applyContrast(); changed();
        }
        if (m & 32) setClock(appTime(w.frame));
        // Extension hooks: add authenticated services for call/SMS events,
        // double-tap find-my-phone and up to 64 characters of custom text.
        // Do not add OTA writes here; any OTA endpoint must verify signatures.
        wake(now);
    }
    const uint32_t t = nowClock();
    AppFrame f = {{APP_VERSION,APP_MASK,cfg.face,cfg.girl,cfg.relation,
                  cfg.vibration,cfg.light,
                  static_cast<uint8_t>((t ? 1 : 0) | (paired() ? 2 : 0) |
                                       (cfg.relPending ? 4 : 0) |
                                       (cfg.sound ? 8 : 0)),
                  static_cast<uint8_t>(t),static_cast<uint8_t>(t>>8),
                  static_cast<uint8_t>(t>>16),static_cast<uint8_t>(t>>24)}};
    portENTER_CRITICAL(&appMux);
    appSnapshot = f;
    portEXIT_CRITICAL(&appMux);
}

void wr32le(uint8_t *b, uint32_t v) { b[0] = v; b[1] = v >> 8; b[2] = v >> 16; b[3] = v >> 24; }

// Applies queued app writes and rebuilds the status / message snapshots the BLE task hands out.
void appExtTick(uint32_t now) {
    uint8_t e[8]; bool haveExt;
    uint8_t cmd[sizeof msgCmd]; uint8_t cmdLen;
    portENTER_CRITICAL(&appMux);
    haveExt = extHasPending; memcpy(e,extPending,sizeof e); extHasPending = false;
    cmdLen = msgCmdLen; memcpy(cmd,msgCmd,sizeof cmd); msgCmdLen = 0;
    const uint8_t sel = msgSelect;
    portEXIT_CRITICAL(&appMux);
    if (!appWindow) return;

    if (haveExt) {
        const uint8_t m = e[1];
        if ((m & 1) && (e[2] < 3 || cfg.devMode) && cfg.powerMode != e[2]) { cfg.powerMode = e[2]; changed(); applyContrast(); }
        if ((m & 2) && cfg.sound != e[3]) { cfg.sound = e[3]; changed(); }
        if ((m & 4) && cfg.motionWakeOff != e[4]) { cfg.motionWakeOff = e[4]; changed(); }
        if ((m & 8) && cfg.msgQuiet != e[5]) { cfg.msgQuiet = e[5]; changed(); }
        if ((m & 16) && cfg.autoSaverOff != e[6]) { cfg.autoSaverOff = e[6]; changed(); applyContrast(); }
        if ((m & 32) && findOff != (e[7] != 0)) {
            findOff = e[7] != 0;
            if (flashOK) prefs.putUChar("findoff",findOff ? 1 : 0);
            Serial.printf("Reo: find beacon %s\n", findOff ? "Off" : "On");
        }
    }
    uint8_t notifyEvt = 0, notifyErr = 0;
    if (cmdLen && cmd[0] == 0x02) {                  // send through the pet: 02 type b text...
        char text[Msg::TEXT_CAP] = {};
        const size_t tl = cmdLen > 3 ? cmdLen - 3 : 0;
        memcpy(text,cmd + 3,tl < Msg::MAX_TEXT ? tl : Msg::MAX_TEXT);
        char clean[Msg::TEXT_CAP];
        Msg::sanitize(clean,text,Msg::TEXT_CAP);
        const uint8_t type = cmd[1], b = cmd[2];
        if (type > Msg::Face || (type == Msg::Face && b >= Faces::count) || (type == Msg::Text && !clean[0])) notifyErr = 4;
        else if (!paired()) notifyErr = 1;
        else if (!radioOK) notifyErr = 2;
        else {
            radioEnv.now = now;
            if (msgEngine.send(type,b,clean,now) == Msg::Engine<RadioEnv>::Busy) notifyErr = 3;
            else inboxChanged();
        }
        notifyEvt = 0x93;
    } else if (cmdLen && cmd[0] == 0x03) { inbox.markAllRead(); inboxChanged(); }

    // status snapshot (24 bytes, little endian)
    ExtFrame x = {};
    x.b[0] = EXT_VERSION; x.b[1] = Battery::pct();
    const uint16_t mv = (uint16_t)(Battery::volts() * 1000.0f + 0.5f);
    x.b[2] = mv; x.b[3] = mv >> 8;
    x.b[4] = (usbPresent() ? 1 : 0) | (chargeTracker.s == ChargeLogic::Charging ? 2 : 0) | (chargeTracker.s == ChargeLogic::Full ? 4 : 0) |
             (switchOn() ? 8 : 0) | (paired() ? 16 : 0) | (cfg.devMode ? 32 : 0) | (Battery::low() ? 64 : 0) | (msgEngine.out.active ? 128 : 0);
    x.b[5] = cfg.powerMode; x.b[6] = curMode(); x.b[7] = autoSaver.level;
    x.b[8] = cfg.sound; x.b[9] = cfg.motionWakeOff; x.b[10] = cfg.msgQuiet; x.b[11] = cfg.autoSaverOff;
    x.b[12] = (uint8_t)inbox.unread(); x.b[13] = inbox.count;
    wr32le(x.b + 14,paired() ? cfg.pairingDate : 0);
    x.b[18] = cfg.wins > 65535 ? 255 : cfg.wins; x.b[19] = cfg.wins > 65535 ? 255 : cfg.wins >> 8;
    x.b[20] = cfg.losses > 65535 ? 255 : cfg.losses; x.b[21] = cfg.losses > 65535 ? 255 : cfg.losses >> 8;
    x.b[22] = (online(now) ? 1 : 0) | (findOff ? 2 : 0) | (ringUntil ? 4 : 0); x.b[23] = mood && !due(now,moodUntil) ? mood : cfg.face;

    // the selected inbox entry (40 bytes)
    MsgFrame mf = {};
    mf.b[0] = sel; mf.b[1] = inbox.count;
    if (const Msg::Entry *en = inbox.newest(sel)) {
        mf.b[2] = en->type; mf.b[3] = en->face; mf.b[4] = en->dir; mf.b[5] = en->flag;
        wr32le(mf.b + 6,en->id); wr32le(mf.b + 10,en->when);
        memcpy(mf.b + 14,en->text,Msg::MAX_TEXT + 1);
    }
    portENTER_CRITICAL(&appMux);
    extSnapshot = x; msgSnapshot = mf;
    portEXIT_CRITICAL(&appMux);

    // inbox events for the connected app: 91 new received, 92 delivery changed, 93 send result
    static uint8_t lastCount = 0, lastUnread = 0, lastDelivered = 0;
    uint8_t delivered = 0;
    for (int k = 0; k < inbox.count; ++k) { const Msg::Entry *en = inbox.newest(k); if (en->dir == 1 && en->flag) ++delivered; }
    if (!notifyEvt) {
        if (inbox.unread() > lastUnread || (inbox.count != lastCount && inbox.unread())) notifyEvt = 0x91;
        else if (delivered != lastDelivered) notifyEvt = 0x92;
    }
    lastCount = inbox.count; lastUnread = (uint8_t)inbox.unread(); lastDelivered = delivered;
    if (notifyEvt && bleMsg && appHandle != 0xffff) {
        uint8_t nb[4] = {notifyEvt,notifyErr,inbox.count,(uint8_t)inbox.unread()};
        bleMsg->setValue(nb,sizeof nb); bleMsg->notify();
    }
}

bool imuOK = false, haveGravity = false, tiltReady = true;
uint32_t imuAt = 0, imuRetry = 0, tiltedAt = 0, lastMotion = 0, tiltLogAt = 0;
uint32_t lastTap = 0, shakeStart = 0, shakeLast = 0, pulseAt = 0, motionWakeAt = 0;
uint16_t shakePeaks = 0;
bool shakeHandled = false;
float gx = 0, gy = 0, gz = 0, peak = 0, previousDynamic = 0;
uint8_t imuFails = 0;
bool hardPickup = false;

bool writeImu(uint8_t reg, uint8_t value) {
    Wire.beginTransmission(REO_MOTION_ADDR);
    Wire.write(reg); Wire.write(value);
    return Wire.endTransmission() == 0;
}

bool readImu(uint8_t reg, uint8_t *data, uint8_t n) {
    Wire.beginTransmission(REO_MOTION_ADDR); Wire.write(reg);
    if (Wire.endTransmission(false) || Wire.requestFrom(static_cast<uint8_t>(REO_MOTION_ADDR),n) != n)
        return false;
    for (uint8_t i = 0; i < n; ++i) data[i] = Wire.read();
    return true;
}

bool initImu() {
    uint8_t who = 0;
    return readImu(0x75,&who,1) && (who&0x7e) == 0x68 &&
           writeImu(0x6b,0x01) && writeImu(0x6c,0x00) && writeImu(0x1a,0x03) &&
           writeImu(0x19,9) && writeImu(0x1c,0x10) &&
           writeImu(0x37,0x10) && writeImu(0x38,0x01);
}

float magnitude(float a, float b, float c) {
    return sqrtf(a*a+b*b+c*c);
}

bool still(uint32_t now) {
    return imuOK && haveGravity && now-lastMotion >= 16000 &&
           now-lastInteract >= 16000 && shakePeaks == 0;
}

void retreat(uint32_t now) {
    lastInteract = now;
    switch (screen) {
        case AppPair: closeApp(now); break;
        case Game: case Invite: clearGame(now,true); show("Game cancelled",now); break;
        case PairScan: case PairPicker: resetPairing(); page(Home,now); break;
        case Gender: case MotorSetting: case SoundSetting: case LightSetting: case PairDay:
        case MotionSetting: case PowerSetting: case MsgAlertSetting: case AutoSaverSetting:
        case ConfirmUnpair: page(Settings,now); break;
        case About: page(Settings,now,SAbout); break;
        case MsgMenu: page(Menu,now,2); break;
        case MsgPick: case MsgCompose: case MsgFace: case MsgInbox: page(MsgMenu,now); break;
        case MsgView: screen = Home; cursor = 0; break;
        case MsgSending: cancelSend(now); page(Home,now); break;
        case ClockEdit: page(ClockPage,now); break;
        case Home: break;
        case Menu: page(Home,now); break;
        default: page(Menu,now); break;
    }
}

void enterClock(uint32_t now) {
    time_t t = nowClock();
    if (!t) t = cfg.clockHint ? cfg.clockHint : 1735689600;
    gmtime_r(&t,&editClock);
    clockField = 0; page(ClockEdit,now);
}

void adjustClock(int step) {
    switch (clockField) {
        case 0: editClock.tm_year = constrain(editClock.tm_year+step,100,199); break;
        case 1: editClock.tm_mon = (editClock.tm_mon+12+step)%12; break;
        case 2: editClock.tm_mday = constrain(editClock.tm_mday+step,1,31); break;
        case 3: editClock.tm_hour = (editClock.tm_hour+24+step)%24; break;
        case 4: editClock.tm_min = (editClock.tm_min+60+step)%60; break;
    }
    const int year = editClock.tm_year+1900;
    const int month = editClock.tm_mon;
    const int lengths[] = {31,28,31,30,31,30,31,31,30,31,30,31};
    editClock.tm_mday = min(editClock.tm_mday,lengths[month]+
                         (month == 1 && year%4 == 0 && (year%100 != 0 || year%400 == 0)));
}

void select(uint32_t now) {
    lastInteract = now; wake(now);
    // v2.3: diagnostic — logged at entry, before the screen switch, so
    // the tester can see whether select() fired and where the cursor was.
    Serial.printf("Reo: select screen=%d cursor=%d\n", (int)screen, cursor);
    switch (screen) {
        case Home:
            express(paired() ? (cfg.relation == 2 ? 28 : cfg.relation == 1 ? 23 :
                                cfg.relation == 3 ? 20 : 27) : cfg.face,now);
            if (paired() && cfg.relation == 0) show("High-five!",now);
            if (paired() && cfg.relation == 3) show("Think you can win?",now);
            feedback(1); break;
        case Menu:
            switch (cursor) {
                case 0: page(FaceMenu,now,cfg.face); break;
                case 1: if (mp().games) page(GameMenu,now); else show("Not in Deep saver",now); break;
                case 2: page(MsgMenu,now); break;
                case 3: page(ClockPage,now); break;
                case 4: page(Battery,now); break;
                case 5: page(Settings,now); break;
            }
            break;
        case MsgMenu:
            switch (cursor) {
                case 0: page(MsgPick,now); break;
                case 1: composeLen = 0; composeBuf[0] = 0; page(MsgCompose,now); break;
                case 2: page(MsgFace,now,cfg.face); break;
                case 3: page(MsgInbox,now); break;
                case 4: page(Menu,now,2); break;
            }
            break;
        case MsgPick:
            if (cursor == Msg::presetCount) page(MsgMenu,now);
            else sendMsg(Msg::Text,cursor,Msg::presets[cursor],now);
            break;
        case MsgCompose:
            if (cursor < Msg::wheelChars) {
                if (composeLen < Msg::MAX_COMPOSE) { composeBuf[composeLen++] = Msg::wheel[cursor]; composeBuf[composeLen] = 0; }
            } else if (cursor == Msg::wheelDel) {
                if (composeLen) composeBuf[--composeLen] = 0;
            } else if (cursor == Msg::wheelSend) {
                if (composeLen) sendMsg(Msg::Text,255,composeBuf,now);
                else show("Type something first",now);
            } else page(MsgMenu,now,1);
            break;
        case MsgFace: sendMsg(Msg::Face,cursor,Faces::list[cursor].name,now); break;
        case MsgInbox: {
            const Msg::Entry *e = inbox.newest(cursor);
            if (e && e->dir == 0) page(MsgPick,now);
            else page(MsgMenu,now,3);
            break;
        }
        case MsgView: page(MsgPick,now); break;
        case MsgSending: break;
        case MotionSetting: cfg.motionWakeOff = cursor ? 0 : 1; changed();
            Serial.printf("Reo: motion wake %s\n", cfg.motionWakeOff ? "Off" : "On");
            page(Settings,now,SMotion); break;
        case PowerSetting: cfg.powerMode = cursor; changed(); applyContrast();
            Serial.printf("Reo: power mode %s\n", PowerModes::params(static_cast<PowerModes::Mode>(cfg.powerMode)).name);
            page(Settings,now,SPower); break;
        case AutoSaverSetting: cfg.autoSaverOff = cursor ? 1 : 0; changed(); applyContrast();
            Serial.printf("Reo: auto saver %s\n", cfg.autoSaverOff ? "Off" : "On");
            page(Settings,now,SAutoSaver); break;
        case MsgAlertSetting: cfg.msgQuiet = cursor; changed();
            Serial.printf("Reo: message alerts %s\n", cfg.msgQuiet ? "Quiet" : "On");
            page(Settings,now,SMsgAlert); break;
        case About: cursor = (cursor + 1) % ABOUT_PAGES; break;     // knock = next page
        case FaceMenu: cfg.face = cursor; moodUntil = now; changed(); page(Home,now); break;
        case GameMenu:
            if (cursor == Games::Count) { page(Menu,now,1); break; }
            beginRequest(cursor,now); break;
        case ClockPage: enterClock(now); break;
        case ClockEdit:
            if (++clockField == 5) {
                // The ESP32 default TZ is UTC; this epoch encodes local civil time.
                editClock.tm_sec = 0; const time_t t = mktime(&editClock);
                if (t >= CLOCK_MIN && static_cast<uint64_t>(t) <= CLOCK_MAX) setClock(t);
                Serial.println("Reo: clock saved");
                page(ClockPage,now);
            } else {
                Serial.printf("Reo: clock field=%d\n", clockField);
            }
            break;
        case Battery: page(Menu,now,4); break;
        case Settings:
            switch (cursor) {
                case SGender: page(Gender,now,cfg.girl); break;
                case SVibration: page(MotorSetting,now,cfg.vibration); break;
                case SSound: page(SoundSetting,now,cfg.sound); break;
                case SBrightness: page(LightSetting,now,cfg.light); break;
                case SMotion: page(MotionSetting,now,cfg.motionWakeOff ? 0 : 1); break;
                case SPower: page(PowerSetting,now,cfg.powerMode > 2 && !cfg.devMode ? 0 : cfg.powerMode); break;
                case SAutoSaver: page(AutoSaverSetting,now,cfg.autoSaverOff ? 1 : 0); break;
                case SMsgAlert: page(MsgAlertSetting,now,cfg.msgQuiet); break;
                case SAppPair: openApp(now); break;
                case SAbout: page(About,now,0); break;
                case SPairDay: page(PairDay,now); break;
                case SUnpair:
                    if (paired()) page(ConfirmUnpair,now);
                    else show("Not paired",now);
                    break;
                case SBack: page(Menu,now,5); break;
            }
            break;
        case Gender: cfg.girl = cursor; changed();
            Serial.printf("Reo: gender set %s\n", cfg.girl ? "Girl" : "Boy");
            page(Home,now); break;
        case MotorSetting: cfg.vibration = cursor; changed(); page(Settings,now,SVibration); break;
        case SoundSetting:
            cfg.sound = cursor; changed();
            Serial.printf("Reo: sound set %s\n", cfg.sound ? "On" : "Off");
            if (!cfg.sound) soundSilence();
            page(Settings,now,SSound); break;
        case LightSetting:
            cfg.light = cursor; applyContrast();
            changed(); page(Settings,now,SBrightness); break;
        case AppPair: closeApp(now); break;
        case PairDay: page(Settings,now,SPairDay); break;
        case ConfirmUnpair:
            if (cursor) forgetPeer(now,true);
            else page(Settings,now,SUnpair);
            break;
        case PairPicker: if (commitVote < 0) localVote = cursor; break;
        case Invite: acceptOffer(now); break;
        case Game:
            if (view.phase == Games::Done) {
                const uint8_t game = view.game;
                clearGame(now,false); beginRequest(game,now);
            }
            break;
        default: break;
    }
}

int choices() {
    switch (screen) {
        case Menu: return 6;
        case MsgMenu: return 5;
        case MsgPick: return Msg::presetCount + 1;
        case MsgCompose: return Msg::wheelCount;
        case MsgFace: return Faces::count;
        case MsgInbox: return inbox.count ? inbox.count : 1;
        case MotionSetting: case MsgAlertSetting: return 2;
        case FaceMenu: return Faces::count;
        case GameMenu: return Games::Count+1;  // v2.4: 7 games + "Back"
        case Settings: return SCount;
        case About: return ABOUT_PAGES;
        case AutoSaverSetting: return 2;
        case PowerSetting: return cfg.devMode ? 4 : 3;
        case Gender: case MotorSetting: case SoundSetting: case ConfirmUnpair: return 2;
        case LightSetting: return sizeof brightness;
        case PairPicker: return 4;
        default: return 0;
    }
}

void tilt(int step, uint32_t now) {
    if (screen == ClockEdit) {
        adjustClock(step); wake(now);
        Serial.printf("Reo: clock adjust field=%d step=%+d\n", clockField, step);
        return;
    }
    const int n = choices();
    if (!n || (screen == PairPicker && commitVote >= 0)) return;
    cursor = (cursor+n+step)%n;
    if (screen == PairPicker) localVote = -1;
    Serial.printf("Reo: tilt step %+d cursor=%d screen=%d\n", step, cursor, (int)screen);
    lastInteract = now; wake(now);
}

void knock(uint32_t now) {
    // v2.3: diagnostic — logged at entry, so a tap in the Menu is
    // visible even when it only calls select() (which has no buzz).
    Serial.printf("Reo: knock screen=%d cursor=%d\n", (int)screen, cursor);
    if (screen == Game && view.phase != Games::Done) {
        if (view.automatic) {
            clearGame(now,true); show("Auto game stopped",now);
        } else if (active && view.phase == Games::Play) {
            const uint32_t t = hostTime(now);
            if (view.game != Games::Reaction ||
                ((host() || aligned(now)) && due(t,view.go) && !due(t,view.go+2600) &&
                 (!ownInput.knockAt || static_cast<int32_t>(ownInput.knockAt-view.go) < 0))) {
                ownInput.turn = view.turn;
                ownInput.knockAt = t;
                ++ownInput.knock;
            }
        }
        return;
    }
    select(now);
}

void shakeFinished(uint32_t now) {
    if (!awake || shakeHandled || shakePeaks < 3) return;
    if (screen == Game && active && view.phase != Games::Done) {
        if (!view.automatic && view.phase == Games::Play) {
            ownInput.turn = view.turn; ++ownInput.shake;
        }
        return;
    }
    if (screen != Home) return;
    if (peak >= 1.35f) {
        if (cfg.grudge < 65535) { ++cfg.grudge; changed(); }
        express(15,now); show("Too rough!",now); feedback(2); soundSmack();
    } else {
        if (cfg.grudge) { --cfg.grudge; changed(); }
        express(3,now); feedback(1); soundPat();
        if (!paired()) startWave(now);
    }
}

void motionTick(uint32_t now) {
    if (!imuOK) {
        if (due(now,imuRetry)) {
            imuRetry = now+3000; imuOK = initImu();
            if (imuOK) { Serial.println("Reo: IMU ready"); imuFails = 0; }
        }
        return;
    }
    if (!due(now,imuAt)) return;
    imuAt = now+10;
    uint8_t data[6];
    if (!readImu(0x3b,data,sizeof data)) {
        if (++imuFails == 8) {
            imuOK = haveGravity = false; imuRetry = now+1000;
            Serial.println("Reo: lost IMU");
            if (active || invited) clearGame(now,true);
        }
        return;
    }
    imuFails = 0;
    const float x = static_cast<int16_t>((data[0]<<8)|data[1])/4096.0f;
    const float y = static_cast<int16_t>((data[2]<<8)|data[3])/4096.0f;
    const float z = static_cast<int16_t>((data[4]<<8)|data[5])/4096.0f;
    if (!haveGravity) { gx = x; gy = y; gz = z; haveGravity = true; }
    const float dyn = magnitude(x-gx,y-gy,z-gz);
    gx += 0.075f*(x-gx); gy += 0.075f*(y-gy); gz += 0.075f*(z-gz);
    const uint32_t quietFor = now - lastMotion;   // how long it sat still before this sample
    if (dyn > 0.13f) lastMotion = now;
    ownInput.x = constrain(static_cast<int>(gx*135),-100,100);
    ownInput.y = constrain(static_cast<int>(gy*135),-100,100);
    if (screen == Game && active) {
        ownInput.turn = view.turn;
        if (view.game == Games::Tug && view.phase == Games::Play)
            ownInput.energy += constrain(static_cast<int>((dyn-0.16f)*8),0,16);
    }
    const bool playing = screen == Game && view.phase != Games::Done;
    const bool pickup = dyn > 0.24f && dyn < 0.56f;
    if (dyn > 0.24f && previousDynamic <= 0.24f)
        Serial.printf("Reo: motion dyn=%.2f\n", dyn);
    // Pocket-proof wake: a keychain in a bag moves constantly, so the screen only
    // wakes on a pick-up that follows a quiet period, at most once per 20 s, never
    // makes a sound, and can be turned off in Settings -> Motion wake.
    if (!awake && !cfg.motionWakeOff && mp().pickupWake && quietFor >= 2500 && dyn >= 0.24f && due(now,motionWakeAt)) {
        Serial.printf("Reo: wake by pick-up dyn=%.2f after %lu ms still\n", dyn, (unsigned long)quietFor);
        motionWakeAt = now + 20000;
        if (screen == Home && paired() && cfg.relation == 2) express(28,now);
        wake(now);
    } else if (awake && pickup && !hardPickup) {
        wake(now);   // already awake: a pick-up extends the lit time
        if (playing && view.automatic) {
            clearGame(now,true); show("Pickup: auto stopped",now);
        }
    }
    if (pickup) hardPickup = true;
    else if (dyn < 0.10f) hardPickup = false;

    if (shakePeaks && !due(now,shakeLast+270) && !playing &&
        awake && (screen == Home || screen == PairScan) && !shakeHandled &&
        now-shakeStart >= 3000 && shakePeaks >= 10) {
        resetPairing(); page(Menu,now); feedback(2); shakeHandled = true;
    }
    if (shakePeaks && due(now,shakeLast+270)) {
        shakeFinished(now);
        shakePeaks = 0; peak = 0; shakeHandled = false;
    }
    if (dyn > 0.49f && (previousDynamic <= 0.49f || now-pulseAt > 110)) {
        if (!shakePeaks) shakeStart = now;
        shakeLast = pulseAt = now;
        if (shakePeaks < 60000) ++shakePeaks;
        if (dyn > peak) peak = dyn;
    }
    // A short, isolated impact is a knock. Repeated motion is a shake.
    if (dyn > 0.95f && previousDynamic < 0.35f && shakePeaks <= 1 && now-lastTap > 290) {
        lastTap = now; knock(now);
    }
    previousDynamic = dyn;

    if (fabsf(gx) < 0.25f && fabsf(gy) < 0.25f) {
        tiltReady = true; tiltedAt = now;
    }
    if ((fabsf(gx) > 0.55f || fabsf(gy) > 0.55f) && due(now,tiltLogAt)) {
        tiltLogAt = now+1000;
        Serial.printf("Reo: tilt gx=%.2f gy=%.2f ready=%d\n", gx, gy, tiltReady ? 1 : 0);
    }
    if (tiltReady && gx < -0.66f && fabsf(gy) < 0.44f && now-tiltedAt > 230) {
        tiltReady = false;
        Serial.println("Reo: back by left tilt");
        retreat(now);
    } else if (tiltReady && gx > 0.66f && fabsf(gy) < 0.44f && now-tiltedAt > 230 && !playing &&
               (screen == FaceMenu || screen == MsgFace || screen == MsgPick || screen == MsgCompose)) {
        tiltReady = false;
        tilt(5,now);   // right tilt jumps five entries on the long lists
    } else if (tiltReady && fabsf(gy) > 0.43f && !playing) {
        tiltReady = false; tilt(gy > 0 ? 1 : -1,now);
    }
}

void line(unsigned y, const char *s) { oled.drawStr(1,y,s); }

void menuDraw(const char *title, const char *const *items, int n,
              const char *footer = "Tilt / knock / left back") {
    line(9,title);
    for (int i = 0; i < min(n,3); ++i) {
        const int item = (cursor+i)%n;
        oled.drawStr(1,22+12*i,i == 0 ? ">" : " ");
        oled.drawStr(11,22+12*i,items[item]);
    }
    line(62,footer);
}

void localDate(char *out, size_t n, uint32_t raw, bool full) {
    if (!raw) { snprintf(out,n,"Time needs setting"); return; }
    const time_t t = raw;
    struct tm d = {};
    gmtime_r(&t,&d);
    strftime(out,n,full ? "%Y-%m-%d %H:%M" : "%Y-%m-%d",&d);
}

void displayTick(uint32_t now) {
    if (!panelOK) return;
    if (screen == Game || screen == Invite || screen == AppPair ||
        screen == PairPicker || screen == PairScan) litAt = now;
    const bool menuScreen = screen == Menu || screen == FaceMenu ||
        screen == GameMenu || screen == Settings || screen == Gender ||
        screen == MotorSetting || screen == SoundSetting ||
        screen == LightSetting || screen == ClockPage ||
        screen == ClockEdit || screen == Battery || screen == AppPair ||
        screen == PairDay || screen == ConfirmUnpair || screen == MotionSetting ||
        screen == PowerSetting || screen == MsgAlertSetting || screen == MsgMenu ||
        screen == MsgPick || screen == MsgCompose || screen == MsgFace ||
        screen == MsgInbox || screen == MsgView || screen == MsgSending || screen == AutoSaverSetting || screen == About;
    const unsigned displayMs = menuScreen ? mp().menuMs : mp().displayMs;
    if (awake && due(now,litAt+displayMs)) {
        awake = false; oled.setPowerSave(1); return;
    }
    if (!awake || !due(now,drawAt)) return;
    drawAt = now + (due(now,lastInteract+2000) ? mp().frameMs : 105);   // full speed for 2 s after any touch / tilt, then the mode's rate
    Faces::setAnimated(mp().animate);
    oled.clearBuffer(); oled.setFont(u8g2_font_5x7_tr);
    char buf[28];
    switch (screen) {
        case Home: {
            const uint8_t face = !due(now,splashUntil) ? 0 :
                                 !due(now,moodUntil) ? mood :
                                 Battery::low() ? 4 : cfg.face;
            Faces::panda(oled,face,cfg.girl,now);
            if (inbox.unread() > 0 && ((now/600) & 1)) UiMsg::envelope(oled,115,56);
            if (chargeTracker.s == ChargeLogic::Charging && ((now/800) & 1)) UiPower::bolt(oled,2,52);
            else if (chargeTracker.s == ChargeLogic::Full) UiPower::bolt(oled,2,52);
            break;
        }
        case Menu: menuDraw("Pocket Reo",rootMenu,6,"Tilt / knock / hold 2s"); break;
        case Settings: menuDraw("Settings",settingsMenu,11); break;
        case GameMenu: menuDraw("Games",gameMenuItems,Games::Count+1,"Tilt / knock / left tilt back"); break;
        case FaceMenu:
            UiMsg::faceBrowse(oled,cursor,cfg.girl,now,"Tilt / knock to keep");
            break;
        case ClockPage:
            line(10,"Local clock"); localDate(buf,sizeof buf,nowClock(),true); line(30,buf);
            line(49,"Knock to edit"); line(62,"Left tilt to go back");
            break;
        case ClockEdit: {
            constexpr const char *fields[] = {"Year","Month","Day","Hour","Minute"};
            line(10,fields[clockField]);
            snprintf(buf,sizeof buf,"%04d-%02d-%02d %02d:%02d",editClock.tm_year+1900,
                     editClock.tm_mon+1,editClock.tm_mday,editClock.tm_hour,editClock.tm_min);
            line(31,buf); line(48,clockField == 4 ? "Tilt / knock to save" : "Tilt / knock for next");
            line(62,"Left cancels");
            break;
        }
        case MsgMenu: UiMsg::menu(oled,cursor,inbox); break;
        case MsgPick: UiMsg::pick(oled,cursor,paired()); break;
        case MsgFace: UiMsg::faceSend(oled,cursor,cfg.girl,now); break;
        case MsgCompose: UiMsg::compose(oled,cursor,composeBuf,composeLen,now); break;
        case MsgInbox: {
            Msg::Entry *e = inbox.newestMut(cursor);
            if (e && e->dir == 0 && !e->flag) { e->flag = 1; inboxChanged(); }
            UiMsg::inboxPage(oled,cursor,inbox);
            break;
        }
        case MsgView: {
            const Msg::Entry *e = inbox.newest(msgViewIndex);
            if (due(now,msgViewUntil) || !e) { screen = Home; cursor = 0; break; }
            UiMsg::view(oled,*e,cfg.girl,now);
            break;
        }
        case MsgSending: UiMsg::sending(oled,msgEngine.out.text,now); break;
        case Updating: UiPower::updateScreen(oled,otaRx.progressPct(),otaRebootAt != 0,now); break;
        case MotionSetting: {
            const char *const options[] = {"Off","On"}; menuDraw("Wake on pick-up",options,2); break;
        }
        case PowerSetting:
            UiPower::powerModes(oled,cursor,cfg.devMode ? 4 : 3,cfg.powerMode > 2 && !cfg.devMode ? 0 : cfg.powerMode,autoSaver.level != 0 && !cfg.autoSaverOff);
            break;
        case AutoSaverSetting: {
            const char *const options[] = {"On","Off"}; menuDraw("Auto saver",options,2,"Saver at 20%, deep at 10%"); break;
        }
        case About: {
            UiAbout::Info in;
            uint8_t mac[6] = {};
            esp_efuse_mac_get_default(mac);
            snprintf(in.deviceId,sizeof in.deviceId,"REO-%02X%02X%02X",mac[3],mac[4],mac[5]);
            in.firmware = REO_FW_VERSION_STR; in.hwRev = Ota::HW_REV; in.built = __DATE__;
            snprintf(in.chip,sizeof in.chip,"%s rev %u",ESP.getChipModel(),(unsigned)ESP.getChipRevision());
            in.cpuMHz = getCpuFrequencyMhz(); in.flashMB = ESP.getFlashChipSize()/1048576;
            in.heapFreeKB = ESP.getFreeHeap()/1024; in.heapTotalKB = ESP.getHeapSize()/1024;
            const esp_partition_t *run = esp_ota_get_running_partition();
            in.appKB = ESP.getSketchSize()/1024; in.slotKB = run ? run->size/1024 : 0;
            in.slot = run && run->subtype == ESP_PARTITION_SUBTYPE_APP_OTA_1 ? 'B' : 'A';
            in.messages = inbox.count;
            in.batteryPct = ChargeLogic::displayPercent(chargeTracker.s,Battery::volts()); in.volts = Battery::volts();
            in.chargeText = chargeTracker.s == ChargeLogic::Charging ? "Charging" :
                            chargeTracker.s == ChargeLogic::Full ? "Fully charged" : "Not charging";
            in.modeName = mp().name; in.modeAuto = autoSaver.level != 0 && !cfg.autoSaverOff && curMode() != static_cast<PowerModes::Mode>(cfg.powerMode);
            in.uptimeS = millis()/1000;
            in.paired = paired(); in.relation = relations[cfg.relation]; in.wins = cfg.wins; in.losses = cfg.losses;
            if (cfg.pairingDate) localDate(in.since,sizeof in.since,cfg.pairingDate,false);
            in.devMode = cfg.devMode; in.devKey = devKeyEnrolled;
            UiAbout::page(oled,cursor,in);
            break;
        }
        case MsgAlertSetting: {
            const char *const options[] = {"Sound + buzz","Quiet"}; menuDraw("Msg alerts",options,2); break;
        }
        case Battery: {
            // FIXED: real measured battery, via GPIO 2 + 100k/100k divider.
            line(10,"Battery");
            if (cfg.devMode) oled.drawStr(104,10,"DEV");
            snprintf(buf,sizeof buf,"%s%u%%  %.2f V",chargeTracker.s == ChargeLogic::Charging ? "~" : "",
                     ChargeLogic::displayPercent(chargeTracker.s,Battery::volts()),Battery::volts());
            line(31,buf);
            line(46,chargeTracker.s == ChargeLogic::Charging ? "Charging..." :
                    chargeTracker.s == ChargeLogic::Full ? "Fully charged" :
                    Battery::low() ? "Low! Charge soon" : "OK");
            snprintf(buf,sizeof buf,"Mode: %s%s",mp().name,
                     autoSaver.level != 0 && !cfg.autoSaverOff && curMode() != static_cast<PowerModes::Mode>(cfg.powerMode) ? " (auto)" : "");
            line(61,buf);
            break;
        }
        case Gender: {
            const char *const options[] = {"Boy","Girl"}; menuDraw("Gender",options,2); break;
        }
        case MotorSetting: {
            const char *const options[] = {"Off","On"}; menuDraw("Vibration",options,2); break;
        }
        case SoundSetting: {
            const char *const options[] = {"Off","On"}; menuDraw("Sound",options,2); break;
        }
        case LightSetting: {
            const char *const options[] = {"1 Dim","2 Low","3 Medium","4 High","5 Max"};
            menuDraw("Brightness",options,5); break;
        }
        case ConfirmUnpair: {
            const char *const options[] = {"Keep peer","Unpair"};
            menuDraw("Remove pairing?",options,2); break;
        }
        case AppPair:
            line(10,"App Pair: Pocket Reo"); line(23,"Enter on your phone:");
            snprintf(buf,sizeof buf,"%06lu",static_cast<unsigned long>(passkey)); line(39,buf);
            line(61,"Knock to close");
            break;
        case PairDay:
            line(10,paired() ? relations[cfg.relation] : "No peer");
            if (paired()) {
                localDate(buf,sizeof buf,cfg.pairingDate,false);
                line(26,cfg.pairingDate ? buf : "Pair date not known");
            }
            snprintf(buf,sizeof buf,"W %lu / L %lu",static_cast<unsigned long>(cfg.wins),
                     static_cast<unsigned long>(cfg.losses)); line(43,buf);
            if (cfg.relPending) line(59,"Relationship pending");
            break;
        case PairScan:
            line(10,"Looking for a Reo");
            line(30,"Both: gentle shake");
            line(62,"Left tilt cancels");
            break;
        case PairPicker:
            line(9,"FOUND! Choose alike");
            line(24,relations[cursor]);
            snprintf(buf,sizeof buf,"You:%s",localVote < 0 ? "-" : relations[localVote]); line(37,buf);
            snprintf(buf,sizeof buf,"Peer:%s",peerVote < 0 ? "-" : relations[peerVote]); line(49,buf);
            line(62,commitVote >= 0 ? "Saving agreement..." : "Tilt / knock to agree");
            break;
        case Invite:
            line(10,"Game invitation"); line(28,Games::names[selectedGame]);
            line(47,"Knock: join"); line(61,"Left tilt: decline");
            break;
        case Game: Games::draw(oled,view,player(),hostTime(now),cfg.relation == 3); break;
    }
    if (notice && !due(now,noticeUntil) && screen != AppPair && screen != PairPicker &&
        screen != Home) {
        oled.setDrawColor(0); oled.drawBox(0,53,128,11);
        oled.setDrawColor(1); line(62,notice);
    }
    oled.sendBuffer();
}

bool configLoaded = false;
void loadConfig() {
    if (configLoaded) return;   // the sleep listen path may already have loaded it
    configLoaded = true;
    flashOK = prefs.begin("pocket-reo",false);
    if (!flashOK) { Serial.println("Reo: Preferences unavailable"); return; }
    findOff = prefs.getUChar("findoff",0) != 0;   // Find my Reo keys live outside Config (its layout is unchanged)
    phoneKnown = prefs.getUChar("phone",0) != 0;
    if (!prefs.isKey("config")) return;
    Config saved;
    if (prefs.getBytesLength("config") != sizeof saved ||
        prefs.getBytes("config",&saved,sizeof saved) != sizeof saved) {
        Serial.println("Reo: flash record has a different size; starting fresh"); return;
    }
    const uint16_t want = saved.crc;
    saved.crc = 0;
    if (crc16(reinterpret_cast<const uint8_t *>(&saved), sizeof saved) != want) {
        Serial.println("Reo: flash record failed its CRC; starting fresh"); return;
    }
    saved.crc = want;
    if (saved.version != VERSION || saved.face >= Faces::count ||
        saved.light >= sizeof brightness || saved.relation > 3 ||
        saved.girl > 1 || saved.vibration > 1 || saved.relWriter > 1 ||
        saved.pendingWinner > 2 || saved.sound > 1 || saved.motionWakeOff > 1 ||
        saved.powerMode > 3 || saved.msgQuiet > 1 || saved.devMode > 1 || saved.autoSaverOff > 1) {
        Serial.println("Reo: ignoring invalid config record"); return;
    }
    cfg = saved;
}

void startRadio(bool rssi = true) {
    if (radioOK) return;   // already up (the sleep listen path starts it first)
    if (!radioQueue) radioQueue = xQueueCreate(18,sizeof(Reception));
    if (!signalQueue) signalQueue = xQueueCreate(16,sizeof(Signal));
    WiFi.persistent(false);
    WiFi.mode(WIFI_STA);
    WiFi.setAutoReconnect(false);
    WiFi.disconnect(false,false);
    WiFi.setSleep(false);
    if (!radioQueue || esp_wifi_get_mac(WIFI_IF_STA,myMac) != ESP_OK ||
        esp_wifi_set_channel(REO_CHANNEL,WIFI_SECOND_CHAN_NONE) != ESP_OK ||
        esp_now_init() != ESP_OK || esp_now_register_recv_cb(receiveRadio) != ESP_OK ||
        !addPeer(broadcast)) {
        Serial.println("Reo: ESP-NOW unavailable; local mode"); return;
    }
    radioOK = true;
    if (paired() && !addPeer(cfg.peer)) Serial.println("Reo: could not register saved peer");
    if (!rssi) return;
    wifi_promiscuous_filter_t filter = {};
    filter.filter_mask = WIFI_PROMIS_FILTER_MASK_MGMT;
    if (!signalQueue || esp_wifi_set_promiscuous_filter(&filter) != ESP_OK ||
        esp_wifi_set_promiscuous_rx_cb(receiveSignal) != ESP_OK ||
        esp_wifi_set_promiscuous(true) != ESP_OK)
        Serial.println("Reo: RSSI unavailable; auto games disabled");
}

// ---------------------------------------------------------------- power saver
// Saver mode (default): once the screen has been off for REO_SLEEP_AFTER_MS the chip enters deep
// sleep and wakes (a) at once when the touch pad is pressed, and (b) every REO_LISTEN_PERIOD_S for
// a ~0.5 s "peek": check for a pick-up, and, if paired, listen for a message. A sender repeats a
// message for REO_MSG_BURST_MS (longer than one sleep period), so a napping pet still hears it.
// Deep sleep restarts the program, so setup() handles the peek first (see fastListen()).
RTC_DATA_ATTR float rtcG[3] = {0,0,0};
RTC_DATA_ATTR uint8_t rtcHaveG = 0, rtcMoving = 0, rtcMoveCycles = 0;
RTC_DATA_ATTR uint32_t rtcCycles = 0;
RTC_DATA_ATTR uint16_t rtcBeaconAccumS = 0;   // seconds slept since the last find beacon
RTC_DATA_ATTR uint8_t rtcUsbPrev = 0;   // was USB present at the last peek? (a new plug-in wakes the pet)

uint32_t powerDownAt = 0, swLowSince = 0, lastBattMeasure = 0;



// A pick-up while asleep = a short burst of motion that then HOLDS STILL (looking at the pet).
// Continuous motion (walking, a bag) never qualifies, so a pocket does not wake the screen.
bool pickupWhileAsleep() {
    uint8_t d6[6];
    if (!readImu(0x3b,d6,sizeof d6)) return false;
    const float g[3] = {
        static_cast<int16_t>((d6[0]<<8)|d6[1])/4096.0f,
        static_cast<int16_t>((d6[2]<<8)|d6[3])/4096.0f,
        static_cast<int16_t>((d6[4]<<8)|d6[5])/4096.0f};
    bool wakeNow = false;
    if (rtcHaveG) {
        const float delta = magnitude(g[0]-rtcG[0],g[1]-rtcG[1],g[2]-rtcG[2]);
        if (delta > REO_WAKE_MOTION_G) { rtcMoving = 1; if (rtcMoveCycles < 255) ++rtcMoveCycles; }
        else if (rtcMoving && delta < 0.08f) { wakeNow = rtcMoveCycles <= 3; rtcMoving = 0; rtcMoveCycles = 0; }
    }
    memcpy(rtcG,g,sizeof rtcG); rtcHaveG = 1;
    return wakeNow;
}

[[noreturn]] void goToSleep(bool fromRunning) {
    if (fromRunning) {
        saveConfig(); saveInbox(true);
        if (haveGravity) { rtcG[0] = gx; rtcG[1] = gy; rtcG[2] = gz; rtcHaveG = 1; rtcMoving = 0; rtcMoveCycles = 0; }
        // MPU6050 accelerometer-only low-power cycle mode at 1.25 Hz (PWR_MGMT_1 = 0x28, PWR_MGMT_2 = 0x07)
        writeImu(0x6b,0x28); writeImu(0x6c,0x07);
        if (panelOK) oled.setPowerSave(1);
    }
    if (radioOK) esp_wifi_stop();
    digitalWrite(REO_MOTOR_PIN,LOW); digitalWrite(REO_BUZZER_PIN,LOW);
    gpio_hold_en(static_cast<gpio_num_t>(REO_MOTOR_PIN));     // keep both transistor bases LOW while asleep
    gpio_hold_en(static_cast<gpio_num_t>(REO_BUZZER_PIN));
    gpio_deep_sleep_hold_en();
    gpio_pulldown_en(static_cast<gpio_num_t>(REO_TOUCH_PIN));
    esp_deep_sleep_enable_gpio_wakeup(1ULL << REO_TOUCH_PIN, ESP_GPIO_WAKEUP_GPIO_HIGH);
    esp_sleep_enable_timer_wakeup(static_cast<uint64_t>(mp().periodS ? mp().periodS : 6) * 1000000ULL);
    esp_deep_sleep_start();
}

#ifndef REO_HARD_SWITCH
// OFF behaves like a switched-off phone: the pet stays in deep sleep and ignores touch. Only the slide
// switch (ON) and, if nothing is plugged in, a USB plug-in wake it. With USB present it wakes every
// REO_OFF_WATCH_S to notice the cable being removed (the wake mask holds one polarity, so a falling
// VBUS cannot wake it). Drain while OFF is NOT zero: roughly the board's sleeping floor (see docs).
[[noreturn]] void goToOffSleep(bool usb) {
    Wire.begin(REO_SDA_PIN,REO_SCL_PIN);
    writeImu(0x6b,0x40);                                       // MPU6050 full sleep
    if (radioOK) esp_wifi_stop();
    digitalWrite(REO_MOTOR_PIN,LOW); digitalWrite(REO_BUZZER_PIN,LOW);
    gpio_hold_en(static_cast<gpio_num_t>(REO_MOTOR_PIN));
    gpio_hold_en(static_cast<gpio_num_t>(REO_BUZZER_PIN));
    gpio_deep_sleep_hold_en();
    rtcUsbPrev = usb ? 1 : 0;
    if (usb) {
        esp_deep_sleep_enable_gpio_wakeup(1ULL << REO_SWITCH_PIN, ESP_GPIO_WAKEUP_GPIO_HIGH);
        esp_sleep_enable_timer_wakeup(static_cast<uint64_t>(REO_OFF_WATCH_S) * 1000000ULL);
    } else {
        esp_deep_sleep_enable_gpio_wakeup((1ULL << REO_SWITCH_PIN) | (1ULL << REO_VBUS_PIN), ESP_GPIO_WAKEUP_GPIO_HIGH);
    }
    esp_deep_sleep_start();
}

// Shown for a few seconds when USB is plugged into a switched-OFF pet.
void showOffChargeScreen() {
    Battery::begin();
    Battery::primeFromBoot();
    Wire.begin(REO_SDA_PIN,REO_SCL_PIN);
    Wire.setTimeOut(12);
    delay(20);
    Wire.beginTransmission(REO_DISPLAY_ADDR);
    if (Wire.endTransmission() != 0) return;                  // no screen fitted: nothing to show
    oled.setI2CAddress(REO_DISPLAY_ADDR<<1);
    oled.setBusClock(400000);
    oled.begin();
    oled.setContrast(brightness[cfg.light]);
    ChargeLogic::Tracker t;
    for (int i = 0; i < 3; ++i) t.update(true,Battery::volts());
    const int pct = ChargeLogic::displayPercent(t.s,Battery::volts());
    const uint32_t t0 = millis();
    while (millis() - t0 < REO_OFF_CHARGE_SCREEN_MS) {
        oled.clearBuffer();
        UiPower::chargeScreen(oled,pct,t.s,millis()-t0);
        oled.sendBuffer();
        delay(100);
        if (!digitalRead(REO_VBUS_PIN)) break;                // cable pulled
    }
    oled.setPowerSave(1);
}

[[noreturn]] void bootOff(esp_sleep_wakeup_cause_t cause) {
    const bool usb = stableLevel(REO_VBUS_PIN);
    if (usb && cause != ESP_SLEEP_WAKEUP_TIMER) { loadConfig(); showOffChargeScreen(); }
    goToOffSleep(usb);
}
#endif

// The ~0.5 s peek after a timer wake. Returns true if the pet should finish booting normally
// (a message arrived, or it was picked up); false means go straight back to sleep.
bool fastListenPeek();
bool beaconWhileAsleep();
bool fastListen() { return fastListenPeek() || beaconWhileAsleep(); }

bool fastListenPeek() {
    ++rtcCycles;
#ifndef REO_HARD_SWITCH
    const bool usb = usbPresent();
    const bool plugged = usb && !rtcUsbPrev;
    rtcUsbPrev = usb ? 1 : 0;
    if (plugged) return true;          // charger just plugged in: wake and show it
#endif
    Wire.begin(REO_SDA_PIN,REO_SCL_PIN);
    Wire.setTimeOut(12);
    loadConfig();
    if (curMode() == PowerModes::AlwaysOn) return true;
    if (rtcCycles % 30 == 0) {                         // re-read the battery now and then so the auto saver can react while asleep
        Battery::begin();
        const float v = Battery::readOnce();
        if (v > 0) { autoSaver.update(usbPresent(),BatteryLogic::percentFromVolts(v)); rtcAutoLevel = autoSaver.level; }
    }
    const bool picked = pickupWhileAsleep();
    if (picked && !cfg.motionWakeOff && mp().pickupWake) return true;
    if (!paired()) return false;
    startRadio(false);
    if (!radioOK) return false;
    const uint32_t t0 = millis();
    Reception r;
    while (millis()-t0 < REO_LISTEN_WINDOW_MS) {
        if (xQueueReceive(radioQueue,&r,pdMS_TO_TICKS(10)) == pdTRUE &&
            r.p.kind == MsgData && same(r.mac,cfg.peer) && r.p.link == cfg.link) {
            xQueueSendToFront(radioQueue,&r,0);   // hand it to the normal boot, which acks and stores it
            return true;
        }
    }
    return false;
}

// Find beacon from the deep-sleep peek path: every Find::periodS() of sleep, advertise for Find::WINDOW_MS. If the
// owner's phone connects and asks for a ring within Find::HOLD_MS, finish booting (loop() rings); otherwise sleep on.
bool beaconWhileAsleep() {
    if (findOff || !phoneKnown) return false;
    if (!Find::dueAfterSleep(rtcBeaconAccumS,mp().periodS ? mp().periodS : 6,curMode())) return false;
    Battery::begin();
    const float v = Battery::readOnce();
    const uint8_t pct = v > 0 ? BatteryLogic::percentFromVolts(v) : 0;
    bleInit();
    setAdvFind(pct,(usbPresent() ? Find::Charging : 0) | (pct && pct <= 20 ? Find::LowBattery : 0));
    findAdv = true;
    NimBLEDevice::getAdvertising()->start();
    const uint32_t t0 = millis();
    while (millis() - t0 < Find::WINDOW_MS && findHandle == 0xffff) delay(10);
    if (findHandle == 0xffff) NimBLEDevice::getAdvertising()->stop();
    findAdv = false;
    if (findHandle == 0xffff) return false;
    const uint32_t t1 = millis();                       // the owner's phone connected: does it want a ring?
    while (millis() - t1 < Find::HOLD_MS && !ringReqS && findHandle != 0xffff) delay(10);
    if (ringReqS) return true;
    const uint16_t fh = findHandle;
    if (fh != 0xffff) bleServer->disconnect(fh);
    return false;
}

bool canSleep(uint32_t now) {
#ifdef REO_NO_SLEEP
    (void)now; return false;
#else
    return curMode() != PowerModes::AlwaysOn && !awake && due(now,litAt+mp().sleepAfterMs) &&
           !active && !invited && !appWindow && !wave && !msgEngine.out.active &&
           !findAdv && findHandle == 0xffff && !ringUntil &&
           !motorOn && !pulses && !soundPlaying && !soundCount && !Battery::bursting &&
           digitalRead(REO_TOUCH_PIN) == LOW;
#endif
}
}

void setup() {
    setCpuFrequencyMhz(80);   // Wi-Fi/BLE need >= 80 MHz; halves CPU current vs 160
#ifndef REO_NO_SLEEP
    const esp_sleep_wakeup_cause_t wakeCause = esp_sleep_get_wakeup_cause();
    autoSaver.level = rtcAutoLevel;                 // 0 after a power-on reset
#ifndef REO_HARD_SWITCH
    pinMode(REO_SWITCH_PIN,INPUT_PULLDOWN);
    pinMode(REO_VBUS_PIN,INPUT);
    if (!stableLevel(REO_SWITCH_PIN)) bootOff(wakeCause);   // OFF: never boot (charge screen if USB is in)
#endif
    if (wakeCause == ESP_SLEEP_WAKEUP_TIMER && !fastListen()) goToSleep(false);   // nothing to do: back to sleep
#else
    const esp_sleep_wakeup_cause_t wakeCause = ESP_SLEEP_WAKEUP_UNDEFINED;
#endif
    // Fully awake from here on: release the pins that were held LOW through deep sleep.
    gpio_deep_sleep_hold_dis();
    gpio_hold_dis(static_cast<gpio_num_t>(REO_MOTOR_PIN));
    gpio_hold_dis(static_cast<gpio_num_t>(REO_BUZZER_PIN));
    pinMode(REO_MOTOR_PIN,OUTPUT);
    digitalWrite(REO_MOTOR_PIN,LOW);
    pinMode(REO_BUZZER_PIN,OUTPUT);
    digitalWrite(REO_BUZZER_PIN,LOW);
    ledcSetup(REO_SOUND_CHANNEL,1000,8);
    ledcAttachPin(REO_BUZZER_PIN,REO_SOUND_CHANNEL);
    ledcWrite(REO_SOUND_CHANNEL,0);
    pinMode(REO_TOUCH_PIN, INPUT_PULLDOWN);
    Battery::begin();
    Battery::primeFromBoot();
    autoSaver.update(usbPresent(),Battery::pct());
    rtcAutoLevel = autoSaver.level;
    Serial.begin(115200);
    Serial.printf("Reo: boot v" REO_FW_VERSION_STR ", battery %.2f V (%u%%), touch GPIO%d, I2C GPIO%d/%d, battery GPIO%d\n",
                  Battery::volts(),Battery::pct(),REO_TOUCH_PIN,REO_SDA_PIN,REO_SCL_PIN,REO_BATTERY_PIN);
    if (wakeCause != ESP_SLEEP_WAKEUP_UNDEFINED)
        Serial.printf("Reo: woke from deep sleep (cause %d, %lu listen cycles so far)\n",(int)wakeCause,(unsigned long)rtcCycles);
    loadConfig();
    loadInbox();
    otaMux = xSemaphoreCreateMutex();
    if (flashOK && prefs.isKey("devkey") && prefs.getBytesLength("devkey") == sizeof devKey &&
        prefs.getBytes("devkey",devKey,sizeof devKey) == sizeof devKey) devKeyEnrolled = true;
    appQueue = xQueueCreate(5,sizeof(AppWrite));
    if (!Wire.begin(REO_SDA_PIN,REO_SCL_PIN)) Serial.println("Reo: I2C start failed");
    Wire.setTimeOut(12);
    delay(100);
    for (int attempt = 0; attempt < 3 && !panelOK; ++attempt) {
        Wire.beginTransmission(REO_DISPLAY_ADDR);
        panelOK = Wire.endTransmission() == 0;
        if (!panelOK) delay(100);
    }
    if (panelOK) {
        oled.setI2CAddress(REO_DISPLAY_ADDR<<1);
        oled.setBusClock(400000);
        oled.begin();
        applyContrast();
        splashUntil = millis() + 1600;   // boot face is drawn by displayTick(); nothing blocks
    } else {
        dbg("Reo: no OLED at 0x3C");
    }
    pinMode(REO_MOTION_PIN,INPUT);
    imuOK = initImu();
    if (!imuOK) Serial.println("Reo: no IMU at 0x68; will retry");
    startRadio();
    const uint32_t now = millis();
    litAt = lastMotion = lastInteract = now;
    nextAuto = now+30000;
    esp_task_wdt_init(10,true);   // reboot if loop() ever stalls > 10 s
    esp_task_wdt_add(nullptr);
    Serial.printf("Reo: OLED %s, IMU %s, peer %s, time needs setting\n",
                  panelOK ? "OK" : "missing",imuOK ? "OK" : "missing",
                  paired() ? "saved" : "none");
}

void loop() {
    esp_task_wdt_reset();
    const uint32_t now = millis();
#ifndef REO_HARD_SWITCH
    if (!powerDownAt) {
        if (!switchOn()) {
            if (!swLowSince) swLowSince = now;
            else if (now - swLowSince >= 80 && !otaBusy() && !otaRebootAt) {   // debounced OFF: say goodbye, then power down
                Serial.println("Reo: slide switch OFF -> powering down");
                powerDownAt = now + 1200;
                express(1,now);                                   // sleepy face
            }
        } else swLowSince = 0;
    } else if (due(now,powerDownAt)) {
        if (switchOn()) { powerDownAt = 0; swLowSince = 0; }      // flipped back in time: stay on
        else { saveConfig(); saveInbox(true); if (panelOK) oled.setPowerSave(1); goToOffSleep(usbPresent()); }
    }
#endif
    if (Battery::measurements != lastBattMeasure) {
        lastBattMeasure = Battery::measurements;
        chargeTracker.update(usbPresent(),Battery::volts());
        autoSaver.update(usbPresent(),Battery::pct());
        rtcAutoLevel = autoSaver.level;
        if (autoSaver.level) Serial.printf("Reo: auto saver level %u (battery %u%%)\n",autoSaver.level,Battery::pct());
    }
    {   // keep the screen brightness in step with the power mode
        static uint8_t lastIdx = 255;
        const uint8_t idx = PowerModes::brightnessIndex(cfg.light,curMode());
        if (idx != lastIdx) { lastIdx = idx; applyContrast(); }
    }
    if (!panelOK && due(now, panelRetryAt)) {
        panelRetryAt = now + 3000;
        Wire.beginTransmission(REO_DISPLAY_ADDR);
        if (Wire.endTransmission() == 0) {
            panelOK = true;
            oled.setI2CAddress(REO_DISPLAY_ADDR<<1);
            oled.setBusClock(400000);
            oled.begin();
            applyContrast();
            splashUntil = millis() + 1600;
            dbg("Reo: OLED found on retry");
            litAt = now;
        }
    }
    // Heartbeat every 5 s on Serial (UART0). If these lines appear,
    // loop() is running — the program is alive and only the screen (or
    // its wiring) is at fault. If they never appear, setup() itself
    // stalled before loop().
    if (due(now, aliveAt)) {
        aliveAt = now + 5000;
        Serial.printf("Reo: alive awake=%d panel=%d imu=%d batt=%u%% (%.2f V) touch=%d touchHigh=%lu\n",
                      awake, panelOK, imuOK, Battery::pct(), Battery::volts(),
                      digitalRead(REO_TOUCH_PIN) == HIGH ? 1 : 0,
                      (unsigned long)touchHighSamples);
    }
    touchTick(now);
    Battery::tick(now);
    if (Battery::newLowFlag) { Serial.println("Reo: battery low!"); soundLowBattery(); }
    motionTick(now);
    radioTick(now);
    appTick(now);
    findTick(now);
    gameTick(now);
    msgTick(now);
    otaTick(now);
    motorTick(now);
    soundTick(now);
    displayTick(now);
    if (dirty && now-dirtyAt >= 2500) saveConfig();
    saveInbox();
    if (canSleep(now)) {
        Serial.println("Reo: entering deep sleep (touch or a message wakes it)");
        Serial.flush();
        goToSleep(true);
    }
    delay(1);
}
