/* Pocket Reo dimensions: the ONE source of the Reo's shape, in millimetres.
   Measured from the product photos and confirmed on rendered checks. Everything else is generated from this file:
     - the website's 3D model (reo3d.js) and the video clips
     - the app's drawing and launcher / splash icons (reo-one-app/tools/reo_shape.py runs this file with Node)
   Coordinates: x to the right, y up, z towards the viewer; origin = centre of the body (ears, loop and ring excluded).
   Change a number here, then: node ../reo-one-app/tools/reo_shape.py (via python3), re-render the clips, rebuild the site. */
(function (root) {
  const SPEC = {
    body:   {w: 46, h: 44, d: 36},                    // gumdrop body: width, height, depth
    screen: {w: 24, h: 13, r: 1.5, y: 1.5, recess: 7}, // the OLED window, corner radius, centre height, and how deep it sits
    mask:   {side: 4.0, top: 2.2, dip: 0.6, bottom: 2.2, bdip: 0.6, lobe: 7.3, edge: 0.5},
            // the peanut-shaped pocket in the body (its mouth flush with the surface): reaches 4 mm past each side of the screen,
            // 2.2 mm above and below it at the round lobes (peaks at x = ±7.3), 0.6 mm in the middle of the top and bottom
            // (the dips). Inside it a black funnel slopes down to the screen, which sits screen.recess (7) mm below the surface
    ear:    {x: 15.2, y: 20.3, r: 7.1, inner: 4.4, shift: 0.4, d: 6.4},  // black rim, coloured inside nudged 0.4 mm inwards
    cheek:  {x: 13.6, y: -11.4, rx: 4.2, ry: 2.0},
    label:  {y: -14.8, h: 3.0},                       // engraved "REO": centre height, cap height
    loop:   {y: 21.4, r: 3.2, t: 1.1},                // body-coloured loop on top (radius to tube centre, tube radius)
    ring:   {y: 27.9, r: 3.8, t: 0.55},               // split ring through the loop (centre height, radius, wire)
    usb:    {w: 9, h: 3.2},                           // USB-C opening at the bottom
  };

  /* ---- body: a deformed sphere (superellipsoid sides, broad shoulders, flat base), scaled to SPEC.body ---- */
  const se = (a, e) => Math.sign(a) * Math.pow(Math.abs(a), e);
  function bodyRaw(vx, vy, vz) {                     // unit-sphere point -> raw bean point
    let x = se(vx, 0.68), y = se(vy, 0.86), z = se(vz, 0.85);
    const t = (y + 1) / 2, w = 1.0 + 0.04 * (1 - t) - 0.05 * Math.pow(t, 4);
    x *= w; z *= w;
    if (y < -0.7) y = -0.7 + (y + 0.7) * 0.45;
    return [x, y, z];
  }
  const B = (() => {                                 // raw bounds (from the silhouettes)
    let xm = 0, y0 = 9, y1 = -9, zm = 0;
    for (let i = 0; i < 2880; i++) {
      const a = i / 2880 * Math.PI * 2, c = Math.cos(a), s = Math.sin(a);
      const [x, y] = bodyRaw(c, s, 0), [, , z] = bodyRaw(0, s, c);
      xm = Math.max(xm, Math.abs(x)); y0 = Math.min(y0, y); y1 = Math.max(y1, y); zm = Math.max(zm, Math.abs(z));
    }
    return {xm, y0, y1, zm};
  })();
  /* unit-sphere point -> body point in mm */
  function bodyPoint(vx, vy, vz) {
    const [x, y, z] = bodyRaw(vx, vy, vz);
    return [x / B.xm * SPEC.body.w / 2, (y - (B.y0 + B.y1) / 2) / (B.y1 - B.y0) * SPEC.body.h, z / B.zm * SPEC.body.d / 2];
  }
  /* front silhouette of the body, n points, mm */
  function silhouette(n = 96) {
    const out = [];
    for (let i = 0; i < n; i++) { const a = i / n * Math.PI * 2, p = bodyPoint(Math.cos(a), Math.sin(a), 0); out.push([p[0], p[1]]); }
    return out;
  }

  /* ---- sample a path of cubic segments ---- */
  function cubic(out, p0, p1, p2, p3, n) {
    for (let i = 1; i <= n; i++) {
      const t = i / n, u = 1 - t;
      out.push([u * u * u * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t * t * t * p3[0],
                u * u * u * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t * t * t * p3[1]]);
    }
  }
  /* the mask's outer outline (peanut / goggles), mm, as cubic segments [p0, p1, p2, p3] */
  function maskSegments() {
    const S = SPEC.screen, M = SPEC.mask, k = 0.552;
    const W = S.w / 2 + M.side, xl = M.lobe, top = S.y + S.h / 2 + M.top, dip = S.y + S.h / 2 + M.dip, bot = S.y - S.h / 2 - M.bottom, bdip = S.y - S.h / 2 - M.bdip;
    const ym = (top + bot) / 2, hr = (top - bot) / 2;
    const seg = [];
    let p = [W, ym];
    const C = (a, b, c) => { seg.push([p, a, b, c]); p = c; };
    C([W, ym + hr * k], [xl + (W - xl) * k, top], [xl, top]);           // right end, upper quarter
    C([xl * 0.55, top], [xl * 0.35, dip], [0, dip]);                    // down into the dip
    C([-xl * 0.35, dip], [-xl * 0.55, top], [-xl, top]);
    C([-xl - (W - xl) * k, top], [-W, ym + hr * k], [-W, ym]);          // left end
    C([-W, ym - hr * k], [-xl - (W - xl) * k, bot], [-xl, bot]);
    C([-xl * 0.55, bot], [-xl * 0.35, bdip], [0, bdip]);                // up into the bottom dip
    C([xl * 0.35, bdip], [xl * 0.55, bot], [xl, bot]);
    C([xl + (W - xl) * k, bot], [W, ym - hr * k], [W, ym]);
    return seg;
  }
  function maskOutline(perSeg = 24) {
    const out = [maskSegments()[0][0]];
    maskSegments().forEach(s => cubic(out, s[0], s[1], s[2], s[3], perSeg));
    out.pop(); return out;
  }
  /* the screen opening (rounded rectangle), mm, n points per corner */
  function openingOutline(n = 8) {
    const S = SPEC.screen, hw = S.w / 2, hh = S.h / 2, r = S.r, out = [];
    [[hw - r, S.y + hh - r, 0], [-hw + r, S.y + hh - r, 90], [-hw + r, S.y - hh + r, 180], [hw - r, S.y - hh + r, 270]].forEach(([cx, cy, a0]) => {
      for (let i = 0; i <= n; i++) { const a = (a0 + 90 * i / n) * Math.PI / 180; out.push([cx + Math.cos(a) * r, cy + Math.sin(a) * r]); }
    });
    return out;
  }
  /* everything drawn above the body: for framing (mm) */
  const TOP = SPEC.ring.y + SPEC.ring.r + SPEC.ring.t;   // top of the split ring
  const api = {SPEC, bodyPoint, silhouette, maskSegments, maskOutline, openingOutline, TOP};
  if (typeof module !== "undefined" && module.exports) module.exports = api; else root.ReoSpec = api;
})(typeof window !== "undefined" ? window : this);
