# Pocket Reo v3.1 — cost, selling price and the customer's view (India, ₹)

**Everything here is a model with flagged assumptions, not a quote.** Part prices come from Indian retailer listings I found (links below);
anything marked **[A]** is my assumption and must be replaced with a real quote before you commit money. Re-run `python3 tools/pricing.py` (and `tools/make_cost_doc.py`) after editing the numbers.

## How I read your target

"₹500 margin including the shipping charges" is modelled as **₹500 net profit per pet, after** parts, labour, case, packaging, **shipping**, payment fees, a returns/warranty
reserve and (shown both ways) amortised compliance cost. Selling prices include **18% GST** (electronics/gadgets stayed at 18 % under GST 2.0; I could not confirm the slab for *toys* — check the HSN code).
**Not included:** marketing / customer-acquisition cost, marketplace commissions, tooling for a moulded case, working capital, returns beyond the reserve. If "₹500" meant something else (gross, per pair…), tell me and I'll re-run it.

Other assumptions: payment fee 2.36% [A], returns/warranty reserve 9% of net revenue [A], shipping ₹90 per pair-parcel = ₹45 per pet [A, no rate card found],
compliance ₹3 lakh one-time over 2,000 pets = ₹150 per pet [A — get quotes].

## Headline: the price you need for ₹500 net per pet

| Build | Sound | Unit cost | Price **per pet** (compliance excl / incl) | Price **per pair** (excl / incl) |
|---|---|---|---|---|
| A · module build, retail parts, first ~50 pairs | buzzer | ₹1,137 | ₹2,239 / ₹2,439 | ₹4,478 / ₹4,878 |
| A · module build, retail parts, first ~50 pairs | speaker | ₹1,310 | ₹2,469 / ₹2,669 | ₹4,939 / ₹5,338 |
| B · module build, 1,000-pair parts, moulded case | buzzer | ₹821 | ₹1,818 / ₹2,018 | ₹3,637 / ₹4,036 |
| B · module build, 1,000-pair parts, moulded case | speaker | ₹957 | ₹2,000 / ₹2,199 | ₹3,999 / ₹4,398 |
| C · custom PCB product (NOT designed yet - a target) | buzzer | ₹841 | ₹1,845 / ₹2,045 | ₹3,690 / ₹4,090 |
| C · custom PCB product (NOT designed yet - a target) | speaker | ₹918 | ₹1,948 / ₹2,147 | ₹3,895 / ₹4,295 |

**Reading it:** with the parts I could price, a pet that nets ₹500 has to sell for roughly **₹1,800–2,500 each (₹3,600–5,000 a pair)**. Build **A** (hand-built from retail modules, first batch) is the expensive one;
**B** (same design, 1,000-pair parts, moulded case) is the realistic launch economics; **C** (a custom PCB) is *not* cheaper in my assumptions — its benefit is size and reliability (the module stack is bulky), not price.

## What the earlier locked price delivers

| Build | Net margin per pet at ₹1,499 (compliance incl / excl) | at ₹1,599 |
|---|---|---|
| A · module build, retail parts, first ~50 pairs | ₹-206 / ₹-56 | ₹-131 / ₹19 |
| B · module build, 1,000-pair parts, moulded case | ₹110 / ₹260 | ₹185 / ₹335 |
| C · custom PCB product (NOT designed yet - a target) | ₹90 / ₹240 | ₹165 / ₹315 |

(If ₹1,499/₹1,599 was the price of a **pair**, the margins are far worse: halve the revenue.)

## Price ladder (per pair, buzzer, net margin per pet)

| Price per pair | A: compliance excl / incl | B: excl / incl | C: excl / incl |
|---|---|---|---|
| ₹2,999 | ₹-56 / ₹-206 | ₹260 / ₹110 | ₹240 / ₹90 |
| ₹3,499 | ₹132 / ₹-18 | ₹448 / ₹298 | ₹428 / ₹278 |
| ₹3,999 | ₹320 / ₹170 | ₹636 / ₹486 | ₹616 / ₹466 |
| ₹4,499 | ₹508 / ₹358 | ₹824 / ₹674 | ₹804 / ₹654 |
| ₹4,999 | ₹696 / ₹546 | ₹1,012 / ₹862 | ₹992 / ₹842 |
| ₹5,499 | ₹883 / ₹733 | ₹1,199 / ₹1,049 | ₹1,179 / ₹1,029 |

## The speaker option (0.5–1 W speaker + I2S amplifier instead of the buzzer)

| Build | Extra unit cost | Extra price per pet to keep ₹500 | per pair |
|---|---|---|---|
| A | ₹173 | ₹230 | ₹461 |
| B | ₹136 | ₹181 | ₹362 |
| C | ₹77 | ₹103 | ₹205 |

So the speaker costs about **₹80–170 more per pet to build, which is ₹90–230 more on the shelf per pet (₹180–460 per pair)**. See `docs/AI_AND_SPEAKER.md` for whether it is worth it.

## Cost breakdown — A  module build, retail parts, first ~50 pairs

| Item | ₹ (ex-GST) | Source / tag |
|---|---|---|
| ESP32-C3 SuperMini | 205 | S  Probots Rs242 incl GST |
| OLED 0.96in | 177 | S  Probots Rs209 incl GST |
| MPU-6050 | 140 | S* IndiaMART |
| TTP223 module | 7 | S* IndiaMART |
| TP4056 USB-C + protection | 14 | S  Robocraze |
| LiPo 600 mAh | 141 | S  Robocraze Rs166 incl GST |
| vibration motor | 25 | A |
| buzzer | 30 | A |
| slide switch | 8 | A |
| transistors, resistors, wire, connectors | 30 | A |
| case + ears (3D print / resin) | 150 | A |
| keychain strap + ring | 15 | A |
| gift box + insert | 45 | A |
| assembly + flash + test labour | 150 | A |
| **Total (buzzer)** | **1,137** | |

## Cost breakdown — B  module build, 1,000-pair parts, moulded case

| Item | ₹ (ex-GST) | Source / tag |
|---|---|---|
| ESP32-C3 SuperMini | 215 | S  Sunrom Rs254 at 1000+ incl GST |
| OLED 0.96in | 100 | S* IndiaMART Rs105; Zbotic est Rs80-120 |
| MPU-6050 | 110 | A  ~20% volume discount |
| TTP223 module | 6 | A |
| TP4056 USB-C + protection | 10 | S* IndiaMART Rs9-16 |
| LiPo 600 mAh | 102 | S* IndiaMART Rs120 |
| vibration motor | 20 | A |
| buzzer | 25 | A |
| slide switch | 6 | A |
| transistors, resistors, wire, connectors | 22 | A |
| case + ears (moulded, tooling amortised) | 70 | A |
| keychain strap + ring | 10 | A |
| gift box + insert | 35 | A |
| assembly + flash + test labour | 90 | A |
| **Total (buzzer)** | **821** | |

## Cost breakdown — C  custom PCB product (NOT designed yet - a target)

| Item | ₹ (ex-GST) | Source / tag |
|---|---|---|
| ESP32-C3 module | 150 | A |
| OLED panel 0.96in | 90 | A |
| accelerometer IC | 45 | A |
| touch IC | 5 | A |
| charger + protection ICs | 25 | A |
| LiPo 600 mAh | 100 | S* IndiaMART |
| vibration motor | 20 | A |
| buzzer | 25 | A |
| slide switch | 6 | A |
| passives, connectors | 40 | A |
| PCB + SMT assembly | 160 | A |
| case + ears (moulded) | 70 | A |
| keychain strap + ring | 10 | A |
| gift box + insert | 35 | A |
| assembly + flash + test labour | 60 | A |
| **Total (buzzer)** | **841** | |

## Part-price sources (checked in this session; confirm live prices before buying)

* ESP32-C3 SuperMini ₹242–284: [Probots](https://probots.co.in/esp32-c3-supermini-development-board-risc-v-wifi-bt-type-c.html), [Hubtronics](https://hubtronics.in/generic/esp32-c3-super-mini-soldered?page=39), [Sunrom (₹254 at 1000+)](https://www.sunrom.com/p/esp32-c3-supermini-wifibluetooth-development-board-black-board-red-pcb-ant), [Robocraze](https://robocraze.com/products/esp32-c3-mini-development-board-unsoldered)
* 0.96" OLED ₹105–257 (bulk est. ₹80–120): [Probots](https://probots.co.in/0-96-inch-128-x-64-spi-i2c-4pin-oled-blue-display-module-ssd1306-controller.html), [IndiaMART](https://m.indiamart.com/rajguruelectronics/oled-displays.html), [Zbotic guide](https://zbotic.in/best-oled-modules-in-india-under-500-rupees-2026-rankings/)
* MPU6050 ₹140 and TTP223 ₹7 (IndiaMART listings, undated, GST treatment unknown): [IndiaMART OLED/IMU search result](https://m.indiamart.com/innovation-reserch-development/oled-display.html)
* TP4056 USB-C with protection ₹9–22: [Robocraze](https://robocraze.com/products/tp4056-battery-charger-c-type-module-with-protection-1), [Evelta](https://evelta.com/tp4056-1a-lithium-battery-charging-module-type-c), [IndiaMART](https://m.indiamart.com/proddetail/type-c-tp4056-1a-li-ion-lithium-battery-charging-module-2856401478830.html)
* LiPo 600 mAh ₹120–325: [Robocraze (Witty Fox)](https://robocraze.com/products/witty-fox-600mah-rechargeable-3-7v-lipo-battery), [Makerbazar 502535](https://makerbazar.in/products/generic-3-7v-650mah-lithium-polymer-battery), [IndiaMART](https://m.indiamart.com/shethelectronics/)
* 0.5 W speaker ₹35, 1 W 20 mm ₹170 (incl. duties): [Quartz Components](https://quartzcomponents.com/products/speaker-0-25w-8ohms), [Tanotis](https://www.tanotis.com/products/mini-speaker-1w-8-ohm)
* MAX98357A breakout ₹175–850 (₹175 basic Indian listing): [Harish Projects](https://harishprojects.com/products/smartelex-max98357a-i2s-audio-amplifier-breakout-board-class-d-mono-amp-for-raspberry-pi-microcontrollers), [DFRobot via Tanotis](https://www.tanotis.com/products/dfrobot-dfr0954-amplifier-module-max98357a-i2s-audio-power-amplifier-class-d-gtin-upc-ean-6959420910670)

## Regulation and shipping — things the model does NOT price (verify with BIS / DoT / a consultant)

* **Toys:** India's Toy (Quality Control) Order applies to toys for children under 14 and requires BIS (ISI) certification; electric toys fall under IS 15644; standards editions changed (a 2026 BIS product manual exists). Whether a Bluetooth gift gadget counts as a "toy" depends on how you market it (age, imagery) — decide deliberately. Sources: [Intertek bulletin](https://intertek.com/products-retail/insight-bulletins/2020/toy-order-2020-approved-india), [India Briefing](https://www.india-briefing.com/news/bis-toy-certification-india-manufacturers-importers-guide-44957.html), [BIS blog](https://www.services.bis.gov.in/php/BIS_2.0/BISBlog/indian-standards-on-toys-ensuring-your-childs-safety/). Certification needs an ongoing Quality Assurance Plan, not one test.
* **Wireless (BLE + Wi-Fi radio):** WPC Equipment Type Approval; the DoT's Sept 2024 memorandum describes self-declaration for licence-exempt equipment, but vendor sources disagree on which power thresholds qualify. Sources: [DoT ETA page](https://eservices.dot.gov.in/equipment-type-approval-eta), [DoT OM 09-09-2024](https://dot.gov.in/sites/default/files/OM%20dated%2009-09-2024%20on%20Issuance%20of%20Equipment%20Type%20Approval%20for%20License-Exempt%20Wireless%20Equipment%20Devices.pdf).
* **Lithium battery shipping:** carriers apply dangerous-goods rules; DHL says air transport rules require many Li-ion batteries at **≤ 30 % state of charge** (Jan 2026), Amazon India's guide cites a 100 Wh air limit. A pet shipped at ≤ 30 % arrives low. Sources: [DHL checklist](https://www.dhl.com/discover/en-in/logistics-advice/import-export-advice/lithium-batteries-dangerous-goods-checklist), [Amazon India shipping guide](https://shipping.amazon.in/blog/ship-lithium-batteries-safely-india). I found no courier rate card — the ₹90/pair shipping is a placeholder.
* **GST:** electronics/gadgets 18 % after 22 Sept 2025 ([ClearTax](https://cleartax.in/s/gst-rate-revamp-list-of-cheaper-and-costlier-items), [Angel One](https://www.angelone.in/news/taxation/new-gst-rate-list-2025-electronics-in-india-that-got-cheaper-from-september-22)); the toy slab was unclear in the sources — confirm for your HSN code.

## The customer's view — would they pay this?

**Anchors I could source (none are local Indian comparables):** Tamagotchi Uni — US [$59.99 (Walmart)](https://www.walmart.com/ip/3444957640), UK £70 in 2024 ([Next](https://www.next.co.uk/style/su110991/n48240)), and ₹10,500 on an Indian import-resale site ([Wafuu](https://wafuu.com/en-in/products/tamagotchi-uni-blue)). A branded virtual pet is therefore not unusual at ₹5,000+ globally,
but I found **no Indian price data** for pocket gadgets in your range, and no demand data at all. Treat what follows as reasoning to be tested, not a forecast.

**Why a buyer might say yes:** it is a *pair* (two devices = a gift for two people, long-distance couples, best friends, siblings); messages work **without phones, Wi-Fi or a subscription**; 36 expressive faces and games; no account, no cloud, no ads;
it improves over time (signed updates); the look is lovable. A pair at ₹3,999–4,499 is less than one imported virtual pet.

**Why they might hesitate (and what to do):**

* **"₹4,000 for a tiny toy?"** — they compare with ₹300–1,500 toys and ₹1,500–3,000 fitness bands. Sell the *pair-as-a-gift* and the messaging, not the hardware; show real photos of the real screen (the reference image is a render).
* **Charging every ~3–4 days** (my estimate, paired) is a real objection for a keychain gadget. Levers: 10 s peeks ≈ 4.9 days, a 1000 mAh cell ≈ +70 %, both ≈ 8 days (`tools/battery_options.py`).
* **No app yet** (Reo One is stopped): pairing and messages work on the pets alone, but settings/updates need the app.
* **Trust:** new brand, no reviews, a lithium battery in a gift — offer a clear warranty, safety certificates and a refund window; the reserve in the model (9 %) assumes you do.
* **It needs two:** a single unit is a weaker product. Sell pairs; consider a refundable pre-order to learn the real demand.

**How I would decide the price (cheap, fast, real):** put up a landing page with **three pair prices** (e.g. ₹3,499 / ₹3,999 / ₹4,499) shown to different visitors, take a small refundable deposit, and decide in advance what conversion makes a batch worthwhile.
Build the first 50–100 pairs as **A** (accept thin margin) only if the goal is learning; plan the volume launch around **B** economics, i.e. a pair price near **₹3,999–4,499** if you want ₹500 net per pet *and* some compliance recovery.
**Bottom line:** ₹500 net per pet is reachable, but only at about **₹1,800–2,500 per pet** — well above the earlier locked ₹1,499–1,599. Either raise the price (and sell the pair/gift story), cut cost (volume parts, moulded case), or accept ₹100–300 margin per pet for the first batch.
