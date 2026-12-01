# Pocket Reo website

One self-contained page with nine tabs (Home, How it works, Features, App, Manual, Specs, Support, Policies, Buy):
3D scroll scenes of the real Reo, rendered video clips, the product photos, the full user manual, FAQ and the shop policies.

| File | What it is |
|---|---|
| `index.html` | **The website.** Upload this one file to any static host (GitHub Pages, Netlify, Hostinger, your own server). About 2.8 MB, everything inside (photos, clips, faces, app screens). |
| `preview.html` | The same content without the `<html>` wrapper (used for the Claude preview link). |
| `src/index.html` | Page markup, one `<section class="page">` per tab. `{{...}}` slots are filled by the build. |
| `src/style.css`, `src/site.js` | Styles; router, scroll scenes, particles, demos. |
| `src/reo_spec.js` | **The Reo's dimensions in millimetres** (body, the peanut-shaped pocket with the screen sunk 7 mm deep, ears, cheeks, label, loop, ring), measured from the photos. The single source: the 3D model, the clips, the app's drawing and icons and `docs/reo-dimensions.svg` are all generated from it. |
| `src/reo3d.js` | The 3D Reo (three.js), built from `reo_spec.js`; colours of the five colourways. |
| `docs/reo-dimensions.svg` | Front view with dimensions (also on the Specs tab). Generated. |
| `src/partials/` | Manual, FAQ and policies text. |
| `src/img/` | The five colourway photos and the group photo (WebP). |
| `src/clips/` | The six MP4 clips (rendered, see below). |
| `src/faces.json` | The firmware's 36 face animations (1-bit frames). |
| `tools/build.py` | Builds `index.html` and `preview.html`. Needs Python 3 with Pillow. |
| `tools/studio.html`, `tools/render_clips.js` | Renders the clips from the 3D model. |

## Before you publish

Open `tools/build.py`, find `"seller": {}` and fill it in (or edit `SELLER` at the top of `src/site.js`):

* `business`, `address` (registered address with city and PIN; the Terms name its courts), `email`, `phone`, `gstin`
* `grievance`: the grievance officer's name (the Consumer Protection (E-Commerce) Rules, 2020 require one to be shown)
* `orderUrl`: your checkout link (Razorpay / Instamojo / Shopify / a WhatsApp link). Until then "Order now" goes to Support.
* `appUrl`: where people download the Reo One app

Then run `python3 tools/build.py`. Until filled in, those fields show **to be added** on the Support tab.

**Have a lawyer read the Policies before you sell.** They are written to be fair and clear (final sale after payment,
but damaged-on-arrival units replaced and faults covered by the warranty, as Indian consumer law expects), but they are
not legal advice. Also check the dispatch time (2 business days) and delivery estimate (3 to 7 business days).

## What's on the page

* **Home:** 3D hero Reo (drag to spin, tap to pat) in bokeh particles; a pinned story where the face changes mood as you
  scroll; a pinned pairing scene where a message flies from one Reo to the other; a horizontal photo gallery with parallax;
  the five colours as 3D Reos (tap one to choose it: the whole site takes its colours); six video clips; feature cards;
  counters.
* **How it works:** six steps with clips on a timeline that draws as you scroll; how a message travels.
* **Features:** pick any of the 36 faces for a 3D Reo, Find my Reo radar with a ring demo (sound), tap-to-share animation,
  battery calculator (figures from `pocket-reo-firmware/tools/battery_modes.py`), games, safe updates.
* **App:** Reo One screens in a tilting phone. **Manual:** 16 sections, searchable, with a table of contents.
* **Specs:** the Reo taken apart layer by layer as you scroll, and the spec table. **Support**, **Policies**, **Buy**
  (colour, quantity, pair pack, totals).
* Custom cursor with a sparkle trail, magnetic buttons, tilt cards, page-transition curtain, smooth scrolling.
* Phone layout with a sticky buy bar, light and dark themes, reduced-motion support, no tracking or cookies.
* Tabs are links (`#features`, `#buy`, `#m-find` for a manual section), so they can be shared.

## Changing the Reo or the clips

1. Edit `src/reo_spec.js` (sizes in mm) or the colours in `src/reo3d.js`.
2. App drawing, icons and the dimension drawing: `python3 ../reo-one-app/tools/reo_shape.py` (needs Node).
3. Re-render the clips: `python3 -m http.server 8766` in this folder, then `node tools/render_clips.js` (Playwright and
   ffmpeg; about 3 minutes).
4. `python3 tools/build.py`.

The photos in `src/img/` are product renders supplied for the site; replace them with real photos when you have them
(same names, WebP, about 400 to 500 px wide).
