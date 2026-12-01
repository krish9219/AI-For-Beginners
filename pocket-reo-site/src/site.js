/* Pocket Reo site: tabs (hash router), smooth scroll, GSAP scroll scenes, one shared WebGL canvas with several 3D views,
   particles, and the small interactive demos. Data (faces, photos, clips, app shots) comes from window.SITE_DATA. */
(() => {
"use strict";
const $ = (s, r = document) => r.querySelector(s), $$ = (s, r = document) => [...r.querySelectorAll(s)];
const D = window.SITE_DATA || {};
const T = window.THREE, R3 = window.Reo3D;
const reduce = matchMedia("(prefers-reduced-motion: reduce)").matches;
const finePointer = matchMedia("(pointer: fine)").matches;
const mobile = () => innerWidth < 861;
const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
const lerp = (a, b, k) => a + (b - a) * k;
const seg = (p, a, b) => clamp((p - a) / (b - a));           // 0..1 progress of p inside [a, b]
const ease = k => k < .5 ? 4 * k * k * k : 1 - Math.pow(-2 * k + 2, 3) / 2;
const esc = s => String(s).replace(/[&<>"]/g, c => ({"&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;"}[c]));
if (reduce) document.documentElement.classList.add("reduce");

/* ---------------------------------------------------------------- seller details (fill these in) */
const SELLER = Object.assign({
  waitlistUrl: "",   // the Google Apps Script web app URL (tools/waitlist-apps-script.gs) that saves signups to your sheet
  name: "",          // your name (Pocket Reo is sold by an independent creator)
  city: "",          // city and state, e.g. "Bengaluru, Karnataka" (the repair address is sent by email, not shown)
  email: "", phone: "",
  orderUrl: "",      // your checkout link: the Order buttons go here once it is set
  appUrl: "",        // where to download Reo One
}, D.seller || {});

/* ---------------------------------------------------------------- face frames */
let FACES = null;
async function decodeFaces() {
  try {
    const bin = Uint8Array.from(atob(D.frames), c => c.charCodeAt(0));
    const buf = await new Response(new Blob([bin]).stream().pipeThrough(new DecompressionStream("gzip"))).arrayBuffer();
    FACES = window.REO_FACES = {faces: D.faces, frames: new Uint8Array(buf)};
  } catch (e) { FACES = null; }
}
const GLOW = [238, 246, 255];
function paintFrame(ctx, fr) {                     // one 128 x 64 frame into a 128 x 64 canvas
  const img = ctx.createImageData(128, 64), d = img.data;
  if (!FACES) { ctx.fillStyle = "#040506"; ctx.fillRect(0, 0, 128, 64); return; }
  const o = fr * 1024, F = FACES.frames;
  for (let i = 0; i < 8192; i++) {
    const on = F[o + (i >> 3)] & (0x80 >> (i & 7)), p = i * 4;
    d[p] = on ? GLOW[0] : 4; d[p + 1] = on ? GLOW[1] : 5; d[p + 2] = on ? GLOW[2] : 6; d[p + 3] = 255;
  }
  ctx.putImageData(img, 0, 0);
}
function paintText(ctx, lines) {                   // tiny pixel text on a 128 x 64 screen
  ctx.fillStyle = "#040506"; ctx.fillRect(0, 0, 128, 64); ctx.fillStyle = "rgb(238,246,255)"; ctx.textAlign = "center"; ctx.textBaseline = "middle";
  if (lines.length > 1) { ctx.font = "8px Silkscreen, monospace"; ctx.fillText(lines[0], 64, 17); ctx.font = "14px Silkscreen, monospace"; ctx.fillText(lines[1], 64, 40); }
  else { ctx.font = "13px Silkscreen, monospace"; ctx.fillText(lines[0], 64, 33); }
}
const frameAt = (face, t) => { if (!FACES) return 0; const f = FACES.faces[face]; return f.seq[Math.floor(t / (f.ms || 100)) % f.seq.length]; };

/* small animated face screens (loader, mini Reos, bento strip): animated only while on screen */
const screens = new Set();
const screenIO = new IntersectionObserver(es => es.forEach(e => { const s = e.target._screen; if (s) s.vis = e.isIntersecting; }));
function addScreen(canvas, face) {
  const s = {ctx: canvas.getContext("2d"), face, last: -1, text: null, vis: false, canvas};
  canvas._screen = s; screens.add(s); screenIO.observe(canvas); return s;
}
function tickScreens(t) {
  screens.forEach(s => {
    if (!s.vis) return;
    if (s.text) { if (s.last !== -2) { paintText(s.ctx, s.text); s.last = -2; } return; }
    const fr = frameAt(s.face, t); if (fr !== s.last) { paintFrame(s.ctx, fr); s.last = fr; }
  });
}

/* ---------------------------------------------------------------- colour state: your Reo (A) and theirs (B) */
const COL = R3.COLOURS;
let colour = 2, colourB = 4;                           // Blush pink for you, Royal blue for your person
const colourListeners = [], colourBListeners = [];
function applyColourVars(i) {
  const c = COL[i], st = document.documentElement.style;
  st.setProperty("--shell", c.body); st.setProperty("--ear", c.ear); st.setProperty("--acc", c.accent);
  st.setProperty("--acc-2", mix(c.accent, "#ffffff", .35));
  $$("[data-colour-name]").forEach(e => e.textContent = c.name);
  $$('[data-swatches="a"] .sw').forEach(b => b.setAttribute("aria-pressed", String(+b.dataset.c === i)));
  $$(".mini-reo").forEach(m => { if (m.dataset.c === undefined || m.dataset.c === "sel") setMini(m, i); });
  const meta = $('meta[name="theme-color"]'); if (meta) meta.content = c.accent;
}
function setColour(i) { if (i === colour) return; colour = i; applyColourVars(i); colourListeners.forEach(f => f(i)); }
function setColourB(i) {
  if (i === colourB) return; colourB = i;
  const n = $("#colourNameB"); if (n) n.textContent = COL[i].name;
  $$('[data-swatches="b"] .sw').forEach(b => b.setAttribute("aria-pressed", String(+b.dataset.c === i)));
  colourBListeners.forEach(f => f(i));
}
function mix(a, b, k) { const A = new T.Color(a), B = new T.Color(b); return "#" + A.lerp(B, k).getHexString(); }
function setMini(m, i) { const c = COL[i]; m.style.setProperty("--b", c.body); m.style.setProperty("--e", c.ear); m.style.setProperty("--k", c.cheek); }
/* a flat Reo (same outline as the app icon) with a live screen */
function makeMini(m) {
  const M = D.mini; let cv = $("canvas", m);
  if (!cv) { cv = document.createElement("canvas"); cv.width = 128; cv.height = 64; }
  if (M) {
    m.insertAdjacentHTML("afterbegin", M.svg);
    const [l, t, r, b] = M.screen.map(parseFloat);
    Object.assign(cv.style, {left: l + "%", top: t + "%", width: (r - l) + "%", height: (b - t) + "%"});
  }
  m.appendChild(cv);
  const c = m.dataset.c; setMini(m, c === undefined || c === "sel" ? colour : +c);
  return cv;
}
function buildSwatches() {
  $$("[data-swatches]").forEach(box => {
    const sel = box.dataset.swatches === "b" ? colourB : colour;
    box.innerHTML = COL.map((c, i) => `<button class="sw" data-c="${i}" style="--b:${c.body};--e:${c.ear}" aria-label="${c.name}" title="${c.name}" aria-pressed="${i === sel}"></button>`).join("");
  });
  document.addEventListener("click", e => {
    const b = e.target.closest(".sw"); if (!b) return;
    const box = b.closest("[data-swatches]");
    (box && box.dataset.swatches === "b" ? setColourB : setColour)(+b.dataset.c);
    burstAt(e.clientX, e.clientY, "spark", 14);
  });
}

/* ---------------------------------------------------------------- 2D effects layer (cursor trail, bursts) */
const fx = $("#fx"), fctx = fx.getContext("2d");
const fparts = [];
function sizeFx() { const d = Math.min(devicePixelRatio, 2); fx.width = innerWidth * d; fx.height = innerHeight * d; fctx.setTransform(d, 0, 0, d, 0, 0); }
function heartPath(c, x, y, s) {
  c.beginPath(); c.moveTo(x, y + s * .3);
  c.bezierCurveTo(x, y, x - s * .5, y, x - s * .5, y + s * .3); c.bezierCurveTo(x - s * .5, y + s * .6, x, y + s * .8, x, y + s);
  c.bezierCurveTo(x, y + s * .8, x + s * .5, y + s * .6, x + s * .5, y + s * .3); c.bezierCurveTo(x + s * .5, y, x, y, x, y + s * .3); c.fill();
}
function starPath(c, x, y, s) { c.beginPath(); for (let k = 0; k < 8; k++) { const a = k * Math.PI / 4, r = k % 2 ? s * .22 : s; c.lineTo(x + Math.cos(a) * r, y + Math.sin(a) * r); } c.closePath(); c.fill(); }
function burstAt(x, y, kind = "heart", n = 12) {
  if (reduce) return;
  const cols = [COL[colour].accent, COL[colour].body, "#ffffff", COL[colour].ear];
  for (let i = 0; i < n; i++) {
    const a = -Math.PI / 2 + (Math.random() - .5) * Math.PI * 1.4, v = 2 + Math.random() * 5;
    fparts.push({x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v, life: 1, decay: .012 + Math.random() * .014, s: kind === "heart" ? 10 + Math.random() * 12 : 4 + Math.random() * 6,
      kind, col: cols[i % cols.length], rot: Math.random() * 6, g: kind === "heart" ? -.02 : .12});
  }
}
function trail(x, y) {
  if (reduce) return;
  fparts.push({x, y, vx: (Math.random() - .5) * .8, vy: (Math.random() - .5) * .8 + .3, life: 1, decay: .03, s: 2 + Math.random() * 3.5, kind: "spark", col: Math.random() < .5 ? COL[colour].accent : "#ffffff", rot: 0, g: .02});
}
function tickFx() {
  fctx.clearRect(0, 0, innerWidth, innerHeight);
  for (let i = fparts.length - 1; i >= 0; i--) {
    const p = fparts[i]; p.x += p.vx; p.y += p.vy; p.vy += p.g; p.vx *= .985; p.life -= p.decay;
    if (p.life <= 0) { fparts.splice(i, 1); continue; }
    fctx.globalAlpha = Math.min(1, p.life * 1.4); fctx.fillStyle = p.col;
    if (p.kind === "heart") { fctx.save(); fctx.translate(p.x, p.y); fctx.rotate(Math.sin(p.rot + p.life * 4) * .3); heartPath(fctx, 0, -p.s / 2, p.s); fctx.restore(); }
    else starPath(fctx, p.x, p.y, p.s * p.life);
  }
  fctx.globalAlpha = 1;
}

/* ---------------------------------------------------------------- pointer (gentle parallax only; the normal cursor stays) */
const mouse = {x: innerWidth / 2, y: innerHeight / 2, nx: 0, ny: 0};
function initCursor() {
  addEventListener("pointermove", e => { mouse.x = e.clientX; mouse.y = e.clientY; mouse.nx = e.clientX / innerWidth * 2 - 1; mouse.ny = e.clientY / innerHeight * 2 - 1; }, {passive: true});
}
function tickCursor() {}

/* ---------------------------------------------------------------- WebGL: one canvas, many views */
const glCanvas = $("#gl");
let renderer = null;
try {
  renderer = new T.WebGLRenderer({canvas: glCanvas, antialias: true, alpha: true, powerPreference: "high-performance"});
  renderer.outputEncoding = T.sRGBEncoding; renderer.setClearColor(0x000000, 0); renderer.localClippingEnabled = true;
} catch (e) { renderer = null; }
const views = {};          // name -> {el, scene, camera, update(t, dt, rect)}
function sizeGL() {
  if (!renderer) return;
  renderer.setPixelRatio(Math.min(devicePixelRatio, mobile() ? 1.5 : 1.75));
  renderer.setSize(innerWidth, innerHeight, false);
}
function renderViews(t, dt) {
  if (!renderer) return;
  renderer.setScissorTest(false); renderer.clear(); renderer.setScissorTest(true);
  for (const k in views) {
    const v = views[k]; if (!v.el.isConnected) continue;
    const r = v.el.getBoundingClientRect();
    if (r.width < 2 || r.height < 2 || r.bottom < 0 || r.top > innerHeight || r.right < 0 || r.left > innerWidth) { v.visible = false; continue; }
    v.visible = true;
    const y = innerHeight - r.bottom;
    renderer.setViewport(r.left, y, r.width, r.height); renderer.setScissor(r.left, y, r.width, r.height);
    v.camera.aspect = r.width / r.height; v.camera.updateProjectionMatrix();
    v.update(t, dt, r);
    renderer.render(v.scene, v.camera);
  }
}
function newView(name, fov = 30) {
  const el = $(`[data-view="${name}"]`);
  const scene = new T.Scene(); R3.lights(scene);
  const camera = new T.PerspectiveCamera(fov, 1, .1, 100); camera.position.set(0, .4, 8); camera.lookAt(0, 0, 0);
  const v = {el, scene, camera, update: () => {}, visible: false}; views[name] = v; return v;
}
/* the px size of one world unit at distance d, for point sprites */
const pxPerUnit = (v, r) => r.height * renderer.getPixelRatio() / (2 * Math.tan(T.MathUtils.degToRad(v.camera.fov) / 2));

/* soft point sprites (bokeh, hearts, sparks) with per-point size, colour and alpha */
const spriteTex = {};
function makeSprite(kind) {
  if (spriteTex[kind]) return spriteTex[kind];
  const c = document.createElement("canvas"); c.width = c.height = 64; const x = c.getContext("2d"); x.fillStyle = "#fff";
  if (kind === "dot") { const g = x.createRadialGradient(32, 32, 0, 32, 32, 32); g.addColorStop(0, "rgba(255,255,255,1)"); g.addColorStop(.35, "rgba(255,255,255,.6)"); g.addColorStop(1, "rgba(255,255,255,0)"); x.fillStyle = g; x.fillRect(0, 0, 64, 64); }
  else if (kind === "ring") { x.strokeStyle = "#fff"; x.lineWidth = 4; x.beginPath(); x.arc(32, 32, 24, 0, 7); x.stroke(); }
  else if (kind === "heart") heartPath(x, 32, 8, 50);
  else starPath(x, 32, 32, 30);
  return spriteTex[kind] = new T.CanvasTexture(c);
}
function makePoints(n, kind, additive) {
  const g = new T.BufferGeometry();
  g.setAttribute("position", new T.BufferAttribute(new Float32Array(n * 3), 3));
  g.setAttribute("aSize", new T.BufferAttribute(new Float32Array(n), 1));
  g.setAttribute("aAlpha", new T.BufferAttribute(new Float32Array(n), 1));
  g.setAttribute("aColor", new T.BufferAttribute(new Float32Array(n * 3).fill(1), 3));
  const m = new T.ShaderMaterial({
    uniforms: {map: {value: makeSprite(kind)}, scale: {value: 400}},
    vertexShader: "attribute float aSize; attribute float aAlpha; attribute vec3 aColor; varying float vA; varying vec3 vC; uniform float scale;" +
      "void main(){ vA = aAlpha; vC = aColor; vec4 mv = modelViewMatrix * vec4(position, 1.0); gl_PointSize = aSize * scale / -mv.z; gl_Position = projectionMatrix * mv; }",
    fragmentShader: "uniform sampler2D map; varying float vA; varying vec3 vC;" +
      "void main(){ vec4 t = texture2D(map, vec2(gl_PointCoord.x, 1.0 - gl_PointCoord.y)); gl_FragColor = vec4(vC * t.rgb, t.a * vA); if (gl_FragColor.a < .01) discard; }",
    transparent: true, depthWrite: false, blending: additive ? T.AdditiveBlending : T.NormalBlending,
  });
  const p = new T.Points(g, m); p.frustumCulled = false; return p;
}
/* a pool of short-lived particles */
function emitter(scene, n, kind, additive) {
  const pts = makePoints(n, kind, additive); scene.add(pts);
  const P = Array.from({length: n}, () => ({life: 0}));
  let next = 0;
  const pos = pts.geometry.attributes.position, size = pts.geometry.attributes.aSize, alpha = pts.geometry.attributes.aAlpha, col = pts.geometry.attributes.aColor;
  return {
    pts,
    emit(o) {
      const p = P[next]; next = (next + 1) % n;
      Object.assign(p, {x: 0, y: 0, z: 0, vx: 0, vy: 0, vz: 0, g: 0, drag: .98, life: 1, decay: .02, size: .2, c: "#ffffff", grow: 0}, o);
      const c = new T.Color(p.c); p.r = c.r; p.gg = c.g; p.b = c.b;
    },
    update(dt, scale) {
      pts.material.uniforms.scale.value = scale;
      const k = Math.min(dt, 50) / 16.7;
      P.forEach((p, i) => {
        if (p.life > 0) {
          p.x += p.vx * k; p.y += p.vy * k; p.z += p.vz * k; p.vy += p.g * k; p.vx *= p.drag; p.vy *= p.drag; p.vz *= p.drag; p.life -= p.decay * k;
        }
        const a = Math.max(0, p.life);
        pos.setXYZ(i, p.x || 0, p.y || 0, p.z || 0); size.setX(i, (p.size || 0) * (1 + (p.grow || 0) * (1 - a))); alpha.setX(i, Math.min(1, a * 1.6)); col.setXYZ(i, p.r || 1, p.gg || 1, p.b || 1);
      });
      pos.needsUpdate = size.needsUpdate = alpha.needsUpdate = col.needsUpdate = true;
    },
  };
}
/* a field of slowly drifting bokeh that never dies */
function bokeh(scene, n, box, colours, kind = "dot", additive = true) {
  const pts = makePoints(n, kind, additive); scene.add(pts);
  const pos = pts.geometry.attributes.position, size = pts.geometry.attributes.aSize, alpha = pts.geometry.attributes.aAlpha, col = pts.geometry.attributes.aColor;
  const P = Array.from({length: n}, (_, i) => ({x: (Math.random() - .5) * box[0], y: (Math.random() - .5) * box[1], z: (Math.random() - .5) * box[2] + (box[3] || 0),
    s: .06 + Math.pow(Math.random(), 3) * .5, sp: .15 + Math.random() * .5, ph: Math.random() * 6.28, a: .15 + Math.random() * .55, ci: i % colours.length}));
  function recolour(cs) { P.forEach((p, i) => { const c = new T.Color(cs[p.ci % cs.length]); col.setXYZ(i, c.r, c.g, c.b); }); col.needsUpdate = true; }
  recolour(colours);
  return {
    pts, recolour,
    update(t, scale, par = 0) {
      pts.material.uniforms.scale.value = scale;
      P.forEach((p, i) => {
        let y = p.y + ((t * .00012 * p.sp) % box[1]); if (y > box[1] / 2) y -= box[1];
        pos.setXYZ(i, p.x + Math.sin(t * .0004 * p.sp + p.ph) * .25, y, p.z);
        size.setX(i, p.s); alpha.setX(i, p.a * (.6 + .4 * Math.sin(t * .001 * p.sp + p.ph)));
      });
      pos.needsUpdate = size.needsUpdate = alpha.needsUpdate = true;
    },
  };
}

/* a Reo that can be spun by dragging and patted by tapping */
function grabbable(el, state, onTap) {
  let down = null;
  el.addEventListener("pointerdown", e => { down = {x: e.clientX, y: e.clientY, t: performance.now(), yaw: state.yaw}; el.setPointerCapture(e.pointerId); });
  el.addEventListener("pointermove", e => {
    if (!down) return; const dx = e.clientX - down.x;
    if (Math.abs(dx) > 4) { state.dragging = true; state.yaw = down.yaw + dx * .012; state.vel = (e.movementX || 0) * .012; }
  });
  const up = e => {
    if (!down) return;
    if (!state.dragging && performance.now() - down.t < 350 && onTap) onTap(e);
    state.dragging = false; down = null;
  };
  el.addEventListener("pointerup", up); el.addEventListener("pointercancel", up);
}
/* squash and stretch when patted */
function pat(reo, state, x, y) {
  state.squash = 1; reo.setFace(3); clearTimeout(state.patT);
  state.patT = setTimeout(() => reo.setFace(state.restFace || 0), 2600);
  burstAt(x, y, "heart", 14); chirp();
}
function squashScale(state, dt) { state.squash = Math.max(0, (state.squash || 0) - dt * .0022); const s = state.squash; return 1 + Math.sin(s * Math.PI * 3) * s * .09; }

/* ---------------------------------------------------------------- scenes */
const reos = [], reosB = [];             // Reos in your colour, and in theirs
const tweenTo = (r, c) => { if (r._tw) r._tw.kill(); const st = {k: 0}; r._tw = gsap.to(st, {k: 1, duration: .8, ease: "power2.inOut", onUpdate: () => r.tweenColour(c, st.k)}); };
colourListeners.push(i => reos.forEach(r => tweenTo(r, COL[i])));
colourBListeners.push(i => reosB.forEach(r => tweenTo(r, COL[i])));
const built = {};
const wait = ms => new Promise(r => setTimeout(r, ms));
const cap1 = t => t.charAt(0) + t.slice(1).toLowerCase();
const TAN15 = Math.tan(Math.PI / 12);

/* two Reos facing each other, and something (a heart or a glowing message) that flies between them */
function pairScene(v) {
  const a = R3.create(COL[colour], {strap: false}), b = R3.create(COL[colourB], {strap: false});
  reos.push(a); reosB.push(b); v.scene.add(a.group, b.group);
  const shA = R3.shadow(2.6, .42), shB = R3.shadow(2.6, .42); v.scene.add(shA, shB);
  const trail = emitter(v.scene, 260, "dot", true), hearts = emitter(v.scene, 90, "heart"), stars = emitter(v.scene, 90, "star", true);
  const core = makePoints(1, "dot", true); v.scene.add(core);
  const P = {a, b, shA, shB, fly: null, buzz: {a: 0, b: 0}, pat: {a: 0, b: 0}, gap: 1.25, scale: .85, lastEmit: 0};
  P.reo = w => w === "a" ? a : b;
  P.send = (from, kind = "heart", dur = 1250) => new Promise(res => { P.fly = {from, kind, t0: performance.now(), dur, res}; });
  P.burst = (w, kind = "heart", n = 10) => {
    const g = P.reo(w).group;
    for (let i = 0; i < n; i++) (kind === "heart" ? hearts : stars).emit({x: g.position.x + (Math.random() - .5) * 1.2 * P.scale, y: g.position.y + .6 * P.scale, z: .9,
      vx: (Math.random() - .5) * .035, vy: .02 + Math.random() * .03, decay: .013, size: (kind === "heart" ? .2 : .15) + Math.random() * .14,
      c: i % 3 === 0 ? "#ffffff" : (kind === "heart" ? COL[colour].accent : "#fff3b0"), grow: kind === "heart" ? 0 : .6});
  };
  P.patIt = (w, face = 3, back) => { const r = P.reo(w); r.setFace(face); P.pat[w] = performance.now() + 600; P.burst(w, "heart", 10); chirp(); if (back !== undefined) setTimeout(() => r.setFace(back), 2400); };
  P.layout = (t, gap, scale, yaw = .38) => {
    P.gap = gap; P.scale = scale;
    const bz = w => P.buzz[w] > t ? Math.sin(t * .09) * .07 : 0;
    a.group.position.set(-gap, Math.sin(t * .0018) * .05, 0); b.group.position.set(gap, Math.sin(t * .0018 + 1.3) * .05, 0);
    a.group.rotation.set(0, yaw + mouse.nx * .12, bz("a")); b.group.rotation.set(0, -yaw + mouse.nx * .12, bz("b"));
    [["a", a], ["b", b]].forEach(([w, r]) => { const k = Math.max(0, (P.pat[w] - t) / 600); r.group.scale.setScalar(scale * (1 + Math.sin(k * Math.PI * 3) * k * .08)); });
    shA.position.set(-gap, -.81 * scale, 0); shB.position.set(gap, -.81 * scale, 0); shA.scale.setScalar(scale); shB.scale.setScalar(scale);
  };
  P.update = (t, dt, r) => {
    const ca = core.geometry.attributes;
    if (P.fly) {
      const f = P.fly, k = clamp((performance.now() - f.t0) / f.dur), e = ease(k), sgn = f.from === "a" ? 1 : -1;
      const x = sgn * lerp(-P.gap, P.gap, e), y = .35 * P.scale + Math.sin(e * Math.PI) * 1.0, z = .7 + Math.sin(e * Math.PI) * .5;
      const c = new T.Color(f.kind === "heart" ? COL[colour].accent : "#ffe3ea");
      ca.position.setXYZ(0, x, y, z); ca.aSize.setX(0, f.kind === "heart" ? 0 : .55); ca.aAlpha.setX(0, 1); ca.aColor.setXYZ(0, c.r, c.g, c.b);
      if (!reduce && t - P.lastEmit > 16) {
        P.lastEmit = t;
        for (let i = 0; i < 3; i++) trail.emit({x: x + (Math.random() - .5) * .08, y: y + (Math.random() - .5) * .08, z, vx: (Math.random() - .5) * .006, vy: (Math.random() - .5) * .006, decay: .035, size: .07 + Math.random() * .16, c: i ? COL[colour].accent : "#ffffff"});
        if (f.kind === "heart") hearts.emit({x, y, z, decay: .45, size: .36, c: COL[colour].accent});
      }
      if (k >= 1) { P.fly = null; ca.aAlpha.setX(0, 0); f.res(); }
    } else ca.aAlpha.setX(0, 0);
    ca.position.needsUpdate = ca.aSize.needsUpdate = ca.aAlpha.needsUpdate = ca.aColor.needsUpdate = true;
    const sc = pxPerUnit(v, r); core.material.uniforms.scale.value = sc; trail.update(dt, sc); hearts.update(dt, sc); stars.update(dt, sc);
    a.update(t); b.update(t + 400);
  };
  P.side = (e, el) => { const rc = el.getBoundingClientRect(); return e.clientX < rc.left + rc.width / 2 ? "a" : "b"; };
  return P;
}
/* frame both Reos: pull the camera back until both fit across, and the arc fits above */
function fitPair(v, P, lookY = .2, minD = 5.4) {
  const W2 = P.gap + 1.1 * P.scale, d = Math.max(minD, W2 / (TAN15 * v.camera.aspect) * 1.06, 1.5 / TAN15);
  v.camera.position.set(mouse.nx * -.25, .55 - mouse.ny * .1, d); v.camera.lookAt(0, lookY, 0);
}
/* "You" / "Your person" labels under the two Reos */
const tmpV = new T.Vector3();
function placeLabels(v, P, la, lb, r) {
  [[la, P.a], [lb, P.b]].forEach(([l, reo]) => {
    if (!l) return;
    tmpV.set(reo.group.position.x, -1.0 * P.scale - .08, 0).project(v.camera);
    l.style.transform = `translate(${(tmpV.x * .5 + .5) * r.width}px, ${(-tmpV.y * .5 + .5) * r.height}px) translate(-50%, 0)`;
    l.style.opacity = reo.group.visible ? 1 : 0;
  });
}

/* Home hero: the pair, sending hearts back and forth */
function buildHero() {
  const v = newView("hero"); if (!v.el) return;
  const P = pairScene(v);
  const back = bokeh(v.scene, mobile() ? 60 : 120, [12, 8, 6, -3], [COL[colour].body, COL[colour].accent, "#ffffff", COL[colourB].body]);
  colourListeners.push(i => back.recolour([COL[i].body, COL[i].accent, "#ffffff", COL[colourB].body]));
  const rest = {a: 0, b: 6};
  P.a.setFace(rest.a); P.b.setFace(rest.b);
  v.el.addEventListener("click", e => { const w = P.side(e, v.el); P.patIt(w, 3, rest[w]); });
  let next = 1600, who = "a", busy = false, intro = 0;
  async function exchange() {
    busy = true; const s = who, o = s === "a" ? "b" : "a";
    P.reo(s).setFace(3); await P.send(s, "heart", 1300);
    P.buzz[o] = performance.now() + 700; P.reo(o).setFace(3); P.burst(o, "heart", 10);
    await wait(1900); P.reo(s).setFace(rest[s]); P.reo(o).setFace(rest[o]); who = o; busy = false;
  }
  v.update = (t, dt, r) => {
    intro = Math.min(1, intro + dt / 1400); const ei = ease(intro), m = r.width < 700;
    if (!busy && t > next && v.visible && !reduce) { next = t + 5200; exchange(); }
    P.layout(t, m ? 1.12 : 1.3, (m ? .9 : .95) * (.72 + .28 * ei), .42);
    fitPair(v, P, .25, 5.6);
    back.pts.position.set(mouse.nx * .5, -mouse.ny * .3, 0); back.update(t, pxPerUnit(v, r));
    P.update(t, dt, r);
  };
}

/* Home "Try it": press a message, watch it fly over, see the reply */
function buildDemo() {
  const v = newView("demo"); if (!v.el) return;
  const P = pairScene(v);
  const la = $(".try-stage .who-a"), lb = $(".try-stage .who-b"), cap = $("#tryCap"), btns = $$("#tryButtons button");
  const idle = () => { P.a.setFace(0); P.b.setFace(6); };
  idle();
  let running = false, played = false;
  const say = txt => { cap.textContent = txt; if (!reduce) gsap.fromTo(cap, {opacity: 0, y: 8}, {opacity: 1, y: 0, duration: .35}); };
  const ding = () => { tone(880, .12); tone(1175, .14, .1); };
  async function msg(text, reply, o = {}) {
    P.a.showText(["SENDING", text]); say(o.s1 || `You sent "${cap1(text)}".`);
    tone(660, .1); await P.send("a", o.kind || "orb", 1300);
    P.buzz.b = performance.now() + 800; ding();
    P.b.showText(["FROM YOU", text]); say(o.s2 || `Their Reo buzzed and showed "${cap1(text)}".`);
    await wait(1500);
    if (o.faceB !== undefined) { P.b.setFace(o.faceB); P.burst("b", o.burstB || "heart", 10); }
    await wait(1000);
    P.b.showText(["SENDING", reply]); say(o.s3 || `They sent "${cap1(reply)}" back.`);
    await P.send("b", o.kindBack || "heart", 1300);
    P.buzz.a = performance.now() + 800; ding();
    P.a.showText(["FROM THEM", reply]); await wait(1400);
    if (o.faceA !== undefined) { P.a.setFace(o.faceA); P.burst("a", o.burstA || "heart", 10); }
    say(o.s4 || "That's it. Try another one.");
  }
  const ACTS = {
    hug: () => msg("BIG HUG!", "LOVE YOU", {kind: "heart", faceB: 3, faceA: 3, s2: "Their Reo buzzed and showed your hug.", s3: 'They loved it, and sent "Love you" back.', s4: "A hug, from one keyring to the other. Try another."}),
    miss: () => msg("MISS YOU", "MISS YOU", {faceB: 28, faceA: 24, burstA: "star", s2: 'Their Reo buzzed: "Miss you".', s3: "They miss you too.", s4: "Little words, sent from your keys."}),
    hi: () => msg("HI!", "HI!", {faceB: 2, faceA: 9, burstB: "star", burstA: "star", s4: "A hello, without picking up your phone."}),
    night: () => msg("GOOD NIGHT", "GOOD NIGHT", {faceB: 26, faceA: 1, burstB: "star", burstA: "star", s4: "Sweet dreams. Both Reos nod off."}),
    game: async () => {
      P.a.showText(["SENDING", "WANNA PLAY?"]); say('You asked: "Wanna play?"');
      tone(660, .1); await P.send("a", "orb", 1200); P.buzz.b = performance.now() + 800; ding();
      P.b.showText(["GAME", "LET'S PLAY!"]); say("They said yes. Rock, paper, scissors!");
      await wait(1400);
      for (const n of ["3", "2", "1"]) { P.a.showText([n]); P.b.showText([n]); tone(520, .1); await wait(650); }
      const H = ["ROCK", "PAPER", "SCISSORS"], x = Math.floor(Math.random() * 3), y = Math.floor(Math.random() * 3);
      P.a.showText(["YOU", H[x]]); P.b.showText(["THEM", H[y]]); await wait(1400);
      if (x === y) { P.a.setFace(9); P.b.setFace(9); say(`Both picked ${H[x].toLowerCase()}. It's a draw!`); }
      else if ((x - y + 3) % 3 === 1) { P.a.setFace(27); P.burst("a", "star", 16); P.b.setFace(10); say(`${cap1(H[x])} beats ${H[y].toLowerCase()}. You win!`); }
      else { P.b.setFace(27); P.burst("b", "star", 16); P.a.setFace(10); say(`${cap1(H[y])} beats ${H[x].toLowerCase()}. They win. Rematch?`); }
      await wait(1200);
    },
  };
  async function run(name) {
    if (running || !ACTS[name]) return; running = true; played = true;
    const btn = btns.find(b => b.dataset.act === name);
    btns.forEach(b => { b.disabled = b !== btn; b.setAttribute("aria-pressed", String(b === btn)); });
    try { await ACTS[name](); } finally {
      await wait(1800); idle();
      btns.forEach(b => { b.disabled = false; b.setAttribute("aria-pressed", "false"); }); running = false;
    }
  }
  btns.forEach(b => b.addEventListener("click", () => run(b.dataset.act)));
  v.el.addEventListener("click", e => { const w = P.side(e, v.el); P.patIt(w, 3, running ? undefined : (w === "a" ? 0 : 6)); });
  v.autoplay = () => { if (!played && !reduce) setTimeout(() => { if (!played) run("hug"); }, 500); };
  v.update = (t, dt, r) => {
    const m = r.width < 700;
    P.layout(t, m ? 1.05 : 1.4, m ? .82 : .92, .32);
    fitPair(v, P, .3, 5.6);
    placeLabels(v, P, la, lb, r); P.update(t, dt, r);
  };
}

/* Features: one Reo you can spin, pat, and dress in any of the 36 faces */
function buildPlay() {
  const v = newView("play"); if (!v.el) return;
  const reo = R3.create(COL[colour]); reos.push(reo); v.scene.add(reo.group);
  const sh = R3.shadow(3, .35); sh.position.y = -1.02; v.scene.add(sh);
  const hearts = emitter(v.scene, 40, "heart");
  const st = {yaw: -.4, vel: 0, restFace: 0};
  grabbable(v.el, st, e => { pat(reo, st, e.clientX, e.clientY); for (let i = 0; i < 8; i++) hearts.emit({x: (Math.random() - .5), y: .6, z: .8, vx: (Math.random() - .5) * .04, vy: .03 + Math.random() * .03, decay: .012, size: .2, c: i % 2 ? COL[colour].accent : "#fff"}); });
  v.reo = reo; v.st = st;
  v.update = (t, dt, r) => {
    if (!st.dragging) { st.yaw += st.vel; st.vel *= .94; st.yaw = lerp(st.yaw, -.3 + Math.sin(t * .0006) * .3, .02); }
    reo.group.rotation.y = st.yaw; const s = squashScale(st, dt); reo.group.scale.set(s, s, s);
    reo.group.position.y = Math.sin(t * .0016) * .06;
    v.camera.position.set(0, .5, 7.2); v.camera.lookAt(0, .05, 0);
    hearts.update(dt, pxPerUnit(v, r)); reo.update(t);
  };
}

/* Buy: your pair, in the two colours you pick (or just one) */
function buildBuy() {
  const v = newView("buy"); if (!v.el) return;
  const P = pairScene(v);
  const back = bokeh(v.scene, 70, [10, 8, 5, -2.5], ["#ffffff", COL[colour].body, COL[colour].accent]);
  colourListeners.push(i => back.recolour(["#ffffff", COL[i].body, COL[i].accent]));
  const la = $("#buyWhoA"), lb = $("#buyWhoB");
  P.a.setFace(3); P.b.setFace(3);
  let next = 2500, busy = false, single = 0;
  v.n = 2;
  v.el.addEventListener("click", e => { const w = v.n === 1 ? "a" : P.side(e, v.el); P.patIt(w, 3); });
  v.update = (t, dt, r) => {
    single = lerp(single, v.n === 1 ? 1 : 0, .1);
    const m = r.width < 600;
    P.layout(t, lerp(m ? 1.0 : 1.1, 0, single), (m ? .85 : .95) * (1 + single * .15), lerp(.35, 0, single));
    P.b.group.visible = P.shB.visible = single < .9;
    if (P.b.group.visible) P.b.group.scale.multiplyScalar(1 - single);
    fitPair(v, P, .2, 5.4);
    if (!busy && v.n === 2 && t > next && v.visible && !reduce) { next = t + 6000; busy = true; P.send("a", "heart", 1300).then(() => { P.buzz.b = performance.now() + 700; P.burst("b", "heart", 8); busy = false; }); }
    placeLabels(v, P, la, lb, r); if (lb) lb.style.opacity = v.n === 2 ? 1 : 0;
    back.update(t, pxPerUnit(v, r)); P.update(t, dt, r);
  };
}

/* ---------------------------------------------------------------- sound (tiny Web Audio chirps) */
let actx = null;
function tone(f, d, when = 0, type = "sine", vol = .08) {
  try {
    actx = actx || new (window.AudioContext || window.webkitAudioContext)();
    const o = actx.createOscillator(), g = actx.createGain(), t0 = actx.currentTime + when;
    o.type = type; o.frequency.setValueAtTime(f, t0); o.frequency.exponentialRampToValueAtTime(f * 1.5, t0 + d * .6);
    g.gain.setValueAtTime(0, t0); g.gain.linearRampToValueAtTime(vol, t0 + .01); g.gain.exponentialRampToValueAtTime(.0001, t0 + d);
    o.connect(g).connect(actx.destination); o.start(t0); o.stop(t0 + d + .05);
  } catch (e) { /* no audio */ }
}
const chirp = () => { tone(880, .12); tone(1320, .14, .09); };
const chime = () => [0, .18, .36].forEach((w, i) => tone([1046, 1318, 1568][i], .3, w, "triangle", .1));

/* ---------------------------------------------------------------- text effects */
function splitText(el) {
  if (el._split) return; el._split = true;
  const text = el.textContent.trim(); el.setAttribute("aria-label", text);
  el.innerHTML = text.split(/\s+/).map(w => `<span class="w" aria-hidden="true">${[...w].map(c => `<span class="c">${esc(c)}</span>`).join("")}</span>`).join(" ");
}
function animateSplit(el, immediate) {
  const chars = $$(".c", el);
  if (reduce) return;
  gsap.from(chars, {yPercent: 115, rotate: 6, opacity: 0, duration: .9, ease: "expo.out", stagger: .018, delay: immediate ? .15 : 0,
    scrollTrigger: immediate ? undefined : {trigger: el, start: "top 88%", once: true}});
}

/* ---------------------------------------------------------------- page scaffolding */
const lenis = (!reduce && window.Lenis) ? new Lenis({duration: 1.15, smoothWheel: true, wheelMultiplier: .95}) : null;
let current = null, ctx = null, pendingAnchor = null;
const pages = $$(".page");

function pageInit(id, el) {
  // shared: split headings, reveals, tilt, magnetic, videos
  $$(".split", el).forEach(h => { splitText(h); animateSplit(h, !!h.closest(".page-hero, .hero, .buy-panel")); });
  $$(".reveal", el).forEach((r, i) => gsap.to(r, {opacity: 1, y: 0, duration: 1, ease: "power3.out", delay: r.closest(".hero, .page-hero") ? .5 + i * .1 : 0,
    scrollTrigger: r.closest(".hero, .page-hero") ? undefined : {trigger: r, start: "top 90%", once: true}}));
  if (!reduce) $$(".game, .msec, details, .tl-step, .scard, .step3, .for-card, .does, .solo, .choose-card, .brow", el).forEach(c => gsap.from(c, {y: 50, opacity: 0, duration: 1, ease: "power3.out", scrollTrigger: {trigger: c, start: "top 92%", once: true}}));
  (INIT[id] || (() => {}))(el);
}

const INIT = {
  home(el) {
    if (!built.home) { built.home = true; buildHero(); buildDemo(); }
    if (!reduce) {
      gsap.to(".hero-copy", {yPercent: -18, opacity: .2, ease: "none", scrollTrigger: {trigger: "#hero", start: "top top", end: "bottom top", scrub: true}});
      gsap.from(".cta-pair", {scale: .7, opacity: 0, duration: 1, ease: "back.out(1.6)", scrollTrigger: {trigger: ".cta", start: "top 80%", once: true}});
    }
    ScrollTrigger.create({trigger: "#try", start: "top 55%", once: true, onEnter: () => views.demo && views.demo.autoplay()});
    ScrollTrigger.create({trigger: ".batt-rows", start: "top 85%", once: true, onEnter: () => $(".batt-rows").classList.add("in")});
    const track = $("#galTrack"), step = () => Math.max(260, track.clientWidth * .7);
    $("#galPrev").onclick = () => track.scrollBy({left: -step(), behavior: reduce ? "auto" : "smooth"});
    $("#galNext").onclick = () => track.scrollBy({left: step(), behavior: reduce ? "auto" : "smooth"});
    track.onkeydown = e => { if (e.key === "ArrowRight") { e.preventDefault(); $("#galNext").click(); } if (e.key === "ArrowLeft") { e.preventDefault(); $("#galPrev").click(); } };
  },
  how(el) {
    const path = $("#tlPath"), svg = $(".tl-line");
    const draw = () => { const h = $(".timeline").offsetHeight; svg.setAttribute("viewBox", `0 0 6 ${h}`); svg.style.height = h + "px"; path.setAttribute("d", `M3 0 L3 ${h}`); };
    draw();
    const len = () => path.getTotalLength();
    gsap.fromTo(path, {strokeDasharray: () => len(), strokeDashoffset: () => len()}, {strokeDashoffset: 0, ease: "none", scrollTrigger: {trigger: ".timeline", start: "top 60%", end: "bottom 60%", scrub: true, invalidateOnRefresh: true, onRefresh: draw}});
  },
  features(el) {
    if (!built.features) { built.features = true; buildPlay(); buildFacePick(); buildBattery(); }
    initRadar($("#radar"), true);
    initApp();
    const st = $("#nfcStage");
    if (!reduce && st) {
      const tl = gsap.timeline({repeat: -1, repeatDelay: .6, scrollTrigger: {trigger: st, start: "top 80%", toggleActions: "play pause resume pause"}});
      tl.set(".np-card", {opacity: 0, y: 30, scale: .9})
        .fromTo(".nfc-phone", {x: 20, rotate: 8}, {x: () => mobile() ? -24 : -80, rotate: -4, duration: 1, ease: "power3.inOut"})
        .fromTo(".nfc-waves i", {scale: .3, opacity: .9}, {scale: 2.2, opacity: 0, duration: 1.1, stagger: .18, ease: "power2.out"}, "-=.2")
        .to(".np-card", {opacity: 1, y: 0, scale: 1, duration: .6, ease: "back.out(2)"}, "-=.9")
        .add(() => { const s = $("#nfcStage canvas")._screen; if (s) { s.face = 3; s.last = -1; } }, "<")
        .to(".nfc-phone", {x: 20, rotate: 8, duration: 1, ease: "power3.inOut", delay: 1.4})
        .add(() => { const s = $("#nfcStage canvas")._screen; if (s) { s.face = 0; s.last = -1; } });
    }
  },
  help() { renderSeller(); },
  manual(el) { initManual(el); },
  policies() {},
  buy(el) { if (!built.buy) { built.buy = true; buildBuy(); initBuy(); } if (pendingCount) { count = pendingCount; pendingCount = 0; buyUpd(); } },
};

/* the most expressive frame of a face (most lit pixels), for still thumbnails */
function bestFrame(i) {
  let best = FACES.faces[i].seq[0], most = -1;
  new Set(FACES.faces[i].seq).forEach(fr => {
    let n = 0; const o = fr * 1024;
    for (let k = 0; k < 1024; k++) { let v = FACES.frames[o + k]; while (v) { n += v & 1; v >>= 1; } }
    if (n > most) { most = n; best = fr; }
  });
  return best;
}
/* features: face picker */
function buildFacePick() {
  const box = $("#facepick"); if (!box || !FACES) return;
  const name = document.createElement("p"); name.className = "facename"; name.setAttribute("aria-live", "polite"); box.after(name);
  box.innerHTML = FACES.faces.map((f, i) => `<button aria-label="${esc(f.name)}" title="${esc(f.name)}" data-i="${i}" aria-pressed="${i === 0}"><canvas width="128" height="64"></canvas></button>`).join("");
  $$("button", box).forEach((b, i) => {
    const c = $("canvas", b).getContext("2d"); paintFrame(c, bestFrame(i));
    let live = null;
    b.addEventListener("mouseenter", () => { const s = addScreen($("canvas", b), i); s.vis = true; live = s; });
    b.addEventListener("mouseleave", () => { if (live) { screens.delete(live); screenIO.unobserve(live.canvas); live = null; } });
    b.addEventListener("click", () => {
      $$("button", box).forEach(x => x.setAttribute("aria-pressed", String(x === b)));
      const v = views.play; if (v) { v.reo.setFace(i); v.st.restFace = i; v.st.squash = .6; }
      name.textContent = FACES.faces[i].name; chirp();
    });
  });
  name.textContent = FACES.faces[0].name;
}

/* features: battery calculator (the firmware's battery model, as in the manual) */
const MODES = [
  {name: "Normal", on: 1.9, off: 2.1, check: "every 3 s", feats: [["Messages checked", "every 3 s"], ["Games and animation", "Yes"], ["Pick-up wake", "Yes"], ["Screen", "Full brightness"]]},
  {name: "Battery saver", on: 3.4, off: 3.7, check: "every 6 s", feats: [["Messages checked", "every 6 s"], ["Games and animation", "Yes, no auto-play"], ["Pick-up wake", "Yes"], ["Screen", "Dimmer, shorter"]]},
  {name: "Deep saver", on: 10.3, off: 11.3, check: "every 20 s", feats: [["Messages checked", "every 20 s"], ["Games and animation", "Essentials only"], ["Pick-up wake", "No, tap to wake"], ["Screen", "Dim, short"]]},
];
let mode = 0;
function buildBattery() {
  const box = $("#modes"); if (!box) return;
  box.innerHTML = MODES.map((m, i) => `<button data-m="${i}" aria-pressed="${i === 0}">${m.name}<small>~${m.on} days</small></button>`).join("");
  box.addEventListener("click", e => { const b = e.target.closest("button"); if (!b) return; mode = +b.dataset.m; updateBattery(); });
  $("#beacon").addEventListener("change", updateBattery);
  updateBattery();
}
function updateBattery() {
  const m = MODES[mode], on = $("#beacon").checked, d = on ? m.on : m.off;
  $$("#modes button").forEach((b, i) => { b.setAttribute("aria-pressed", String(i === mode)); $("small", b).textContent = "~" + (on ? MODES[i].on : MODES[i].off) + " days"; });
  const o = {v: parseFloat($("#days").textContent) || 0};
  gsap.to(o, {v: d, duration: .8, ease: "power2.out", onUpdate: () => $("#days").textContent = o.v.toFixed(1).replace(/\.0$/, "")});
  gsap.to("#batFill", {width: (8 + d / 11.3 * 92) + "%", duration: .9, ease: "power3.out"});
  $("#rangeTxt").textContent = `${m.name}${on ? ", Find my Reo on" : ", Find my Reo off"}: about ${d} days.`;
  $("#featList").innerHTML = m.feats.map(([k, v]) => `<li><span>${k}</span><b>${v}</b></li>`).join("");
}

/* radar (features page + bento card) */
const radars = [];
function initRadar(cv, main) {
  if (!cv || cv._radar) return; cv._radar = true;
  const r = {cv, ctx: cv.getContext("2d"), ring: 0, main};
  radars.push(r);
  if (main) {
    $("#ringBtn").addEventListener("click", () => {
      r.ring = performance.now(); chime();
      const box = $("#radarReo"); box.classList.add("ring");
      const s = $("canvas", box)._screen; if (s) s.text = ["HERE I AM!"];
      setTimeout(() => { box.classList.remove("ring"); if (s) { s.text = null; s.last = -1; } }, 3400);
      if (navigator.vibrate) navigator.vibrate([80, 60, 80]);
      const b = $("#ringBtn").getBoundingClientRect(); burstAt(b.left + b.width / 2, b.top, "spark", 18);
    });
  }
}
function tickRadars(t) {
  radars.forEach(r => {
    const cv = r.cv, w = cv.clientWidth, h = cv.clientHeight; if (!w || !h) return;
    const rect = cv.getBoundingClientRect(); if (rect.bottom < 0 || rect.top > innerHeight) return;
    const d = Math.min(devicePixelRatio, 2); if (cv.width !== Math.round(w * d)) { cv.width = Math.round(w * d); cv.height = Math.round(h * d); }
    const x = r.ctx, cx = w / 2, cy = h / 2, R = Math.min(w, h) / 2 - 4;
    x.setTransform(d, 0, 0, d, 0, 0); x.clearRect(0, 0, w, h);
    const acc = COL[colour].accent, dark = r.main || cv.closest(".solo-art");
    x.strokeStyle = dark ? "rgba(255,255,255,.14)" : "rgba(0,0,0,.1)"; x.lineWidth = 1;
    for (let k = 1; k <= 4; k++) { x.beginPath(); x.arc(cx, cy, R * k / 4, 0, 7); x.stroke(); }
    // sweep
    const a = t * .0016;
    const g = x.createConicGradient ? x.createConicGradient(a, cx, cy) : null;
    if (g) { g.addColorStop(0, acc + "88"); g.addColorStop(.18, acc + "00"); g.addColorStop(1, acc + "00"); x.fillStyle = g; x.beginPath(); x.arc(cx, cy, R, 0, 7); x.fill(); }
    // signal: grows as you "walk closer"
    const near = .55 + .4 * Math.sin(t * .0007);
    x.fillStyle = acc + "33"; x.beginPath(); x.arc(cx, cy, R * near, 0, 7); x.fill();
    x.strokeStyle = acc; x.lineWidth = 2; x.beginPath(); x.arc(cx, cy, R * near, 0, 7); x.stroke();
    // ringing waves
    if (r.ring && t - r.ring < 3400) for (let k = 0; k < 3; k++) { const q = ((t - r.ring) / 900 + k / 3) % 1; x.globalAlpha = 1 - q; x.strokeStyle = "#fff"; x.lineWidth = 3; x.beginPath(); x.arc(cx, cy, R * .2 + R * .8 * q, 0, 7); x.stroke(); x.globalAlpha = 1; }
    if (!r.main) { x.fillStyle = "#fff"; x.beginPath(); x.arc(cx, cy, 5, 0, 7); x.fill(); }
  });
}

/* app page: screenshots that cycle, with a 3D tilt */
let appTimer = null;
function initApp() {
  const shots = D.shots || [], img = $("#appShot"), items = $$(".app-item");
  if (!img) return;
  let i = 0;
  const show = k => {
    i = (k + items.length) % items.length; items.forEach((b, j) => b.classList.toggle("on", j === i));
    const s = shots[i] || shots[0]; if (!s) return;
    gsap.to(img, {opacity: 0, scale: .96, duration: .2, onComplete: () => { img.src = s.src; img.alt = "Reo One app: " + s.label; gsap.to(img, {opacity: 1, scale: 1, duration: .35}); }});
    clearTimeout(appTimer); appTimer = setTimeout(() => current === "features" && show(i + 1), 4000);
  };
  items.forEach((b, j) => b.onclick = () => show(j));
  show(0);
  const ph = $(".phone-frame"), box = $(".app-phone");
  box.onpointermove = e => { const r = box.getBoundingClientRect(); gsap.to(ph, {rotateY: ((e.clientX - r.left) / r.width - .5) * 18, rotateX: -((e.clientY - r.top) / r.height - .5) * 14, duration: .6}); };
  box.onpointerleave = () => gsap.to(ph, {rotateY: 0, rotateX: 0, duration: .8});
  const al = $("[data-app-link]"); if (al && SELLER.appUrl) al.innerHTML = `<a class="link" href="${esc(SELLER.appUrl)}">Download Reo One</a>`;
}

/* manual: table of contents, scroll spy, search */
function initManual(el) {
  const toc = $("#toc"), secs = $$(".msec", el);
  if (!toc._built) {
    toc._built = true;
    secs.forEach(s => { const a = document.createElement("a"); a.href = "#" + s.id; a.textContent = $("h3", s).textContent.replace(/^\d+\.\s*/, ""); a.dataset.sec = s.id; toc.appendChild(a); });
    toc.addEventListener("click", e => { const a = e.target.closest("a"); if (!a) return; e.preventDefault(); scrollToEl($("#" + a.dataset.sec)); });
    secs.forEach(s => s._html = s.innerHTML);
    const empty = document.createElement("p"); empty.className = "m-empty"; empty.hidden = true; empty.textContent = "Nothing found. Try another word, or see Support."; $("#mbody").appendChild(empty);
    $("#msearch").addEventListener("input", e => {
      const q = e.target.value.trim().toLowerCase(); let n = 0;
      secs.forEach(s => {
        s.innerHTML = s._html;
        const hit = !q || s.textContent.toLowerCase().includes(q); s.hidden = !hit; if (hit) n++;
        if (q && hit) markText(s, q);
      });
      empty.hidden = n > 0; ScrollTrigger.refresh();
    });
  }
  secs.forEach(s => ScrollTrigger.create({trigger: s, start: "top 40%", end: "bottom 40%", onToggle: x => x.isActive && $$("a", toc).forEach(a => {
    a.classList.toggle("on", a.dataset.sec === s.id);
    if (a.dataset.sec === s.id && mobile()) toc.scrollTo({left: a.offsetLeft - 120, behavior: "smooth"});
  })}));
}
function markText(root, q) {
  const w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT), hits = [];
  while (w.nextNode()) { const n = w.currentNode; if (n.nodeValue.toLowerCase().includes(q)) hits.push(n); }
  hits.forEach(n => {
    const i = n.nodeValue.toLowerCase().indexOf(q), m = document.createElement("mark");
    const after = n.splitText(i); after.splitText(q.length); m.textContent = after.nodeValue; after.replaceWith(m);
  });
}

/* help: contact details (only the ones that are filled in) */
function renderSeller() {
  const rows = [["Made by", SELLER.name], ["Based in", SELLER.city], ["Email", SELLER.email], ["Phone / WhatsApp", SELLER.phone]].filter(r => r[1]);
  $("#seller").innerHTML = rows.length ? rows.map(([k, v]) => `<li><span>${k}</span><b>${esc(v)}</b></li>`).join("")
    : '<li class="soon">Our phone, WhatsApp and email will be here very soon, together with online ordering.</li>';
}

/* buy: a pair (default) or just one */
const PRICE = 1999, REGULAR = 2999;           // early bird price, and the regular price after the first 100 Reos
const COD_ADVANCE = 299, COD_FEE = 99, WRAP = 99;  // cash on delivery: paid now to confirm, and the charge; gift wrap per order
let count = 2, pendingCount = 0, buyUpd = null, payMode = "online";
const inr = n => "₹" + n.toLocaleString("en-IN");
function initBuy() {
  const opts = $$(".opt"), soon = $("#wlForm");
  const totalNow = () => count * PRICE + ($("#giftWrap").checked ? WRAP : 0) + (payMode === "cod" ? COD_FEE : 0);
  const pick = () => {
    const what = count === 2 ? `${COL[colour].name} for you and ${COL[colourB].name} for them` : COL[colour].name;
    const extras = [$("#giftWrap").checked ? "gift wrapped" : "", $("#giftNote").checked ? "with a gift note" : ""].filter(Boolean).join(", ");
    const pay = payMode === "cod" ? `cash on delivery (₹${COD_ADVANCE} now, ${inr(totalNow() - COD_ADVANCE)} on delivery)` : "paid online";
    return `Your pick: ${what}${extras ? ", " + extras : ""}. ${inr(totalNow())}, ${pay}, free shipping.`;
  };
  const upd = () => {
    opts.forEach(o => o.setAttribute("aria-checked", String(+o.dataset.n === count)));
    $("#theirBox").hidden = count === 1;
    const tot = totalNow();
    $("#sumLine").textContent = count === 2 ? "2 × Pocket Reo (a pair)" : "1 × Pocket Reo";
    $("#subtotal").textContent = inr(count * REGULAR); $("#saving").textContent = "−" + inr(count * (REGULAR - PRICE)); $("#total").textContent = inr(tot);
    $("#wrapRow").hidden = !$("#giftWrap").checked; $("#codRow").hidden = payMode !== "cod"; $("#splitRow").hidden = payMode !== "cod";
    $("#payLater").textContent = inr(tot - COD_ADVANCE);
    $$(".popt").forEach(o => o.setAttribute("aria-checked", String(o.dataset.pay === payMode)));
    $("#giftNoteBox").hidden = !$("#giftNote").checked;
    $("#boxLine").textContent = count === 2 ? "2 Pocket Reos and 2 USB-A to USB-C charging cables." : "1 Pocket Reo and 1 USB-A to USB-C charging cable.";
    $("#buyWhoA").textContent = count === 2 ? "Yours" : "Your Reo";
    if (views.buy) views.buy.n = count;
    if (!soon.hidden) $("#orderPick").textContent = pick();
    gsap.fromTo("#total", {scale: 1.15}, {scale: 1, duration: .4, ease: "back.out(3)"});
  };
  opts.forEach(o => o.onclick = () => { count = +o.dataset.n; upd(); });
  $$(".popt").forEach(o => o.onclick = () => { payMode = o.dataset.pay; upd(); });
  $("#giftWrap").onchange = upd; $("#giftNote").onchange = upd;
  $("#giftText").oninput = () => { $("#giftCount").textContent = $("#giftText").value.length; };
  buyUpd = upd;
  colourListeners.push(() => { if (!soon.hidden) $("#orderPick").textContent = pick(); });
  colourBListeners.push(() => { if (!soon.hidden) $("#orderPick").textContent = pick(); });
  const ob = $("#orderBtn");
  if (SELLER.orderUrl) { ob.href = SELLER.orderUrl; ob.removeAttribute("data-link"); $("#orderBtn span").textContent = "Order now"; $(".wl-why").hidden = true; }
  else initWaitlist(ob, pick);
  upd();
}

/* waitlist: count the click, then a small name + email form saved to the Google Sheet */
const WL_KEY = "pocketreo-waitlist";
const wlStored = () => { try { return localStorage.getItem(WL_KEY) || ""; } catch (e) { return ""; } };
function wlPost(body) {
  const ctl = new AbortController(), timer = setTimeout(() => ctl.abort(), 12000);
  return fetch(SELLER.waitlistUrl, {method: "POST", headers: {"Content-Type": "text/plain;charset=utf-8"}, body: JSON.stringify(body), signal: ctl.signal})
    .then(r => r.json()).finally(() => clearTimeout(timer));
}
function initWaitlist(ob, pick) {
  const form = $("#wlForm"), done = $("#wlDone"), msg = $("#wlMsg"), btn = $("#wlSubmit");
  let counted = false;
  const showDone = email => { form.hidden = true; $("#wlDoneEmail").textContent = email; done.hidden = false; };
  ob.addEventListener("click", e => {
    e.preventDefault();
    if (!counted && SELLER.waitlistUrl) { counted = true; wlPost({action: "click"}).catch(() => {}); }   // one click per visit is counted
    const known = wlStored();
    if (known) { showDone(known); return; }
    $("#orderPick").textContent = pick(); form.hidden = false;
    gsap.fromTo(form, {opacity: 0, y: 10}, {opacity: 1, y: 0, duration: .4});
    setTimeout(() => $("#wlName").focus({preventScroll: true}), 300);
  });
  form.addEventListener("submit", async e => {
    e.preventDefault();
    const name = $("#wlName").value.trim(), email = $("#wlEmail").value.trim();
    msg.classList.remove("ok");
    if (!name) { msg.textContent = "Please add your name."; $("#wlName").focus(); return; }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email)) { msg.textContent = "Please check your email address."; $("#wlEmail").focus(); return; }
    if (!SELLER.waitlistUrl) { msg.textContent = "The waitlist isn't connected yet. Please try again soon."; return; }
    btn.disabled = true; msg.textContent = "Adding you…";
    try {
      const r = await wlPost({action: "join", name, email, website: $("#wlWebsite").value});
      if (!r || !r.ok) throw new Error(r && r.error || "failed");
      try { localStorage.setItem(WL_KEY, email); } catch (err) { /* private mode: fine */ }
      showDone(email); burstAt(innerWidth / 2, innerHeight / 2, "heart", 16);
    } catch (err) {
      msg.textContent = "Couldn't add you just now. Please check your connection and try again.";
    } finally { btn.disabled = false; }
  });
}

/* ---------------------------------------------------------------- videos */
const CLIPS = {
  hello: ["Hello!", "Switch it on and it wakes up"], pat: ["Pat it", "It falls in love"], pair: ["Pair two", "A little shake and they're linked"],
  message: ["Miss you", "From one keyring to the other"], find: ["Find my Reo", "Ring it, even on silent"], colours: ["Five colours", "Pick the one that's you"],
};
const clipUrl = {};
function prepareClips() {
  (D.clips || []).forEach(c => {
    try {
      const b64 = c.src.split(",")[1], bin = atob(b64), u = new Uint8Array(bin.length);
      for (let i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i);
      clipUrl[c.id] = URL.createObjectURL(new Blob([u], {type: "video/mp4"}));
    } catch (e) { clipUrl[c.id] = c.src; }
  });
  const vio = new IntersectionObserver(es => es.forEach(e => { const v = e.target; if (e.isIntersecting) { if (!reduce) v.play().catch(() => {}); } else v.pause(); }), {threshold: .25});
  const mk = (id, cls) => { const v = document.createElement("video"); v.src = clipUrl[id]; v.muted = true; v.loop = true; v.playsInline = true; v.setAttribute("playsinline", ""); v.preload = "metadata"; if (cls) v.className = cls; vio.observe(v); return v; };
  const grid = $("#vgrid");
  if (grid) Object.keys(CLIPS).forEach(id => {
    if (!clipUrl[id]) return;
    const b = document.createElement("button"); b.className = "vcard tilt"; b.setAttribute("aria-label", "Play: " + CLIPS[id][0]);
    b.appendChild(mk(id)); b.insertAdjacentHTML("beforeend", `<span class="vplay" aria-hidden="true"></span><span class="vcap"><b>${CLIPS[id][0]}</b><span>${CLIPS[id][1]}</span></span>`);
    b.onclick = () => openClip(id); grid.appendChild(b);
  });
  $$(".tl-vid[data-clip], .s3-vid[data-clip]").forEach(box => { const id = box.dataset.clip; if (clipUrl[id]) box.appendChild(mk(id)); });
  if (!Object.keys(clipUrl).length && $(".videos-sec")) $(".videos-sec").hidden = true;
}
function openClip(id) {
  const lb = $("#lightbox"), v = $("#lbVideo");
  v.src = clipUrl[id]; v.muted = false; lb.hidden = false; v.play().catch(() => {});
  if (lenis) lenis.stop();
  gsap.fromTo(lb, {opacity: 0}, {opacity: 1, duration: .3}); gsap.fromTo(v, {scale: .9}, {scale: 1, duration: .5, ease: "back.out(1.6)"});
  $(".lb-close").focus();
}
function closeClip() { const lb = $("#lightbox"), v = $("#lbVideo"); v.pause(); lb.hidden = true; if (lenis) lenis.start(); }

/* ---------------------------------------------------------------- router (tabs) */
function scrollToEl(el) {
  if (!el) return;
  if (lenis) lenis.scrollTo(el, {offset: -90, duration: 1.2}); else el.scrollIntoView({behavior: reduce ? "auto" : "smooth"});
}
function pageOf(hash) {
  const id = hash.replace(/^#/, "") || "home";
  if (pages.some(p => p.dataset.page === id)) return {page: id, anchor: null};
  const el = id && document.getElementById(id);
  if (el && el.closest(".page")) return {page: el.closest(".page").dataset.page, anchor: el};
  return {page: "home", anchor: null};
}
function setTabs(id) {
  $$(".tabs a").forEach(a => a.classList.toggle("on", a.getAttribute("href") === "#" + id));
  movePill($(".tabs a.on"));
  $$("#menu a").forEach(a => a.toggleAttribute("aria-current", a.getAttribute("href") === "#" + id));
}
function movePill(a) {
  const pill = $(".tab-pill"); if (!pill) return;
  if (!a) { pill.style.opacity = 0; return; }
  pill.style.opacity = 1; pill.style.width = a.offsetWidth + "px"; pill.style.transform = `translateX(${a.offsetLeft}px)`;
}
function show(id, anchor) {
  if (ctx) ctx.revert();
  ScrollTrigger.getAll().forEach(s => s.kill());
  pages.forEach(p => p.hidden = p.dataset.page !== id);
  current = id;
  if (lenis) lenis.scrollTo(0, {immediate: true, force: true}); window.scrollTo(0, 0);
  setTabs(id);
  const NAMES = {how: "How it works", features: "Features", help: "Help", manual: "Manual", policies: "Policies", buy: "Get a pair"};
  document.title = id === "home" ? "Pocket Reo: one for you, one for your person" : `${NAMES[id] || "Pocket Reo"} · Pocket Reo`;
  const el = pages.find(p => p.dataset.page === id);
  ctx = gsap.context(() => pageInit(id, el), el);
  ScrollTrigger.refresh();
  const target = anchor || (pendingAnchor && $(pendingAnchor)); pendingAnchor = null;
  if (target) setTimeout(() => scrollToEl(target), 120);
  $("#buybar").classList.toggle("show", id !== "buy");
}
let busy = false;
function route(first) {
  const {page, anchor} = pageOf(location.hash);
  closeMenu();
  if (page === current) { if (anchor) scrollToEl(anchor); else if (pendingAnchor) { scrollToEl($(pendingAnchor)); pendingAnchor = null; } else scrollToEl(document.body); return; }
  if (first || reduce || busy) { show(page, anchor); return; }
  busy = true;
  const cur = $("#curtain");
  gsap.timeline({onComplete: () => { busy = false; }})
    .set(cur, {visibility: "visible"})
    .fromTo(".cur-a", {yPercent: 100}, {yPercent: 0, duration: .45, ease: "power3.in"})
    .fromTo(".cur-b", {yPercent: 100}, {yPercent: 0, duration: .45, ease: "power3.in"}, "-=.33")
    .to(".cur-logo", {opacity: 1, duration: .2}, "-=.1")
    .add(() => show(page, anchor))
    .to(".cur-logo", {opacity: 0, duration: .2}, "+=.05")
    .to(".cur-b", {yPercent: -100, duration: .55, ease: "power3.out"})
    .to(".cur-a", {yPercent: -100, duration: .55, ease: "power3.out"}, "-=.45")
    .set(cur, {visibility: "hidden"});
}

/* mobile menu */
function closeMenu() { $("#menu").classList.remove("open"); $("#menu").setAttribute("aria-hidden", "true"); $("#burger").setAttribute("aria-expanded", "false"); }
function initMenu() {
  $("#burger").onclick = () => {
    const open = !$("#menu").classList.contains("open");
    $("#menu").classList.toggle("open", open); $("#menu").setAttribute("aria-hidden", String(!open)); $("#burger").setAttribute("aria-expanded", String(open));
    $$("#menu a").forEach((a, i) => a.style.transitionDelay = open ? (.12 + i * .04) + "s" : "0s");
  };
  addEventListener("keydown", e => { if (e.key === "Escape") { closeMenu(); if (!$("#lightbox").hidden) closeClip(); } });
}

/* magnetic buttons and tilt cards */
function initHover() {
  if (!finePointer || reduce) return;
  document.addEventListener("pointermove", e => {
    const m = e.target.closest(".magnetic");
    $$(".magnetic.is-mag").forEach(x => { if (x !== m) { x.classList.remove("is-mag"); gsap.to(x, {x: 0, y: 0, duration: .6, ease: "elastic.out(1,.4)"}); } });
    if (m) {
      const r = m.getBoundingClientRect(), dx = e.clientX - r.left - r.width / 2, dy = e.clientY - r.top - r.height / 2;
      m.classList.add("is-mag"); gsap.to(m, {x: dx * .25, y: dy * .35, duration: .4, ease: "power3.out"});
      m.style.setProperty("--mx", (e.clientX - r.left) + "px"); m.style.setProperty("--my", (e.clientY - r.top) + "px");
    }
    const t = e.target.closest(".tilt");
    $$(".tilt.is-tilt").forEach(x => { if (x !== t) { x.classList.remove("is-tilt"); gsap.to(x, {rotateX: 0, rotateY: 0, duration: .8, ease: "power3.out"}); } });
    if (t) {
      const r = t.getBoundingClientRect(), px = (e.clientX - r.left) / r.width - .5, py = (e.clientY - r.top) / r.height - .5;
      t.classList.add("is-tilt"); gsap.to(t, {rotateY: px * 10, rotateX: -py * 10, transformPerspective: 900, duration: .5, ease: "power3.out"});
      t.style.setProperty("--mx", (e.clientX - r.left) + "px"); t.style.setProperty("--my", (e.clientY - r.top) + "px");
    }
  }, {passive: true});
}

/* header: hide on scroll down, light-on-dark over dark sections, progress bar */
const DARK = ".hero, .try-sec, .page-hero, .feat-sec.dark, footer, #menu.open";
let lastY = 0;
function onScroll() {
  const y = scrollY, h = document.documentElement.scrollHeight - innerHeight;
  $("#progress").style.transform = `scaleX(${h > 0 ? y / h : 0})`;
  const hd = $("header#top"); if (!$("#menu").classList.contains("open")) hd.classList.toggle("hide", y > lastY + 4 && y > 300 && current !== "manual" ? true : y < lastY - 4 ? false : hd.classList.contains("hide"));
  lastY = y;
  const under = document.elementsFromPoint(innerWidth / 2, 36).find(e => !e.closest("header, #gl, #fx, #progress"));
  const dark = !!(under && under.closest(DARK));
  document.body.classList.toggle("on-night", dark);
  if (lenis && !reduce) { const v = clamp(lenis.velocity || 0, -40, 40); $$(".mq-track span").forEach(s => s.style.transform = `skewX(${-v * .25}deg)`); }
}

/* ---------------------------------------------------------------- loader */
function initLoader() {
  return $$(".ld-reo").map((m, i) => { const s = addScreen(makeMini(m), i ? 3 : 0); s.vis = true; return s; });
}
async function boot() {
  const ld = initLoader();
  const pct = $("#ldPct"); let shown = 0; const setPct = p => { shown = Math.max(shown, p); pct.textContent = Math.round(shown) + "%"; };
  setPct(10);
  await decodeFaces(); setPct(40);
  applyColourVars(colour);
  ld.forEach(s => s.last = -1);
  (D.img ? Object.entries(D.img) : []).forEach(([k, src]) => $$(`img[data-img="${k}"]`).forEach(i => { i.src = src; i.decoding = "async"; }));
  $$(".mini-reo").forEach(m => { if (m.classList.contains("ld-reo")) return; addScreen(makeMini(m), +(m.dataset.face || 0)); });
  $$(".face-art").forEach(cv => addScreen(cv, +cv.dataset.face));
  $$(".pix-strip").forEach(p => p.dataset.pix.split(",").forEach(n => { const cv = document.createElement("canvas"); cv.width = 128; cv.height = 64; p.appendChild(cv); addScreen(cv, +n); }));
  $$(".mini-radar").forEach(cv => initRadar(cv, false));
  buildSwatches(); setPct(60);
  try { await Promise.race([document.fonts.load("28px Silkscreen"), new Promise(r => setTimeout(r, 2500))]); } catch (e) { /* fonts optional */ }
  setPct(75);
  prepareClips(); setPct(90);
  sizeGL(); sizeFx(); initCursor(); initMenu(); initHover();

  // links: tabs route through the hash; feature cards also jump to their section
  document.addEventListener("click", e => {
    const a = e.target.closest("a[data-link]"); if (!a) return;
    if (a.dataset.goto) pendingAnchor = "#f-" + a.dataset.goto;
    if (a.dataset.count) { pendingCount = +a.dataset.count; if (buyUpd && current === "buy") { count = pendingCount; pendingCount = 0; buyUpd(); } }
    const href = a.getAttribute("href");
    if (href === location.hash || (href === "#home" && !location.hash)) { e.preventDefault(); route(); }
  });
  addEventListener("hashchange", () => route());
  $(".lb-close").onclick = closeClip; $("#lightbox").addEventListener("click", e => { if (e.target.id === "lightbox") closeClip(); });
  $(".tabs").addEventListener("pointerover", e => { const a = e.target.closest("a"); if (a) movePill(a); });
  $(".tabs").addEventListener("pointerleave", () => movePill($(".tabs a.on")));

  gsap.registerPlugin(ScrollTrigger);
  if (lenis) { lenis.on("scroll", () => { ScrollTrigger.update(); onScroll(); }); }
  else addEventListener("scroll", onScroll, {passive: true});
  let last = performance.now();
  gsap.ticker.add(() => {
    const now = performance.now(), dt = now - last; last = now;
    if (lenis) lenis.raf(now);
    tickCursor(); tickScreens(now); tickRadars(now); renderViews(now, dt); tickFx();
  });
  gsap.ticker.lagSmoothing(0);
  addEventListener("resize", () => { sizeGL(); sizeFx(); movePill($(".tabs a.on")); });
  route(true); setPct(100);

  // reveal the page
  const loader = $("#loader");
  gsap.timeline({delay: .25}).to(".ld-pair", {scale: .6, opacity: 0, duration: .4, ease: "back.in(2)"}).to(".ld-txt", {opacity: 0, duration: .2}, "<")
    .to(loader, {clipPath: "circle(0% at 50% 50%)", duration: .8, ease: "power3.inOut"}).add(() => { loader.remove(); ld.forEach(s => screens.delete(s)); });
}
if (!T || !R3 || !window.gsap) { document.documentElement.classList.add("no-js"); const l = document.getElementById("loader"); if (l) l.remove(); }
else boot();
})();
