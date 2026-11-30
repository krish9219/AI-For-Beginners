# Pocket Reo website

One self-contained page: product story, interactive 3D Reo, the full user manual, FAQ and the shop policies.

| File | What it is |
|---|---|
| `index.html` | **The website.** Upload this one file to any static host (GitHub Pages, Netlify, Hostinger, your own server). About 220 KB. |
| `preview.html` | The same content without the `<html>` wrapper (used for the Claude preview link). |
| `src/template.html` | The source you edit. |
| `tools/build.py` | Rebuilds `index.html` from the template, the firmware's face animations and the app screenshots. |

## Before you publish

Open `src/template.html`, find `const SELLER = {` and fill in:

* `business`, `address` (registered address with city and PIN; the Terms name its courts), `email`, `phone`, `gstin`
* `grievance`: the grievance officer's name (the Consumer Protection (E-Commerce) Rules, 2020 require one to be shown)
* `orderUrl`: your checkout link (Razorpay / Instamojo / Shopify / a WhatsApp link). Until then "Order now" jumps to Contact.
* `appUrl`: where people download the Reo One app

Then run `python3 tools/build.py` (needs Python 3 with Pillow). Until filled in, those fields show **to be added** in the footer.

**Have a lawyer read the Policies section before you sell.** It is written to be fair and clear (final sale after payment,
but damaged-on-arrival units replaced and faults covered by the warranty, as Indian consumer law expects), but it is not
legal advice. Also check: dispatch times (2 business days) and delivery estimates (3 to 7 business days), and that you are
happy to pay warranty shipping both ways (as promised in the Warranty).

## What's on the page

* 3D Reo (three.js r128 from cdnjs) whose screen plays the firmware's own face frames; drag to turn, tap to pat, 8 shell colours
* Two Reos messaging demo, all 36 faces (animated, pick one to wear), Find my Reo radar, tap-to-share, an interactive
  battery panel (figures from `pocket-reo-firmware/tools/battery_modes.py`), app screenshots, specs, price
* The manual (16 sections, searchable), FAQ, Shipping, Refunds and cancellations, Warranty (1 year board, 6 months battery),
  Terms, Privacy
* Light and dark themes, phone layout, reduced-motion support, no tracking or cookies
* If WebGL is unavailable the hero falls back to a flat Reo with the same live face
