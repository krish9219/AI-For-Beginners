# Pocket Reo website

One self-contained page, written for first-time buyers and built around the pair. Tabs: Home, How it works, Features,
Help and Get a pair (the manual and policies are linked from Help and the footer).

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

* **Home:** two 3D Reos sending hearts to each other; a hands-on **"Try it"** demo (press "Big hug!", "Miss you",
  "Hi!", "Wanna play?" or "Good night": the message flies over, their Reo buzzes and shows it, a reply comes back;
  the quick messages are the firmware's own); 3 steps with clips; "Made for two" (couples, best friends, siblings,
  roommates); what you can do together; six clips; the five colours; what one Reo does on its own; quick answers.
* **How it works:** five steps with clips and a plain "Good to know" list (range, no internet, delivery time).
* **Features:** pick any of 36 faces for a 3D Reo, Find my Reo with a ring demo, tap-to-share, battery calculator,
  games, the Reo One app, and the details in plain words with the dimension drawing.
* **Help:** questions, quick fixes, the full manual (searchable), contact, warranty. **Policies** in plain words.
* **Get a pair:** a pair (default) or just one; your colour and their colour on two 3D Reos; total; the order button
  shows a friendly "ordering opens soon" summary until `orderUrl` is set.
* No technical jargon outside the manual. Phone layout with a sticky "Get a pair" bar, light and dark themes,
  reduced-motion support, no tracking or cookies.

## Changing the Reo or the clips

1. Edit `src/reo_spec.js` (sizes in mm) or the colours in `src/reo3d.js`.
2. App drawing, icons and the dimension drawing: `python3 ../reo-one-app/tools/reo_shape.py` (needs Node).
3. Re-render the clips: `python3 -m http.server 8766` in this folder, then `node tools/render_clips.js` (Playwright and
   ffmpeg; about 3 minutes).
4. `python3 tools/build.py`.

The photos in `src/img/` are product renders supplied for the site; replace them with real photos when you have them
(same names, WebP, about 400 to 500 px wide).
