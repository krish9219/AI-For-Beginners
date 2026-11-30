#pragma once
#include <stdint.h>

// ---------------------------------------------------------------------------
// Pocket Reo v3.0 pin map (ESP32-C3 SuperMini)
//
//   GPIO 6   OLED SDA + MPU6050 SDA   (shared I2C bus: OLED 0x3C, MPU 0x68)
//   GPIO 7   OLED SCL + MPU6050 SCL
//   GPIO 0   battery divider midpoint (ADC1_CH0, no boot role)
//   GPIO 3   MPU6050 INT              (reserved; the firmware polls)
//   GPIO 4   TTP223 touch OUT         (RTC pin: can wake from deep sleep)
//   GPIO 5   buzzer, THROUGH a 2N2222 + 1k (never direct from the pin)
//   GPIO 10  vibration motor, THROUGH a 2N2222 + 1k + 1N4148 flyback
//   GPIO 1   free
//   GPIO 2   LEAVE UNCONNECTED (strapping pin, no internal pull-up)
//   GPIO 8/9 strapping / BOOT: leave alone (10k pull-up on GPIO 8)
//
// Why the change from v2.9 (I2C on 0/1, battery on 2): GPIO 2 is a strapping
// pin that must read HIGH at reset, and the divider held it at 1.5-2.1 V.
// I2C can run on any pin pair through the GPIO matrix, so it moves to the
// free GPIO 6/7 and the battery divider takes ADC1 pin GPIO 0 instead.
// Build with -DREO_PINS_LEGACY to keep the v2.9 wiring.
// ---------------------------------------------------------------------------
#ifdef REO_PINS_LEGACY
  #define REO_SDA_PIN 0
  #define REO_SCL_PIN 1
  #define REO_BATTERY_PIN 2
#else
  #define REO_SDA_PIN 6
  #define REO_SCL_PIN 7
  #define REO_BATTERY_PIN 0
#endif
#define REO_MOTION_PIN 3   // MPU6050 INT: unused (the firmware polls). v3.1 soft power reuses GPIO 3 for the slide switch
#define REO_TOUCH_PIN 4
#define REO_BUZZER_PIN 5
#define REO_MOTOR_PIN 10

// ---- v3.1 soft power switch (phone-like OFF) -------------------------------
// The slide switch no longer cuts the pet's power. It is READ by the firmware: OFF never boots,
// so charging with the switch OFF behaves like a switched-off phone (charge screen, no boot).
//   GPIO 3  slide switch: 100 kOhm to GND, switch connects it to 3V3.  HIGH = ON
//   GPIO 1  USB 5 V sense: TP4056 IN+ -- 100 kOhm -- GPIO 1 -- 180 kOhm -- GND.  HIGH = USB present
// Build with -DREO_HARD_SWITCH for the v3.0 wiring (switch in series with TP4056 OUT+, no sensing).
#ifndef REO_HARD_SWITCH
  #define REO_SWITCH_PIN 3
  #define REO_VBUS_PIN 1
#endif
constexpr float REO_CHARGE_OFFSET_V = 0.08f;   // [assumption] battery reads this much high while charging
constexpr float REO_FULL_V = 4.17f;            // at/above this for 3 readings, with USB: "Full"
constexpr float REO_FULL_CLEAR_V = 4.10f;
constexpr uint32_t REO_OFF_CHARGE_SCREEN_MS = 8000;   // how long the OFF + USB charge screen is shown
constexpr uint32_t REO_OFF_WATCH_S = 20;       // OFF + USB: wake this often to notice unplugging

// ---- battery --------------------------------------------------------------
// BAT+ (after the slide switch) -- 100k -- GPIO0 -- 100k -- GND. Halves the
// voltage: 4.2 V -> 2.1 V at the pin. Put a 100 nF ceramic from GPIO0 to GND.
// The pin is read with analogReadMilliVolts(), which applies the chip's
// factory ADC calibration (the raw 12-bit value is NOT 0..3.3 V).
constexpr float REO_BATT_DIVIDER = 2.0f;
constexpr float REO_BATT_LOW_V = 3.50f;        // low-battery face + beeps
constexpr float REO_BATT_LOW_CLEAR_V = 3.65f;  // hysteresis: clears above this
constexpr float REO_BATT_OUTLIER_V = 0.35f;    // one-tick jump larger than this is rejected
constexpr float REO_BATT_RELOCK_V = 0.12f;     // two rejected reads this close = a real move
constexpr uint8_t REO_BATT_DEADBAND_PCT = 3;   // shown % moves only on a real change
constexpr uint32_t REO_BATT_PERIOD_MS = 5000;

// ---- I2C addresses (uint8_t on purpose: Wire overloads are ambiguous) -----
constexpr uint8_t REO_DISPLAY_ADDR = 0x3C;
constexpr uint8_t REO_MOTION_ADDR = 0x68;

// ---- radio / timing -------------------------------------------------------
constexpr unsigned REO_CHANNEL = 6;
constexpr unsigned REO_DISPLAY_MS = 10000;       // Home sleeps after this
constexpr unsigned REO_MENU_DISPLAY_MS = 45000;  // menu screens stay lit longer
constexpr unsigned REO_AUTO_MS = 28000;
constexpr uint32_t REO_MENU_HOLD_MS = 2000;      // hold to open Menu / go back

// ---- power saver (deep-sleep duty cycle) ----------------------------------
constexpr uint32_t REO_SLEEP_AFTER_MS = 10000;   // idle time with screen off before sleeping
// The peek period now comes from the power mode (src/power_modes.h): 3 s Normal, 6 s Battery saver, 20 s Deep saver.
constexpr uint32_t REO_DEEP_PERIOD_S = 20;       // the longest period (Deep saver)
constexpr uint32_t REO_LISTEN_WINDOW_MS = 220;   // radio listen window per wake
// A sender cannot know which mode the other pet is in, so it keeps trying longer than the LONGEST period. It stops at the first ack,
// so Normal / Saver peers answer within 3-6 s; only an unreachable peer costs the full time.
constexpr uint32_t REO_MSG_BURST_MS = REO_DEEP_PERIOD_S * 1000 + 1600;
constexpr float REO_WAKE_MOTION_G = 0.25f;       // pickup threshold seen at a listen wake

// ---- firmware identity (compared by the OTA updater) -----------------------
constexpr uint32_t REO_FW_VERSION = 0x00030200;   // 0x00MMmmpp = 3.2.0 (app protocol)
#define REO_FW_VERSION_STR "3.2.0"

constexpr char REO_OTA_SERVICE[] = "da7e1300-4ee7-49b0-a913-29a94b245e10";
constexpr char REO_OTA_CTRL[]    = "da7e1301-4ee7-49b0-a913-29a94b245e10";   // write: BEGIN/END/ABORT, notify: status
constexpr char REO_OTA_DATA[]    = "da7e1302-4ee7-49b0-a913-29a94b245e10";   // write (no response): seq + payload
constexpr char REO_OTA_INFO[]    = "da7e1303-4ee7-49b0-a913-29a94b245e10";   // read: version, battery, charger, flags
constexpr char REO_OTA_DEV[]     = "da7e1304-4ee7-49b0-a913-29a94b245e10";   // write: developer mode + developer key

constexpr char REO_SETTINGS_SERVICE[] = "da7e1200-4ee7-49b0-a913-29a94b245e10";
constexpr char REO_SETTINGS_VALUE[]   = "da7e1201-4ee7-49b0-a913-29a94b245e10";
// v3.2 app protocol (Reo One app). See docs/APP_PROTOCOL.md.
constexpr char REO_SETTINGS_EXT[]     = "da7e1202-4ee7-49b0-a913-29a94b245e10";   // read: live status · write: power/sound/alert settings
constexpr char REO_SETTINGS_MSG[]     = "da7e1203-4ee7-49b0-a913-29a94b245e10";   // read: one inbox entry · write: select/send/mark read · notify: inbox events
