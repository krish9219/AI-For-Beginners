#!/usr/bin/env python3
"""Pocket Reo cost + selling-price model (India, INR). Every input is tagged:
   [S] from a listing/source I found, [S*] a single-seller or secondary listing, [A] my assumption (CHECK THESE).
All parts are ex-GST (a GST-registered seller claims input credit). Edit the numbers and re-run.

"Rs 500 margin including shipping" is read as: Rs 500 NET PROFIT per pet AFTER parts, labour, case, packaging, shipping,
payment fees, returns/warranty reserve, and (optionally) amortised compliance cost. Marketing / customer-acquisition cost is NOT included.
"""
GST = 0.18          # [S] electronics/gadgets stayed at 18 % under GST 2.0; the toy slab was not confirmed -> check HSN code
PAY_FEE = 0.0236    # [A] ~2 % payment gateway + 18 % GST on the fee
RESERVE = 0.09      # [A] returns / RTO / warranty reserve, share of net revenue
SHIP_PAIR = 90.0    # [A] domestic courier for one pair in one parcel (no rate card found) -> Rs 45 per pet
TARGET = 500.0

BOM = {   # (ex-GST Rs, tag)
 "A  module build, retail parts, first ~50 pairs": {
  "ESP32-C3 SuperMini": (205, "S  Probots Rs242 incl GST"), "OLED 0.96in": (177, "S  Probots Rs209 incl GST"),
  "MPU-6050": (140, "S* IndiaMART"), "TTP223 module": (7, "S* IndiaMART"), "TP4056 USB-C + protection": (14, "S  Robocraze"),
  "LiPo 600 mAh": (141, "S  Robocraze Rs166 incl GST"), "vibration motor": (25, "A"), "buzzer": (30, "A"), "slide switch": (8, "A"),
  "transistors, resistors, wire, connectors": (30, "A"),
  "case + ears (3D print / resin)": (150, "A"), "keychain strap + ring": (15, "A"), "gift box + insert": (45, "A"),
  "assembly + flash + test labour": (150, "A")},
 "B  module build, 1,000-pair parts, moulded case": {
  "ESP32-C3 SuperMini": (215, "S  Sunrom Rs254 at 1000+ incl GST"), "OLED 0.96in": (100, "S* IndiaMART Rs105; Zbotic est Rs80-120"),
  "MPU-6050": (110, "A  ~20% volume discount"), "TTP223 module": (6, "A"), "TP4056 USB-C + protection": (10, "S* IndiaMART Rs9-16"),
  "LiPo 600 mAh": (102, "S* IndiaMART Rs120"), "vibration motor": (20, "A"), "buzzer": (25, "A"), "slide switch": (6, "A"),
  "transistors, resistors, wire, connectors": (22, "A"),
  "case + ears (moulded, tooling amortised)": (70, "A"), "keychain strap + ring": (10, "A"), "gift box + insert": (35, "A"),
  "assembly + flash + test labour": (90, "A")},
 "C  custom PCB product (NOT designed yet - a target)": {
  "ESP32-C3 module": (150, "A"), "OLED panel 0.96in": (90, "A"), "accelerometer IC": (45, "A"), "touch IC": (5, "A"),
  "charger + protection ICs": (25, "A"), "LiPo 600 mAh": (100, "S* IndiaMART"), "vibration motor": (20, "A"), "buzzer": (25, "A"),
  "slide switch": (6, "A"), "passives, connectors": (40, "A"), "PCB + SMT assembly": (160, "A"),
  "case + ears (moulded)": (70, "A"), "keychain strap + ring": (10, "A"), "gift box + insert": (35, "A"),
  "assembly + flash + test labour": (60, "A")},
}
# speaker option: replaces the buzzer (+ its driver parts) with a 0.5-1 W speaker + I2S amplifier + a small acoustic gasket
SPEAKER_DELTA = {   # (remove buzzer+driver, add speaker, add amp, add gasket/extra labour)
 "A": dict(remove=30 + 5, speaker=40, amp=148, extra=20, tag="S  Quartz 0.5W Rs35; Harish MAX98357A Rs175 incl GST"),
 "B": dict(remove=25 + 4, speaker=40, amp=110, extra=15, tag="A  amp at volume"),
 "C": dict(remove=25 + 3, speaker=35, amp=60,  extra=10, tag="A  amp IC + passives on own PCB"),
}
COMPLIANCE_LUMP = 300000.0   # [A] BIS toy test + WPC ETA + battery/EMC tests, one-time (very uncertain: get quotes)
COMPLIANCE_UNITS = 2000      # amortised over this many pets

def unit_cost(key, speaker=False):
    s = key[0]
    c = sum(v for v, _ in BOM[key].values())
    if speaker:
        d = SPEAKER_DELTA[s]; c += -d["remove"] + d["speaker"] + d["amp"] + d["extra"]
    return c

def price_for_margin(cost, compliance, target=TARGET, ship_pet=SHIP_PAIR / 2):
    net = (target + cost + compliance + ship_pet) / (1 - PAY_FEE - RESERVE)   # revenue ex-GST
    return net * (1 + GST), net

def margin_at(price, cost, compliance, ship_pet=SHIP_PAIR / 2):
    net = price / (1 + GST)
    return net * (1 - PAY_FEE - RESERVE) - cost - compliance - ship_pet

if __name__ == "__main__":
    comp = COMPLIANCE_LUMP / COMPLIANCE_UNITS
    print(f"assumptions: GST {GST:.0%}, payment {PAY_FEE:.2%}, returns/warranty {RESERVE:.0%}, shipping Rs{SHIP_PAIR/2:.0f}/pet, "
          f"compliance Rs{comp:.0f}/pet ({COMPLIANCE_LUMP/1e5:.0f} lakh over {COMPLIANCE_UNITS} pets), target Rs{TARGET:.0f} net/pet\n")
    for key in BOM:
        print(key)
        for speaker in (False, True):
            c = unit_cost(key, speaker)
            for with_comp in (False, True):
                cc = comp if with_comp else 0
                p, net = price_for_margin(c, cc)
                print(f"  {'speaker ' if speaker else 'buzzer  '} cost Rs{c:5.0f}  compliance {'incl' if with_comp else 'excl'}  "
                      f"-> price/pet Rs{p:6.0f} incl GST   per pair Rs{2*p:6.0f}")
        c0, c1 = unit_cost(key, False), unit_cost(key, True)
        print(f"  speaker adds Rs{c1-c0:.0f} to cost; at the earlier locked Rs1,499 / Rs1,599 per pet the net margin is "
              f"Rs{margin_at(1499,c0,comp):.0f} / Rs{margin_at(1599,c0,comp):.0f} (buzzer, compliance incl) and "
              f"Rs{margin_at(1499,c0,0):.0f} / Rs{margin_at(1599,c0,0):.0f} (excl)\n")
