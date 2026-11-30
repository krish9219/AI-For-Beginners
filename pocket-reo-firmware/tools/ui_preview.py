#!/usr/bin/env python3
"""Renders /tmp/reo_host/ui.bin (from host/ui_host) into a labelled PNG sheet."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from PIL import Image, ImageDraw
import reo_faces_v4 as v4
raw = open(sys.argv[1] if len(sys.argv) > 1 else "/tmp/reo_host/ui.bin", "rb").read()
names = ["Messages menu", "Quick list (top)", "Quick list (wraps to Back)", "Send my face: Cool", "Send my face: Love (girl)",
         "Compose: empty", "Compose: typing", "Compose: at SEND", "Compose: full line", "Inbox: face from Reo",
         "Inbox: text from Reo", "Inbox: sent, not delivered", "Inbox: sent, delivered", "Inbox: empty", "Popup: text",
         "Popup: face (boy)", "Popup: face (girl)", "Sending", "Sending (long)", "Home + unread (boy)",
         "Home + unread (girl)", "Menu, no mail", "OFF+USB: charging, 0 %", "OFF+USB: charging, 37 %", "OFF+USB: pulse phase", "OFF+USB: charging, 88 %", "OFF+USB: fully charged", "Updating firmware", "Update installed", "About 1: what it is", "About 2: device", "About 3: hardware", "About 4: memory", "About 5: status", "About 6: pairing", "About 7: legal / dev", "About 6: not paired", "Power: Normal", "Power: Battery saver", "Power: Deep (auto)", "Power: Always on (dev)"]
n = len(raw) // 1024; s = 3; pad = 14; lab = 30; cols = 4; rows = (n + cols - 1) // cols
S = Image.new("RGB", (cols * (128 * s + pad) + pad, 60 + rows * (64 * s + lab + pad) + pad), (24, 26, 32))
d = ImageDraw.Draw(S)
d.text((pad, 16), "Pocket Reo v3.0 - message screens (drawn by the firmware's own ui_msg.h)", fill=(235, 235, 240), font=v4.font(26))
for k in range(n):
    img = Image.new("1", (128, 64), 0); p = img.load()
    for page in range(8):
        for x in range(128):
            b = raw[k * 1024 + page * 128 + x]
            for bit in range(8):
                if b >> bit & 1: p[x, page * 8 + bit] = 1
    x = pad + (k % cols) * (128 * s + pad); y = 60 + (k // cols) * (64 * s + lab + pad)
    S.paste(v4.oled(img, s), (x, y)); d.text((x + 2, y + 64 * s + 6), names[k] if k < len(names) else str(k), fill=(200, 205, 215), font=v4.font(20))
out = sys.argv[2] if len(sys.argv) > 2 else "/tmp/reo_host/ui_sheet.png"
S.save(out); print(out, S.size)
