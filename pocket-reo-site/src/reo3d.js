/* Pocket Reo in three.js (r128). Every dimension comes from reo_spec.js (millimetres, measured from the product photos):
   gumdrop matte 3D-printed body, round bear ears (black rim, coloured inside), the peanut-shaped black mask with the OLED
   set 5 mm inside it, solid cheeks, engraved REO, a top loop with a split ring, a two-strand lanyard and a carabiner.
   The screen plays the firmware's own face frames (FACES / FRAMES, decoded in site.js).
   Usage: const r = Reo3D.create(COLOURS[2]); scene.add(r.group); each frame: r.update(timeMs); r.setColour(c); r.setFace(i) */
(function () {
  const T = THREE;

  /* the five real colourways (same values as the app's PetColor.kt) */
  const COLOURS = [
    {id: "ivory",    name: "Ivory",         body: "#DCD4C7", ear: "#E7A4A7", cheek: "#EB9FA7", strap: "#2E4A3B", clip: "#A9ABB0", accent: "#D25F7A"},
    {id: "sage",     name: "Sage green",    body: "#B3CCB8", ear: "#E8907A", cheek: "#EE927E", strap: "#D9C8A6", clip: "#A9ABB0", accent: "#3F8F6B"},
    {id: "blush",    name: "Blush pink",    body: "#E6B1B4", ear: "#F2E1C9", cheek: "#DA6B6D", strap: "#EADDC4", clip: "#C9A35B", accent: "#D5566C"},
    {id: "charcoal", name: "Charcoal grey", body: "#51565D", ear: "#ECE3D3", cheek: "#8FCBA8", strap: "#1B1B1E", clip: "#7C7F86", accent: "#2FA57A"},
    {id: "blue",     name: "Royal blue",    body: "#2449B8", ear: "#E6E8EE", cheek: "#E9EBF1", strap: "#1B1B1E", clip: "#7C7F86", accent: "#2449B8"},
  ];
  const BLACK = "#1E1E22";
  /* millimetres -> scene units: the body is 44 mm tall = 1.743 units, its base at y = -0.80 */
  const RS = window.ReoSpec, SP = RS.SPEC, U = 1.743 / SP.body.h, YC = -0.80 + SP.body.h / 2 * U;
  const X = mm => mm * U, Y = mm => YC + mm * U;
  const toU = pts => pts.map(([x, y]) => [X(x), Y(y)]);
  const lin = c => new T.Color(c).convertSRGBToLinear();

  /* ---------- shared textures ---------- */
  let layerNormal = null;
  function layerLines() {           // fine horizontal print lines as a normal map
    if (layerNormal) return layerNormal;
    const c = document.createElement("canvas"); c.width = 8; c.height = 256; const x = c.getContext("2d");
    for (let y = 0; y < 256; y++) { const s = Math.sin(y / 256 * Math.PI * 2 * 64); const ny = 128 + s * 34; x.fillStyle = `rgb(128,${ny | 0},255)`; x.fillRect(0, y, 8, 1); }
    layerNormal = new T.CanvasTexture(c); layerNormal.wrapS = layerNormal.wrapT = T.RepeatWrapping; return layerNormal;
  }

  /* ---------- geometry ---------- */
  function bodyGeometry() {                         // the sphere, reshaped by reo_spec.js
    const g = new T.SphereGeometry(1, 120, 90), p = g.attributes.position;
    for (let i = 0; i < p.count; i++) { const q = RS.bodyPoint(p.getX(i), p.getY(i), p.getZ(i)); p.setXYZ(i, X(q[0]), Y(q[1]), q[2] * U); }
    g.computeVertexNormals();
    return g;
  }
  /* cut the screen opening out of the body (the screen sits 5 mm deep, inside black walls) */
  const HOLE = {cx: 0, cy: Y(SP.screen.y), hw: X(SP.screen.w / 2), hh: X(SP.screen.h / 2), r: X(SP.screen.r)};
  function cutHole(mat) {
    mat.onBeforeCompile = sh => {
      sh.uniforms.uHole = {value: new T.Vector4(HOLE.cx, HOLE.cy, HOLE.hw, HOLE.hh)}; sh.uniforms.uHoleR = {value: HOLE.r};
      sh.vertexShader = sh.vertexShader.replace("#include <common>", "#include <common>\nvarying vec3 vObjPos;")
        .replace("#include <begin_vertex>", "#include <begin_vertex>\nvObjPos = position;");
      sh.fragmentShader = sh.fragmentShader.replace("#include <common>", "#include <common>\nvarying vec3 vObjPos; uniform vec4 uHole; uniform float uHoleR;")
        .replace("void main() {", "void main() {\n  vec2 q = abs(vObjPos.xy - uHole.xy) - uHole.zw + uHoleR;\n  if (vObjPos.z > 0.0 && length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - uHoleR < 0.0) discard;");
    };
    mat.customProgramCacheKey = () => "reo-hole";
    return mat;
  }
  function rr2d(ctx, x, y, w, h, r) { ctx.beginPath(); ctx.moveTo(x + r, y); ctx.arcTo(x + w, y, x + w, y + h, r); ctx.arcTo(x + w, y + h, x, y + h, r); ctx.arcTo(x, y + h, x, y, r); ctx.arcTo(x, y, x + w, y, r); ctx.closePath(); }
  /* an alpha mask in face coordinates for a plane of size w x h centred at (0, cy) */
  function alphaTex(w, h, cy, draw) {
    const c = document.createElement("canvas"); c.width = 1024; c.height = Math.round(1024 * h / w); const x = c.getContext("2d");
    x.setTransform(c.width / w, 0, 0, -c.height / h, c.width / 2, c.height / 2 + cy * c.height / h); x.fillStyle = "#fff"; draw(x);
    const t = new T.CanvasTexture(c); return t;
  }
  /* the body's front surface as a height map (z for each x, y), rasterised once from the body mesh; much faster than
     raycasting every vertex */
  const ZN = 384, ZX0 = -1.1, ZX1 = 1.1, ZY0 = -1.2, ZY1 = 1.2;
  let zgrid = null;
  function buildZ(geo) {
    const p = geo.attributes.position, ix = geo.index, zg = new Float32Array(ZN * ZN).fill(-9);
    const gx = x => (x - ZX0) / (ZX1 - ZX0) * (ZN - 1), gy = y => (y - ZY0) / (ZY1 - ZY0) * (ZN - 1);
    for (let i = 0; i < ix.count; i += 3) {
      const A = ix.getX(i), B = ix.getX(i + 1), C = ix.getX(i + 2);
      const az = p.getZ(A), bz = p.getZ(B), cz = p.getZ(C); if (az < 0 && bz < 0 && cz < 0) continue;
      const ax = gx(p.getX(A)), ay = gy(p.getY(A)), bx = gx(p.getX(B)), by = gy(p.getY(B)), cx = gx(p.getX(C)), cy = gy(p.getY(C));
      const det = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy); if (Math.abs(det) < 1e-9) continue;
      const x0 = Math.max(0, Math.floor(Math.min(ax, bx, cx))), x1 = Math.min(ZN - 1, Math.ceil(Math.max(ax, bx, cx)));
      const y0 = Math.max(0, Math.floor(Math.min(ay, by, cy))), y1 = Math.min(ZN - 1, Math.ceil(Math.max(ay, by, cy)));
      for (let y = y0; y <= y1; y++) for (let x = x0; x <= x1; x++) {
        const w1 = ((by - cy) * (x - cx) + (cx - bx) * (y - cy)) / det, w2 = ((cy - ay) * (x - cx) + (ax - cx) * (y - cy)) / det, w3 = 1 - w1 - w2;
        if (w1 < -1e-3 || w2 < -1e-3 || w3 < -1e-3) continue;
        const z = w1 * az + w2 * bz + w3 * cz, k = y * ZN + x; if (z > zg[k]) zg[k] = z;
      }
    }
    zgrid = zg;
  }
  function zAt(x, y) {
    const fx = Math.min(ZN - 1.001, Math.max(0, (x - ZX0) / (ZX1 - ZX0) * (ZN - 1))), fy = Math.min(ZN - 1.001, Math.max(0, (y - ZY0) / (ZY1 - ZY0) * (ZN - 1)));
    const i = fx | 0, j = fy | 0, u = fx - i, v = fy - j, g = (a, b) => { const z = zgrid[b * ZN + a]; return z < -8 ? 0.5 : z; };
    return (g(i, j) * (1 - u) + g(i + 1, j) * u) * (1 - v) + (g(i, j + 1) * (1 - u) + g(i + 1, j + 1) * u) * v;
  }
  /* a tube that follows a closed outline drawn on the body's front, lifted off the surface */
  function drapedTube(pts, lift, radius) {
    const v = pts.map(([x, y]) => new T.Vector3(x, y, zAt(x, y) + lift));
    return new T.TubeGeometry(new T.CatmullRomCurve3(v, true), pts.length * 2, radius, 10, true);
  }
  /* the inside walls of the screen recess: from the mask's top surface straight down to the flat screen */
  function recessWalls(pts, lift, zs) {
    const pos = [], idx = [], n = pts.length;
    pts.forEach(([x, y]) => { pos.push(x, y, zAt(x, y) + lift, x, y, zs); });
    for (let i = 0; i < n; i++) { const a = i * 2, b = ((i + 1) % n) * 2; idx.push(a, a + 1, b, b, a + 1, b + 1); }
    const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.setIndex(idx); g.computeVertexNormals();
    return g;
  }
  /* drape a flat geometry onto the body's front surface, lifted by `lift` */
  function drape(geo, lift) {
    const p = geo.attributes.position;
    for (let i = 0; i < p.count; i++) p.setZ(i, zAt(p.getX(i), p.getY(i)) + lift + p.getZ(i));
    geo.computeVertexNormals();
    return geo;
  }

  /* ---------- the screen ---------- */
  function drawFace(ctx, frames, frame, glow, W, H) {
    ctx.fillStyle = "#040506"; ctx.fillRect(0, 0, W, H);
    const sx = W / 128, sy = sx, oy = (H - 64 * sy) / 2;
    ctx.save(); ctx.translate(0, oy);
    ctx.fillStyle = glow;
    if (!frames) { ctx.beginPath(); ctx.arc(W * .37, 32 * sy, 12 * sy, 0, 7); ctx.arc(W * .63, 32 * sy, 12 * sy, 0, 7); ctx.fill(); ctx.restore(); return; }
    const o = frame * 1024, d = Math.max(1, sx * .84);
    for (let y = 0; y < 64; y++) for (let xb = 0; xb < 16; xb++) {
      const b = frames[o + y * 16 + xb]; if (!b) continue;
      for (let k = 0; k < 8; k++) if (b & (0x80 >> k)) ctx.fillRect((xb * 8 + k) * sx, y * sy, d, d);
    }
    ctx.restore();
  }

  const named = (n, m) => { m.name = n; return m; };
  const cache = {}; const G = (k, f) => cache[k] || (cache[k] = f());   // geometry shared by every Reo on the page
  function create(colour, opts = {}) {
    const group = new T.Group(), pivot = new T.Group(); group.add(pivot);
    const mats = {
      body: cutHole(new T.MeshStandardMaterial({color: lin(colour.body), roughness: 0.78, metalness: 0, normalMap: layerLines(), normalScale: new T.Vector2(0.18, 0.18)})),
      black: new T.MeshStandardMaterial({color: lin(BLACK), roughness: 0.62}),
      ear: new T.MeshStandardMaterial({color: lin(colour.ear), roughness: 0.75}),
      cheek: new T.MeshStandardMaterial({color: lin(colour.cheek), roughness: 0.7}),
      strap: new T.MeshStandardMaterial({color: lin(colour.strap), roughness: 0.9}),
      metal: new T.MeshStandardMaterial({color: lin(colour.clip), roughness: 0.28, metalness: 0.95}),
    };
    mats.body.normalMap.repeat.set(1, 1);
    // body
    const body = new T.Mesh(G("body", () => { const g = bodyGeometry(); buildZ(g); return g; }), mats.body); pivot.add(body);
    // ears: black rim (a flattened bun) + coloured inside, tilted outwards like the photos
    [-1, 1].forEach(s => {
      const ear = new T.Group();
      const E = SP.ear, er = X(E.r), ei = X(E.inner);
      const rim = new T.Mesh(G("earRim", () => new T.SphereGeometry(er, 40, 28)), mats.black); rim.scale.set(1, 1, X(E.d / 2) / er); ear.add(rim);
      const inner = new T.Mesh(G("earIn", () => new T.SphereGeometry(ei, 32, 20)), mats.ear); inner.scale.set(1, 1, X(E.d / 2) * .55 / ei);
      inner.position.set(-s * X(E.shift), -X(E.shift), X(E.d / 2) * .62); ear.add(inner);
      ear.position.set(s * X(E.x), Y(E.y), -0.06); ear.rotation.z = -s * 0.28; pivot.add(ear);
    });
    // mask: the peanut-shaped black bezel, standing SP.mask.lip proud of the body, following its curve
    const M = SP.mask, lip = X(M.lip), maskPts = toU(RS.maskOutline(28)), holePts = toU(RS.openingOutline(10));
    const mx0 = X(-(SP.screen.w / 2 + M.side + 1)), mx1 = -mx0, my0 = Y(SP.screen.y - SP.screen.h / 2 - M.bottom - 1.5), my1 = Y(SP.screen.y + SP.screen.h / 2 + M.top + 1);
    const mw = mx1 - mx0, mh = my1 - my0, mcy = (my0 + my1) / 2;
    const mPlane = new T.PlaneGeometry(mw, mh, 120, 64); mPlane.translate(0, mcy, 0);
    const mTex = G("maskTex", () => alphaTex(mw, mh, mcy, ctx => {
      ctx.beginPath(); maskPts.forEach(([x, y], k) => k ? ctx.lineTo(x, y) : ctx.moveTo(x, y)); ctx.closePath(); ctx.fill();
      ctx.globalCompositeOperation = "destination-out"; ctx.beginPath(); holePts.forEach(([x, y], k) => k ? ctx.lineTo(x, y) : ctx.moveTo(x, y)); ctx.closePath(); ctx.fill();
    }));
    const maskMat = mats.black.clone(); maskMat.alphaMap = mTex; maskMat.alphaTest = 0.5;
    pivot.add(named("mask", new T.Mesh(G("mask", () => drape(mPlane, lip)), maskMat)));
    pivot.add(named("mask", new T.Mesh(G("maskRim", () => drapedTube(maskPts, lip - X(M.edge) * .7, X(M.edge))), mats.black)));      // rounded outer edge
    pivot.add(named("mask", new T.Mesh(G("holeRim", () => drapedTube(holePts, lip - X(.25), X(.45))), mats.black)));                 // rounded lip of the opening
    // the screen: flat, SP.screen.recess mm below the mask's surface, inside black walls
    const zs = zAt(HOLE.cx, HOLE.cy) + lip - X(SP.screen.recess);
    const wallMat = new T.MeshStandardMaterial({color: lin("#141417"), roughness: 0.7, side: T.DoubleSide});
    pivot.add(named("mask", new T.Mesh(G("walls", () => recessWalls(holePts, lip, zs)), wallMat)));
    const SW = 512, SH = Math.round(512 * SP.screen.h / SP.screen.w);
    const sc = document.createElement("canvas"); sc.width = SW; sc.height = SH; const sctx = sc.getContext("2d");
    const stex = new T.CanvasTexture(sc); stex.encoding = T.sRGBEncoding; stex.anisotropy = 4;
    const screen = new T.Mesh(G("screen", () => { const g = new T.PlaneGeometry(X(SP.screen.w), X(SP.screen.h)); g.translate(HOLE.cx, HOLE.cy, zs); return g; }),
      new T.MeshBasicMaterial({map: stex, toneMapped: false})); pivot.add(named("mask", screen));
    const glass = new T.Mesh(screen.geometry, new T.MeshPhysicalMaterial({color: 0xffffff, transparent: true, opacity: 0.08, roughness: 0.05, clearcoat: 1}));
    glass.position.z = 0.004; pivot.add(named("mask", glass));
    // cheeks
    [-1, 1].forEach(s => {
      const g = new T.CircleGeometry(X(SP.cheek.rx), 40); g.scale(1, SP.cheek.ry / SP.cheek.rx, 1); g.translate(s * X(SP.cheek.x), Y(SP.cheek.y), 0);
      pivot.add(new T.Mesh(G("cheek" + s, () => drape(g, 0.006)), mats.cheek));
    });
    // engraved name
    const lc = document.createElement("canvas"); lc.width = 256; lc.height = 96; const lx = lc.getContext("2d");
    const ltex = new T.CanvasTexture(lc);
    const lh = X(SP.label.h) * 96 / 50, lGeo = new T.PlaneGeometry(lh * 256 / 96, lh, 10, 4); lGeo.translate(0, Y(SP.label.y), 0);
    const label = new T.Mesh(G("label", () => drape(lGeo, 0.004)), new T.MeshBasicMaterial({map: ltex, transparent: true, depthWrite: false})); pivot.add(label);
    function drawLabel() {
      lx.clearRect(0, 0, 256, 96); lx.font = "900 70px Nunito, Arial Rounded MT Bold, sans-serif"; lx.textAlign = "center"; lx.textBaseline = "middle";
      const dark = colour.id === "charcoal" || colour.id === "blue";
      lx.fillStyle = dark ? "rgba(255,255,255,.16)" : "rgba(255,255,255,.5)"; lx.fillText("REO", 128, 52);
      lx.fillStyle = new T.Color(colour.body).lerp(new T.Color(0), dark ? 0.45 : 0.36).getStyle(); lx.fillText("REO", 128, 49);
      ltex.needsUpdate = true;
    }
    drawLabel();
    // top loop + split ring
    const loopMat = mats.body.clone(); loopMat.onBeforeCompile = () => {}; loopMat.customProgramCacheKey = () => "loop"; mats.loop = loopMat;
    const loop = new T.Mesh(G("loop", () => new T.TorusGeometry(X(SP.loop.r), X(SP.loop.t), 14, 32, Math.PI)), loopMat); loop.position.set(0, Y(SP.loop.y), -0.02); pivot.add(loop);
    const ring = new T.Mesh(G("ring", () => new T.TorusGeometry(X(SP.ring.r), X(SP.ring.t), 12, 40)), mats.metal); ring.position.set(0.02, Y(SP.ring.y), -0.02); ring.rotation.set(0.2, 1.2, 0); pivot.add(ring);
    // lanyard (two strands) to a carabiner, hanging down the right side
    const strapGroup = new T.Group(); pivot.add(strapGroup);
    if (opts.strap !== false) {
      for (let k = 0; k < 2; k++) {
        const o = k * 0.085;
        const curve = new T.CatmullRomCurve3([new T.Vector3(0.1, Y(SP.ring.y), -0.05), new T.Vector3(0.7 + o, Y(SP.ring.y) - 0.02, -0.25), new T.Vector3(1.18 + o, 0.55, -0.3),
          new T.Vector3(1.28 + o, -0.25, -0.15), new T.Vector3(1.22 + o * .5, -0.95, 0.05)]);
        strapGroup.add(new T.Mesh(G("strap" + k, () => new T.TubeGeometry(curve, 64, 0.048, 10, false)), mats.strap));
      }
      const r = 0.16, L = 0.5;          // carabiner: a stadium-shaped metal loop
      const pts = []; for (let a = 0; a <= 64; a++) { const t = a / 64 * Math.PI * 2; const y = Math.sin(t) > 0 ? L / 2 : -L / 2; pts.push(new T.Vector3(Math.cos(t) * r, Math.sin(t) * r + y, 0)); }
      const carab = new T.Mesh(G("carab", () => new T.TubeGeometry(new T.CatmullRomCurve3(pts, true), 80, 0.045, 12, true)), mats.metal);
      carab.position.set(1.25, -1.25, 0.05); carab.rotation.set(0.2, 0.5, 0.25); strapGroup.add(carab);
    }

    let face = 0, frameOverride = null, glow = "#eef6ff", lastFrame = -1;
    function update(t) {
      const F = window.REO_FACES;
      let fr = 0;
      if (frameOverride !== null) fr = frameOverride;
      else if (F && F.faces[face]) { const s = F.faces[face].seq; fr = s[Math.floor(t / (F.faces[face].ms || 100)) % s.length]; }
      if (fr !== lastFrame || !F) { drawFace(sctx, F && F.frames, fr, glow, SW, SH); stex.needsUpdate = true; lastFrame = fr; }
    }
    return {
      group, pivot, screenCanvas: sc, screenCtx: sctx, screenTexture: stex, strap: strapGroup,
      update,
      setFace(i) { face = i; frameOverride = null; lastFrame = -1; },
      showText(lines) {        // draw a message on the screen (pixel font), until setFace() is called
        frameOverride = -2; lastFrame = -2;
        const oy = (SH - 256) / 2;
        sctx.fillStyle = "#040506"; sctx.fillRect(0, 0, SW, SH); sctx.fillStyle = glow; sctx.textAlign = "center";
        sctx.font = "28px Silkscreen, monospace"; if (lines[1]) { sctx.fillText(lines[0], 256, oy + 64); sctx.fillRect(40, oy + 84, 432, 4); }
        sctx.font = "54px Silkscreen, monospace"; sctx.fillText(lines[1] || lines[0], 256, oy + (lines[1] ? 172 : 148)); stex.needsUpdate = true;
      },
      setColour(c) {
        colour = c;
        mats.body.color.copy(lin(c.body)); mats.loop.color.copy(lin(c.body)); mats.ear.color.copy(lin(c.ear)); mats.cheek.color.copy(lin(c.cheek));
        mats.strap.color.copy(lin(c.strap)); mats.metal.color.copy(lin(c.clip)); drawLabel();
      },
      tweenColour(c, k) {      // 0..1 blend towards c (for smooth colour changes)
        const mix = (m, a, b) => m.color.copy(lin(a)).lerp(lin(b), k);
        mix(mats.body, colour.body, c.body); mix(mats.loop, colour.body, c.body); mix(mats.ear, colour.ear, c.ear); mix(mats.cheek, colour.cheek, c.cheek);
        mix(mats.strap, colour.strap, c.strap); mix(mats.metal, colour.clip, c.clip);
        if (k >= 1) { colour = c; drawLabel(); }
      },
      get colour() { return colour; },
    };
  }

  /* a soft round contact shadow to put under each Reo */
  function shadow(size = 2.6, alpha = 0.32) {
    const c = document.createElement("canvas"); c.width = c.height = 128; const x = c.getContext("2d");
    const g = x.createRadialGradient(64, 64, 2, 64, 64, 64); g.addColorStop(0, `rgba(20,8,16,${alpha})`); g.addColorStop(1, "rgba(20,8,16,0)");
    x.fillStyle = g; x.fillRect(0, 0, 128, 128);
    const m = new T.Mesh(new T.PlaneGeometry(size, size * 0.42), new T.MeshBasicMaterial({map: new T.CanvasTexture(c), transparent: true, depthWrite: false}));
    m.rotation.x = -Math.PI / 2; return m;
  }

  /* studio lights shared by every view */
  function lights(scene) {
    scene.add(new T.HemisphereLight(0xfff4ee, 0x6a5560, 0.7));
    const key = new T.DirectionalLight(0xffffff, 1.0); key.position.set(-3, 5, 6); scene.add(key);
    const fill = new T.DirectionalLight(0xffe6d8, 0.35); fill.position.set(4, 1, 4); scene.add(fill);
    const rim = new T.DirectionalLight(0xffffff, 0.6); rim.position.set(2, 3, -5); scene.add(rim);
  }

  window.Reo3D = {COLOURS, create, shadow, lights, cutHole, SPEC: SP, U, Y};
})();
