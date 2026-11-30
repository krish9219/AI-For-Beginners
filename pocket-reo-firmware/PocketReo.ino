// Pocket Reo v1.1 — FIXED sketch (29 Nov 2026)
//
// This .ino is intentionally almost empty. The whole program lives in
// src/main.cpp, and Arduino IDE compiles the src/ folder automatically.
// Do NOT paste the program into this file: the Arduino IDE's prototype
// generator inserts function prototypes before the struct definitions
// (Packet, AppFrame, ...) and the build then fails with
// "'Packet' has not been declared". Keeping the code in src/main.cpp
// (plain C++, no prototype generation) is what makes it compile.
// Tinkered's original mistake was different: its own builder compiled
// this .ino alone and ignored src/ entirely, so setup()/loop() were
// missing. In the real Arduino IDE, src/ IS compiled — see README.md.
#include <Arduino.h>
