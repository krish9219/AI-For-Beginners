#!/usr/bin/env python3
"""Writes docs/COST_AND_PRICING.md from tools/pricing.py (so the tables always match the model)."""
import os, pricing as pr
comp = pr.COMPLIANCE_LUMP / pr.COMPLIANCE_UNITS
keys = list(pr.BOM)
L = []; A = L.append
A("# Pocket Reo v3.1 — cost, selling price and the customer's view (India, ₹)\n")
A("**Everything here is a model with flagged assumptions, not a quote.** Part prices come from Indian retailer listings I found (links below);")
A("anything marked **[A]** is my assumption and must be replaced with a real quote before you commit money. Re-run `python3 tools/pricing.py` (and `tools/make_cost_doc.py`) after editing the numbers.\n")
A("## How I read your target\n")
A("\"₹500 margin including the shipping charges\" is modelled as **₹500 net profit per pet, after** parts, labour, case, packaging, **shipping**, payment fees, a returns/warranty")
A(f"reserve and (shown both ways) amortised compliance cost. Selling prices include **{pr.GST:.0%} GST** (electronics/gadgets stayed at 18 % under GST 2.0; I could not confirm the slab for *toys* — check the HSN code).")
A("**Not included:** marketing / customer-acquisition cost, marketplace commissions, tooling for a moulded case, working capital, returns beyond the reserve. If \"₹500\" meant something else (gross, per pair…), tell me and I'll re-run it.\n")
A(f"Other assumptions: payment fee {pr.PAY_FEE:.2%} [A], returns/warranty reserve {pr.RESERVE:.0%} of net revenue [A], shipping ₹{pr.SHIP_PAIR:.0f} per pair-parcel = ₹{pr.SHIP_PAIR/2:.0f} per pet [A, no rate card found],")
A(f"compliance ₹{pr.COMPLIANCE_LUMP/1e5:.0f} lakh one-time over {pr.COMPLIANCE_UNITS:,} pets = ₹{comp:.0f} per pet [A — get quotes].\n")
A("## Headline: the price you need for ₹500 net per pet\n")
A("| Build | Sound | Unit cost | Price **per pet** (compliance excl / incl) | Price **per pair** (excl / incl) |\n|---|---|---|---|---|")
for k in keys:
    for sp in (False, True):
        c = pr.unit_cost(k, sp)
        p0, _ = pr.price_for_margin(c, 0); p1, _ = pr.price_for_margin(c, comp)
        A(f"| {k[:1]} · {k[3:]} | {'speaker' if sp else 'buzzer'} | ₹{c:,.0f} | ₹{p0:,.0f} / ₹{p1:,.0f} | ₹{2*p0:,.0f} / ₹{2*p1:,.0f} |")
A("")
A("**Reading it:** with the parts I could price, a pet that nets ₹500 has to sell for roughly **₹1,800–2,500 each (₹3,600–5,000 a pair)**. Build **A** (hand-built from retail modules, first batch) is the expensive one;")
A("**B** (same design, 1,000-pair parts, moulded case) is the realistic launch economics; **C** (a custom PCB) is *not* cheaper in my assumptions — its benefit is size and reliability (the module stack is bulky), not price.\n")
A("## What the earlier locked price delivers\n")
A("| Build | Net margin per pet at ₹1,499 (compliance incl / excl) | at ₹1,599 |\n|---|---|---|")
for k in keys:
    c = pr.unit_cost(k, False)
    A(f"| {k[:1]} · {k[3:]} | ₹{pr.margin_at(1499,c,comp):,.0f} / ₹{pr.margin_at(1499,c,0):,.0f} | ₹{pr.margin_at(1599,c,comp):,.0f} / ₹{pr.margin_at(1599,c,0):,.0f} |")
A("\n(If ₹1,499/₹1,599 was the price of a **pair**, the margins are far worse: halve the revenue.)\n")
A("## Price ladder (per pair, buzzer, net margin per pet)\n")
A("| Price per pair | A: compliance excl / incl | B: excl / incl | C: excl / incl |\n|---|---|---|---|")
for pair in (2999, 3499, 3999, 4499, 4999, 5499):
    row = []
    for k in keys:
        c = pr.unit_cost(k, False)
        row.append(f"₹{pr.margin_at(pair/2,c,0):,.0f} / ₹{pr.margin_at(pair/2,c,comp):,.0f}")
    A(f"| ₹{pair:,} | " + " | ".join(row) + " |")
A("")
A("## The speaker option (0.5–1 W speaker + I2S amplifier instead of the buzzer)\n")
A("| Build | Extra unit cost | Extra price per pet to keep ₹500 | per pair |\n|---|---|---|---|")
for k in keys:
    d = pr.unit_cost(k, True) - pr.unit_cost(k, False)
    extra = d / (1 - pr.PAY_FEE - pr.RESERVE) * (1 + pr.GST)
    A(f"| {k[:1]} | ₹{d:,.0f} | ₹{extra:,.0f} | ₹{2*extra:,.0f} |")
A("\nSo the speaker costs about **₹80–170 more per pet to build, which is ₹90–230 more on the shelf per pet (₹180–460 per pair)**. See `docs/AI_AND_SPEAKER.md` for whether it is worth it.\n")
for k in keys:
    A(f"## Cost breakdown — {k}\n")
    A("| Item | ₹ (ex-GST) | Source / tag |\n|---|---|---|")
    for n, (v, t) in pr.BOM[k].items(): A(f"| {n} | {v} | {t} |")
    A(f"| **Total (buzzer)** | **{pr.unit_cost(k, False):,.0f}** | |\n")
A("## Part-price sources (checked in this session; confirm live prices before buying)\n")
for s in [
 "ESP32-C3 SuperMini ₹242–284: [Probots](https://probots.co.in/esp32-c3-supermini-development-board-risc-v-wifi-bt-type-c.html), [Hubtronics](https://hubtronics.in/generic/esp32-c3-super-mini-soldered?page=39), [Sunrom (₹254 at 1000+)](https://www.sunrom.com/p/esp32-c3-supermini-wifibluetooth-development-board-black-board-red-pcb-ant), [Robocraze](https://robocraze.com/products/esp32-c3-mini-development-board-unsoldered)",
 "0.96\" OLED ₹105–257 (bulk est. ₹80–120): [Probots](https://probots.co.in/0-96-inch-128-x-64-spi-i2c-4pin-oled-blue-display-module-ssd1306-controller.html), [IndiaMART](https://m.indiamart.com/rajguruelectronics/oled-displays.html), [Zbotic guide](https://zbotic.in/best-oled-modules-in-india-under-500-rupees-2026-rankings/)",
 "MPU6050 ₹140 and TTP223 ₹7 (IndiaMART listings, undated, GST treatment unknown): [IndiaMART OLED/IMU search result](https://m.indiamart.com/innovation-reserch-development/oled-display.html)",
 "TP4056 USB-C with protection ₹9–22: [Robocraze](https://robocraze.com/products/tp4056-battery-charger-c-type-module-with-protection-1), [Evelta](https://evelta.com/tp4056-1a-lithium-battery-charging-module-type-c), [IndiaMART](https://m.indiamart.com/proddetail/type-c-tp4056-1a-li-ion-lithium-battery-charging-module-2856401478830.html)",
 "LiPo 600 mAh ₹120–325: [Robocraze (Witty Fox)](https://robocraze.com/products/witty-fox-600mah-rechargeable-3-7v-lipo-battery), [Makerbazar 502535](https://makerbazar.in/products/generic-3-7v-650mah-lithium-polymer-battery), [IndiaMART](https://m.indiamart.com/shethelectronics/)",
 "0.5 W speaker ₹35, 1 W 20 mm ₹170 (incl. duties): [Quartz Components](https://quartzcomponents.com/products/speaker-0-25w-8ohms), [Tanotis](https://www.tanotis.com/products/mini-speaker-1w-8-ohm)",
 "MAX98357A breakout ₹175–850 (₹175 basic Indian listing): [Harish Projects](https://harishprojects.com/products/smartelex-max98357a-i2s-audio-amplifier-breakout-board-class-d-mono-amp-for-raspberry-pi-microcontrollers), [DFRobot via Tanotis](https://www.tanotis.com/products/dfrobot-dfr0954-amplifier-module-max98357a-i2s-audio-power-amplifier-class-d-gtin-upc-ean-6959420910670)",
]: A("* " + s)
A("")
A("## Regulation and shipping — things the model does NOT price (verify with BIS / DoT / a consultant)\n")
for s in [
 "**Toys:** India's Toy (Quality Control) Order applies to toys for children under 14 and requires BIS (ISI) certification; electric toys fall under IS 15644; standards editions changed (a 2026 BIS product manual exists). Whether a Bluetooth gift gadget counts as a \"toy\" depends on how you market it (age, imagery) — decide deliberately. Sources: [Intertek bulletin](https://intertek.com/products-retail/insight-bulletins/2020/toy-order-2020-approved-india), [India Briefing](https://www.india-briefing.com/news/bis-toy-certification-india-manufacturers-importers-guide-44957.html), [BIS blog](https://www.services.bis.gov.in/php/BIS_2.0/BISBlog/indian-standards-on-toys-ensuring-your-childs-safety/). Certification needs an ongoing Quality Assurance Plan, not one test.",
 "**Wireless (BLE + Wi-Fi radio):** WPC Equipment Type Approval; the DoT's Sept 2024 memorandum describes self-declaration for licence-exempt equipment, but vendor sources disagree on which power thresholds qualify. Sources: [DoT ETA page](https://eservices.dot.gov.in/equipment-type-approval-eta), [DoT OM 09-09-2024](https://dot.gov.in/sites/default/files/OM%20dated%2009-09-2024%20on%20Issuance%20of%20Equipment%20Type%20Approval%20for%20License-Exempt%20Wireless%20Equipment%20Devices.pdf).",
 "**Lithium battery shipping:** carriers apply dangerous-goods rules; DHL says air transport rules require many Li-ion batteries at **≤ 30 % state of charge** (Jan 2026), Amazon India's guide cites a 100 Wh air limit. A pet shipped at ≤ 30 % arrives low. Sources: [DHL checklist](https://www.dhl.com/discover/en-in/logistics-advice/import-export-advice/lithium-batteries-dangerous-goods-checklist), [Amazon India shipping guide](https://shipping.amazon.in/blog/ship-lithium-batteries-safely-india). I found no courier rate card — the ₹90/pair shipping is a placeholder.",
 "**GST:** electronics/gadgets 18 % after 22 Sept 2025 ([ClearTax](https://cleartax.in/s/gst-rate-revamp-list-of-cheaper-and-costlier-items), [Angel One](https://www.angelone.in/news/taxation/new-gst-rate-list-2025-electronics-in-india-that-got-cheaper-from-september-22)); the toy slab was unclear in the sources — confirm for your HSN code.",
]: A("* " + s)
A("")
A("## The customer's view — would they pay this?\n")
A("**Anchors I could source (none are local Indian comparables):** Tamagotchi Uni — US [$59.99 (Walmart)](https://www.walmart.com/ip/3444957640), UK £70 in 2024 ([Next](https://www.next.co.uk/style/su110991/n48240)), and ₹10,500 on an Indian import-resale site ([Wafuu](https://wafuu.com/en-in/products/tamagotchi-uni-blue)). A branded virtual pet is therefore not unusual at ₹5,000+ globally,")
A("but I found **no Indian price data** for pocket gadgets in your range, and no demand data at all. Treat what follows as reasoning to be tested, not a forecast.\n")
A("**Why a buyer might say yes:** it is a *pair* (two devices = a gift for two people, long-distance couples, best friends, siblings); messages work **without phones, Wi-Fi or a subscription**; 36 expressive faces and games; no account, no cloud, no ads;")
A("it improves over time (signed updates); the look is lovable. A pair at ₹3,999–4,499 is less than one imported virtual pet.\n")
A("**Why they might hesitate (and what to do):**\n")
for s in [
 "**\"₹4,000 for a tiny toy?\"** — they compare with ₹300–1,500 toys and ₹1,500–3,000 fitness bands. Sell the *pair-as-a-gift* and the messaging, not the hardware; show real photos of the real screen (the reference image is a render).",
 "**Charging every ~3–4 days** (my estimate, paired) is a real objection for a keychain gadget. Levers: 10 s peeks ≈ 4.9 days, a 1000 mAh cell ≈ +70 %, both ≈ 8 days (`tools/battery_options.py`).",
 "**No app yet** (Reo One is stopped): pairing and messages work on the pets alone, but settings/updates need the app.",
 "**Trust:** new brand, no reviews, a lithium battery in a gift — offer a clear warranty, safety certificates and a refund window; the reserve in the model (9 %) assumes you do.",
 "**It needs two:** a single unit is a weaker product. Sell pairs; consider a refundable pre-order to learn the real demand.",
]: A("* " + s)
A("\n**How I would decide the price (cheap, fast, real):** put up a landing page with **three pair prices** (e.g. ₹3,499 / ₹3,999 / ₹4,499) shown to different visitors, take a small refundable deposit, and decide in advance what conversion makes a batch worthwhile.")
A("Build the first 50–100 pairs as **A** (accept thin margin) only if the goal is learning; plan the volume launch around **B** economics, i.e. a pair price near **₹3,999–4,499** if you want ₹500 net per pet *and* some compliance recovery.")
A("**Bottom line:** ₹500 net per pet is reachable, but only at about **₹1,800–2,500 per pet** — well above the earlier locked ₹1,499–1,599. Either raise the price (and sell the pair/gift story), cut cost (volume parts, moulded case), or accept ₹100–300 margin per pet for the first batch.")
open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docs", "COST_AND_PRICING.md"), "w").write("\n".join(L) + "\n")
print("wrote docs/COST_AND_PRICING.md", sum(len(x) for x in L), "chars")
