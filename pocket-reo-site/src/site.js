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
  business: "", address: "", email: "", phone: "", gstin: "", grievance: "",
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

/* ---------------------------------------------------------------- colour state */
const COL = R3.COLOURS;
let colour = 2;                                        // Blush pink, like the app's default
const colourListeners = [];
function applyColourVars(i) {
  const c = COL[i], st = document.documentElement.style;
  st.setProperty("--shell", c.body); st.setProperty("--ear", c.ear); st.setProperty("--acc", c.accent);
  st.setProperty("--acc-2", mix(c.accent, "#ffffff", .35));
  $$("[data-colour-name]").forEach(e => e.textContent = c.name);
  $$(".sw").forEach(b => b.setAttribute("aria-pressed", String(+b.dataset.c === i)));
  $$(".mini-reo").forEach(m => { if (m.dataset.c === undefined || m.dataset.c === "sel") setMini(m, i); });
  const meta = $('meta[name="theme-color"]'); if (meta) meta.content = c.accent;
}
function setColour(i) { if (i === colour) return; colour = i; applyColourVars(i); colourListeners.forEach(f => f(i)); }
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
    box.innerHTML = COL.map((c, i) => `<button class="sw magnetic-sm" data-c="${i}" style="--b:${c.body};--e:${c.ear}" aria-label="${c.name}" title="${c.name}" aria-pressed="${i === colour}"></button>`).join("");
  });
  document.addEventListener("click", e => { const b = e.target.closest(".sw"); if (b) { setColour(+b.dataset.c); burstAt(e.clientX, e.clientY, "spark", 14); } });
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

/* ---------------------------------------------------------------- custom cursor */
const cur = $("#cursor"), curRing = cur && cur.querySelector("b"), curDot = cur && cur.querySelector("i"), curLbl = cur && cur.querySelector("span");
const mouse = {x: innerWidth / 2, y: innerHeight / 2, rx: innerWidth / 2, ry: innerHeight / 2, nx: 0, ny: 0, lastTrail: 0};
function initCursor() {
  addEventListener("pointermove", e => {
    mouse.x = e.clientX; mouse.y = e.clientY; mouse.nx = e.clientX / innerWidth * 2 - 1; mouse.ny = e.clientY / innerHeight * 2 - 1;
    if (finePointer && performance.now() - mouse.lastTrail > 28) { trail(e.clientX, e.clientY); mouse.lastTrail = performance.now(); }
  }, {passive: true});
  if (!finePointer || reduce) return;
  document.body.classList.add("has-cursor");
  document.addEventListener("pointerover", e => {
    const l = e.target.closest("[data-cursor]"), h = e.target.closest("a, button, summary, input, label, .vcard");
    cur.classList.toggle("label", !!l); cur.classList.toggle("hover", !l && !!h); curLbl.textContent = l ? l.dataset.cursor : "";
  });
}
function tickCursor() {
  if (!cur || !finePointer) return;
  mouse.rx = lerp(mouse.rx, mouse.x, .18); mouse.ry = lerp(mouse.ry, mouse.y, .18);
  curDot.style.transform = `translate(${mouse.x}px,${mouse.y}px)`;
  curRing.style.transform = curLbl.style.transform = `translate(${mouse.rx}px,${mouse.ry}px)`;
  curLbl.style.transform += " translate(-50%,-50%)";
}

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
const reos = [];             // every Reo that follows the chosen colour
colourListeners.push(i => reos.forEach(r => {
  if (r._tw) r._tw.kill();
  const st = {k: 0}; r._tw = gsap.to(st, {k: 1, duration: .8, ease: "power2.inOut", onUpdate: () => r.tweenColour(COL[i], st.k)});
}));
const scroll = {hero: 0, story: 0, pair: 0, explode: 0};
const built = {};

function buildHero() {
  const v = newView("hero"); if (!v.el) return;
  const reo = R3.create(COL[colour]); v.scene.add(reo.group); reos.push(reo);
  const sh = R3.shadow(3, .4); sh.position.y = -1.02; v.scene.add(sh);
  const back = bokeh(v.scene, mobile() ? 70 : 140, [12, 9, 6, -3], [COL[colour].body, COL[colour].accent, "#ffffff", COL[colour].ear]);
  const front = bokeh(v.scene, 26, [9, 7, 2, 2.4], ["#ffffff", COL[colour].body], "dot");
  colourListeners.push(i => { back.recolour([COL[i].body, COL[i].accent, "#ffffff", COL[i].ear]); front.recolour(["#ffffff", COL[i].body]); });
  const hearts = emitter(v.scene, 40, "heart");
  const st = {yaw: -.35, vel: 0, restFace: 0, squash: 0};
  const faces = [0, 6, 2, 9, 5, 14, 27]; let fi = 0, nextFace = 4200;
  reo.setFace(0);
  v.el.dataset.cursor = "Drag · Tap";
  grabbable(v.el, st, e => {
    pat(reo, st, e.clientX, e.clientY);
    for (let i = 0; i < 8; i++) hearts.emit({x: (Math.random() - .5) * .8, y: .6, z: .8, vx: (Math.random() - .5) * .04, vy: .03 + Math.random() * .03, decay: .012, size: .18 + Math.random() * .14, c: i % 2 ? COL[colour].accent : "#ffffff", drag: .99});
  });
  let intro = 0;
  v.update = (t, dt, r) => {
    intro = Math.min(1, intro + dt / 1600);
    const p = scroll.hero, ei = ease(intro);
    if (!st.dragging) { st.yaw += st.vel; st.vel *= .94; st.yaw = lerp(st.yaw, -.35 + mouse.nx * .35 + Math.sin(t * .0005) * .12 + p * 2.2, .04); }
    reo.group.rotation.y = st.yaw;
    reo.group.rotation.x = lerp(reo.group.rotation.x, .08 + mouse.ny * .12, .05);
    reo.group.rotation.z = Math.sin(t * .0011) * .04;
    const s = squashScale(st, dt) * (.7 + .3 * ei) * (1 - p * .25);
    reo.group.scale.set(s * (1 + (st.squash || 0) * .04), s, s);
    reo.group.position.y = Math.sin(t * .0016) * .08 + (1 - ei) * -1.2 + p * 1.4;
    sh.scale.setScalar(1 - Math.sin(t * .0016) * .06); sh.material.opacity = 1 - p;
    v.camera.position.set(mouse.nx * -.3, .45 - mouse.ny * .2, mobile() ? 8.2 : 8.6); v.camera.lookAt(mobile() ? 0 : .35, .1, 0);
    if (t > nextFace && !st.squash && performance.now() - (st.patT || 0) > 0) { fi = (fi + 1) % faces.length; st.restFace = faces[fi]; reo.setFace(faces[fi]); nextFace = t + 4200; }
    back.pts.position.set(mouse.nx * .5, -mouse.ny * .3 + p * 2, 0); front.pts.position.set(mouse.nx * -.9, mouse.ny * .5 - p * 3, 0);
    const sc = pxPerUnit(v, r); back.update(t, sc); front.update(t, sc); hearts.update(dt, sc);
    reo.update(t);
  };
}

function buildStory() {
  const v = newView("story"); if (!v.el) return;
  const reo = R3.create(COL[colour]); v.scene.add(reo.group); reos.push(reo);
  const sh = R3.shadow(3, .3); sh.position.y = -1.02; v.scene.add(sh);
  const fxh = emitter(v.scene, 60, "heart"), fxs = emitter(v.scene, 60, "star", true);
  const items = $$(".moods li"); let cur = -1, lastEmit = 0;
  v.update = (t, dt, r) => {
    const p = scroll.story, idx = Math.min(items.length - 1, Math.floor(p * items.length * .999));
    if (idx !== cur) { cur = idx; items.forEach((li, i) => li.classList.toggle("on", i === idx)); reo.setFace(+items[idx].dataset.mood); }
    const z = lerp(9.2, 6.6, ease(seg(p, 0, .5))), yaw = lerp(-.6, 0, ease(seg(p, 0, .35))) + Math.sin(t * .0007) * .06;
    v.camera.position.set(0, lerp(.5, .35, seg(p, 0, .5)), z); v.camera.lookAt(0, lerp(.05, .2, seg(p, 0, .5)), 0);
    reo.group.rotation.y = yaw; reo.group.position.y = Math.sin(t * .0018) * .05;
    const mood = +items[idx].dataset.mood;
    if (t - lastEmit > 140 && v.visible && !reduce) {
      lastEmit = t;
      if (mood === 3) fxh.emit({x: (Math.random() - .5) * 1.6, y: .2, z: .7, vx: (Math.random() - .5) * .02, vy: .02 + Math.random() * .015, decay: .008, size: .2 + Math.random() * .2, c: Math.random() < .5 ? COL[colour].accent : "#ff8fa3"});
      if (mood === 24) fxs.emit({x: (Math.random() - .5) * 2.6, y: (Math.random() - .2) * 1.8, z: .5 + Math.random(), decay: .02, size: .25 + Math.random() * .25, c: "#fff6c8", grow: 1});
      if (mood === 1) fxs.emit({x: .6 + Math.random() * .3, y: .9, z: .4, vx: .006, vy: .012, decay: .012, size: .16, c: "#cfe3ff"});
      if (mood === 28) fxh.emit({x: (Math.random() - .5) * 2, y: 1.3, z: .2, vy: -.008, decay: .01, size: .12, c: "#a9b9d6"});
    }
    const sc = pxPerUnit(v, r); fxh.update(dt, sc); fxs.update(dt, sc);
    reo.update(t);
  };
}

function buildPair() {
  const v = newView("pair"); if (!v.el) return;
  const a = R3.create(COL[colour], {strap: false}), other = colour === 4 ? 1 : 4;
  const b = R3.create(COL[other], {strap: false});
  reos.push(a); v.scene.add(a.group, b.group);
  const shA = R3.shadow(2.6, .45), shB = R3.shadow(2.6, .45); v.scene.add(shA, shB);
  const orb = emitter(v.scene, 220, "dot", true), hearts = emitter(v.scene, 40, "heart");
  const core = makePoints(1, "dot", true); v.scene.add(core);
  const back = bokeh(v.scene, 90, [14, 8, 4, -3], ["#ffffff", COL[colour].accent, "#9fb4ff"]);
  const steps = $$(".pstep"); let phase = -1, lastT = 0;
  function setPhase(ph) {
    if (ph === phase) return; phase = ph; steps.forEach((s, i) => s.classList.toggle("on", i === ph));
    if (ph === 0) { a.setFace(2); b.setFace(17); }
    if (ph === 1) { a.showText(["PAIRED", "<3"]); b.showText(["PAIRED", "<3"]); }
    if (ph === 2) { a.showText(["SENDING", "MISS YOU"]); b.setFace(18); }
    if (ph === 3) { b.showText(["NEW MESSAGE", "MISS YOU"]); a.setFace(3); }
  }
  const P = new T.Vector3();
  v.update = (t, dt, r) => {
    const p = scroll.pair, m = mobile();
    const gap = lerp(m ? 2.2 : 3.6, m ? 1.05 : 1.45, ease(seg(p, 0, .22)));
    const shake = seg(p, .12, .26) > 0 && seg(p, .12, .26) < 1 ? Math.sin(t * .05) * .12 : 0;
    a.group.position.set(-gap, Math.sin(t * .002) * .05, 0); b.group.position.set(gap, Math.sin(t * .002 + 1) * .05, 0);
    a.group.rotation.set(0, .45 - seg(p, .3, .5) * .15, shake); b.group.rotation.set(0, -.45 + seg(p, .3, .5) * .15, -shake);
    const buzz = p > .72 && p < .8 ? Math.sin(t * .09) * .06 : 0; b.group.rotation.z += buzz;
    const s = m ? .62 : .78; a.group.scale.setScalar(s); b.group.scale.setScalar(s);
    shA.position.set(-gap, -.82, 0); shB.position.set(gap, -.82, 0); shA.scale.setScalar(s); shB.scale.setScalar(s);
    v.camera.position.set(0, .5, m ? 8.6 : 7.4); v.camera.lookAt(0, -.05, 0);
    setPhase(p < .2 ? 0 : p < .4 ? 1 : p < .7 ? 2 : 3);
    // the message: an orb arcing from Reo A to Reo B (and a heart flying back)
    let k = -1, dir = 1;
    if (p >= .44 && p <= .7) k = ease(seg(p, .44, .7));
    if (p >= .82 && p <= .98) { k = ease(seg(p, .82, .98)); dir = -1; }
    const ca = core.geometry.attributes;
    if (k >= 0) {
      const x = dir * lerp(-gap, gap, k), y = .25 + Math.sin(k * Math.PI) * 1.3, z = .6 + Math.sin(k * Math.PI) * .5; P.set(x, y, z);
      ca.position.setXYZ(0, x, y, z); ca.aSize.setX(0, .7); ca.aAlpha.setX(0, 1); const c = new T.Color(dir > 0 ? "#ffd6e0" : COL[colour].accent); ca.aColor.setXYZ(0, c.r, c.g, c.b);
      if (t - lastT > 16 && !reduce) { lastT = t; for (let i = 0; i < 3; i++) orb.emit({x: x + (Math.random() - .5) * .1, y: y + (Math.random() - .5) * .1, z, vx: (Math.random() - .5) * .01, vy: (Math.random() - .5) * .01, decay: .03, size: .1 + Math.random() * .2, c: i ? COL[colour].accent : "#ffffff"}); }
      if (dir < 0 && Math.random() < .3) hearts.emit({x, y, z, vx: (Math.random() - .5) * .02, vy: .01, decay: .02, size: .25, c: COL[colour].accent});
    } else ca.aAlpha.setX(0, 0);
    // pairing link: sparks flowing between the two
    if (p > .2 && p < .4 && t - lastT > 30 && !reduce) { lastT = t; const q = Math.random(); orb.emit({x: lerp(-gap, gap, q), y: .25 + Math.sin(q * Math.PI) * .35, z: .5, vy: .004, decay: .025, size: .12 + Math.random() * .1, c: Math.random() < .5 ? "#ffffff" : COL[colour].accent}); }
    ca.position.needsUpdate = ca.aSize.needsUpdate = ca.aAlpha.needsUpdate = ca.aColor.needsUpdate = true;
    const sc = pxPerUnit(v, r); core.material.uniforms.scale.value = sc; orb.update(dt, sc); hearts.update(dt, sc); back.update(t, sc);
    a.update(t); b.update(t);
  };
}

function buildLineup() {
  const v = newView("lineup"); if (!v.el) return;
  const list = COL.map((c, i) => { const r = R3.create(c, {strap: false}); r.setFace([0, 6, 3, 29, 2][i]); v.scene.add(r.group); return r; });
  const shadows = COL.map(() => { const s = R3.shadow(2.4, .35); v.scene.add(s); return s; });
  const sparks = emitter(v.scene, 80, "star", true);
  const st = {drop: reduce ? 1 : 0, hover: -1};
  v.el.dataset.cursor = "Pick";
  const ray = new T.Raycaster(), ndc = new T.Vector2();
  function pick(e) {
    const r = v.el.getBoundingClientRect(); ndc.set((e.clientX - r.left) / r.width * 2 - 1, -(e.clientY - r.top) / r.height * 2 + 1);
    ray.setFromCamera(ndc, v.camera);
    let best = -1, bd = 1e9; list.forEach((reo, i) => { const h = ray.intersectObject(reo.group, true)[0]; if (h && h.distance < bd) { bd = h.distance; best = i; } });
    return best;
  }
  v.el.addEventListener("pointermove", e => { st.hover = pick(e); });
  v.el.addEventListener("pointerleave", () => st.hover = -1);
  v.el.addEventListener("click", e => {
    const i = pick(e); if (i < 0) return; setColour(i); chirp();
    for (let k = 0; k < 24; k++) sparks.emit({x: list[i].group.position.x + (Math.random() - .5) * 1.4, y: (Math.random() - .3) * 1.6, z: 1, vx: (Math.random() - .5) * .03, vy: .01 + Math.random() * .03, g: -.0008, decay: .02, size: .15 + Math.random() * .2, c: k % 2 ? "#ffffff" : COL[i].accent});
  });
  v.dropIn = () => { if (!reduce) { st.drop = 0; gsap.to(st, {drop: 1, duration: 2.2, ease: "power2.out"}); } };
  v.update = (t, dt, r) => {
    const m = v.camera.aspect < 1.6, gap = 2.05, half = m ? 3.5 : (gap * 2 + 1.5) * 1.08;
    const dist = Math.max(half / Math.tan(T.MathUtils.degToRad(v.camera.fov / 2)) / Math.max(.5, v.camera.aspect), m ? 2.6 / Math.tan(T.MathUtils.degToRad(v.camera.fov / 2)) : 0);
    const spot = i => m ? (i < 3 ? [(i - 1) * 2.1, 1.1] : [(i - 3.5) * 2.1, -1.15]) : [(i - 2) * gap, 0];
    v.camera.position.set(mouse.nx * .4, .8, Math.max(7.5, dist)); v.camera.lookAt(0, m ? -.1 : -.05, 0);
    list.forEach((reo, i) => {
      const sel = i === colour, hov = i === st.hover, d = clamp(st.drop * 1.6 - i * .15);
      const g = reo.group, ty = (1 - ease(d)) * 5 + Math.sin(t * .002 + i) * .06 + (sel ? .18 : 0) + (hov ? .1 : 0);
      const [sx, sy] = spot(i); g.position.x = sx; g.position.y = lerp(g.position.y, ty + sy, .12); g.position.z = lerp(g.position.z, sel ? .9 : 0, .08);
      g.rotation.y = lerp(g.rotation.y, sel ? Math.sin(t * .0012) * .25 : (mouse.nx * .5 - (i - 2) * .12), .06);
      const s = lerp(g.scale.x, sel ? 1.08 : .9, .1); g.scale.setScalar(s);
      shadows[i].position.set(g.position.x, -1.0 + sy, g.position.z); shadows[i].material.opacity = d;
      reo.update(t + i * 300);
    });
    sparks.update(dt, pxPerUnit(v, r));
  };
}

function buildPlay() {
  const v = newView("play"); if (!v.el) return;
  const reo = R3.create(COL[colour]); reos.push(reo); v.scene.add(reo.group);
  const sh = R3.shadow(3, .35); sh.position.y = -1.02; v.scene.add(sh);
  const hearts = emitter(v.scene, 40, "heart");
  const st = {yaw: -.4, vel: 0, restFace: 0};
  v.el.dataset.cursor = "Pat me";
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

function buildBuy() {
  const v = newView("buy"); if (!v.el) return;
  const reo = R3.create(COL[colour]); reos.push(reo); v.scene.add(reo.group);
  const sh = R3.shadow(3, .45); sh.position.y = -1.02; v.scene.add(sh);
  const back = bokeh(v.scene, 90, [10, 8, 5, -2.5], ["#ffffff", COL[colour].body, COL[colour].accent]);
  colourListeners.push(i => back.recolour(["#ffffff", COL[i].body, COL[i].accent]));
  const st = {yaw: -.4, vel: 0, restFace: 0};
  v.el.dataset.cursor = "Drag";
  grabbable(v.el, st, e => pat(reo, st, e.clientX, e.clientY));
  reo.setFace(0);
  v.update = (t, dt, r) => {
    if (!st.dragging) { st.yaw += st.vel; st.vel *= .95; st.yaw += .003; }
    reo.group.rotation.y = st.yaw; const s = squashScale(st, dt); reo.group.scale.set(s, s, s);
    reo.group.position.y = Math.sin(t * .0016) * .07;
    v.camera.position.set(0, .5, mobile() ? 6.6 : 7.4); v.camera.lookAt(0, 0, 0);
    back.update(t, pxPerUnit(v, r)); reo.update(t);
  };
}

/* Specs: take the Reo apart, layer by layer, as you scroll */
function buildExplode() {
  const v = newView("explode"); if (!v.el) return;
  const reo = R3.create(COL[colour], {strap: false}); reos.push(reo);
  const root = new T.Group(); v.scene.add(root);
  const front = new T.Group(), back = new T.Group(), oled = new T.Group(), board = new T.Group(), batt = new T.Group(), maskG = new T.Group();
  root.add(front, back, oled, board, batt, maskG);
  const kids = [...reo.pivot.children], body = kids[0];
  const clip = n => { const m = body.material.clone(); m.clippingPlanes = [new T.Plane(new T.Vector3(0, 0, n), 0)]; m.side = T.DoubleSide; return m; };
  const fb = new T.Mesh(body.geometry, clip(1)), bb = new T.Mesh(body.geometry, clip(-1));
  front.add(fb); back.add(bb);
  const bodyMats = [fb.material, bb.material];
  colourListeners.push(() => setTimeout(() => bodyMats.forEach(m => m.color.copy(body.material.color)), 820));
  kids.slice(1).forEach(k => {
    const mt = k.material, isMask = !!mt && (!!mt.alphaMap || k.geometry.type === "TubeGeometry" || mt.map === reo.screenTexture || mt.type === "MeshPhysicalMaterial");
    (isMask ? maskG : front).add(k);
  });
  // inside parts (simple, generic shapes)
  const box = (w, h, d, c, rough = .6, metal = 0) => new T.Mesh(new T.BoxGeometry(w, h, d), new T.MeshStandardMaterial({color: new T.Color(c).convertSRGBToLinear(), roughness: rough, metalness: metal}));
  const om = box(1.12, .62, .06, "#16171a"); oled.add(om);
  const os = new T.Mesh(new T.PlaneGeometry(.98, .48), new T.MeshBasicMaterial({map: reo.screenTexture, toneMapped: false})); os.position.z = .032; oled.add(os);
  const fpc = box(.3, .2, .01, "#c98a2e", .4, .3); fpc.position.set(0, -.38, -.02); oled.add(fpc);
  const pcb = box(1.32, 1.18, .05, "#1e6b4c", .5); board.add(pcb);
  [[-.3, .2, .34, .34, "#1b1b1e"], [.32, .25, .26, .2, "#2a2a2e"], [.3, -.25, .18, .18, "#1b1b1e"], [-.35, -.3, .22, .12, "#c9ccd2"]].forEach(([x, y, w, h, c]) => { const m = box(w, h, .06, c, .4, c === "#c9ccd2" ? .8 : 0); m.position.set(x, y, .05); board.add(m); });
  const ant = box(.5, .05, .01, "#d4a64a", .3, .9); ant.position.set(0, .5, .03); board.add(ant);
  const usb = box(.22, .08, .12, "#b8bcc4", .3, .9); usb.position.set(0, -.6, 0); board.add(usb);
  const bm = box(1.18, .86, .16, "#c7cad1", .35, .6); batt.add(bm);
  const lc = document.createElement("canvas"); lc.width = 256; lc.height = 128; const lx = lc.getContext("2d");
  lx.fillStyle = "#e8eaee"; lx.fillRect(0, 0, 256, 128); lx.fillStyle = "#2a2c33"; lx.font = "900 44px Nunito, sans-serif"; lx.textAlign = "center"; lx.fillText("600 mAh", 128, 62); lx.font = "700 20px Nunito, sans-serif"; lx.fillText("3.7 V Li-Po", 128, 96);
  const bl = new T.Mesh(new T.PlaneGeometry(.9, .45), new T.MeshBasicMaterial({map: new T.CanvasTexture(lc)})); bl.position.z = .081; batt.add(bl);
  const sw = box(.08, .2, .1, "#1e1e22"); sw.position.set(.88, -.1, -.2); back.add(sw);
  const labels = $$(".ex-labels span"), legend = $$(".ex-legend li"), parts = [front, maskG, oled, board, batt, back];
  reo.setFace(0);
  const tmp = new T.Vector3();
  v.update = (t, dt, r) => {
    const p = scroll.explode, e = ease(seg(p, .08, .8)), m = mobile();
    root.rotation.y = lerp(0, m ? -.95 : -1.05, ease(seg(p, 0, .5))) + Math.sin(t * .0005) * .03;
    root.rotation.x = lerp(.05, .22, ease(seg(p, 0, .5)));
    const sp = m ? .85 : 1;
    maskG.position.z = lerp(0, 2.9, e) * sp; front.position.z = lerp(0, 2.1, e) * sp;
    oled.position.z = lerp(.35, 1.15, e) * sp; board.position.z = lerp(.1, .1, e); batt.position.z = lerp(-.15, -1.0, e) * sp; back.position.z = lerp(0, -2.1, e) * sp;
    oled.visible = board.visible = batt.visible = e > .02;
    root.position.y = m ? -.1 : -.25; root.position.x = m ? 0 : lerp(1.1, .9, e);
    v.camera.position.set(0, .6, lerp(7.6, m ? 11.5 : 9.2, e)); v.camera.lookAt(root.position.x, -.1, 0);
    root.updateMatrixWorld(true);
    labels.forEach((l, i) => {
      const part = parts[i]; part.getWorldPosition(tmp); tmp.y += [.75, .38, .3, .55, .42, .7][i];
      tmp.project(v.camera);
      const x = (tmp.x * .5 + .5) * r.width, y = (-tmp.y * .5 + .5) * r.height;
      const show = clamp((e - .25 - i * .06) * 6);
      l.style.transform = `translate(${x}px, ${y}px) translate(-50%, -50%) scale(${.6 + .4 * show})`; l.style.opacity = show;
      legend[i].classList.toggle("on", show > .5);
    });
    reo.update(t);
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
  $$(".split", el).forEach(h => { splitText(h); animateSplit(h, !!h.closest(".page-hero, .hero, .buy-panel, .explode-head")); });
  $$(".reveal", el).forEach((r, i) => gsap.to(r, {opacity: 1, y: 0, duration: 1, ease: "power3.out", delay: r.closest(".hero, .page-hero") ? .5 + i * .1 : 0,
    scrollTrigger: r.closest(".hero, .page-hero") ? undefined : {trigger: r, start: "top 90%", once: true}}));
  if (!reduce) $$(".bcard, .game, .afact, .msec, details, .tl-step, .scard, .gcard", el).forEach(c => gsap.from(c, {y: 50, opacity: 0, duration: 1, ease: "power3.out", scrollTrigger: {trigger: c, start: "top 92%", once: true}}));
  (INIT[id] || (() => {}))(el);
}

const INIT = {
  home(el) {
    if (!built.home) { built.home = true; buildHero(); buildStory(); buildPair(); buildLineup(); }
    ScrollTrigger.create({trigger: "#hero", start: "top top", end: "bottom top", scrub: true, onUpdate: s => scroll.hero = s.progress});
    if (!reduce) {
      gsap.to(".hero-copy", {yPercent: -40, opacity: 0, ease: "none", scrollTrigger: {trigger: "#hero", start: "top top", end: "bottom top", scrub: true}});
      gsap.to(".hero-glow", {scale: 1.4, opacity: .2, ease: "none", scrollTrigger: {trigger: "#hero", start: "top top", end: "bottom top", scrub: true}});
      gsap.from(".hero-foot, .scroll-cue", {opacity: 0, y: 20, duration: 1, delay: .9});
    }
    ScrollTrigger.create({trigger: "#story", start: "top top", end: () => "+=" + innerHeight * 2.6, pin: ".story-pin", scrub: true, onUpdate: s => scroll.story = s.progress});
    ScrollTrigger.create({trigger: "#pair", start: "top top", end: () => "+=" + innerHeight * 3.4, pin: ".pair-pin", scrub: true, onUpdate: s => scroll.pair = s.progress});
    // horizontal gallery
    const track = $(".gal-track", el);
    const dist = () => Math.max(0, track.scrollWidth - innerWidth);
    const tween = gsap.to(track, {x: () => -dist(), ease: "none", scrollTrigger: {trigger: "#gallery", start: "top top", end: () => "+=" + dist(), pin: ".gal-pin", scrub: 1, invalidateOnRefresh: true}});
    $$(".gimg img", el).forEach(img => gsap.fromTo(img, {xPercent: -7}, {xPercent: 7, ease: "none", scrollTrigger: {trigger: img.closest(".gcard"), containerAnimation: tween, start: "left right", end: "right left", scrub: true}}));
    ScrollTrigger.create({trigger: ".lineup-sec", start: "top 70%", once: true, onEnter: () => views.lineup && views.lineup.dropIn()});
    $$(".count", el).forEach(c => { const o = {v: 0}; gsap.to(o, {v: +c.dataset.to, duration: 2, ease: "power2.out", snap: {v: 1}, onUpdate: () => c.textContent = o.v, scrollTrigger: {trigger: c, start: "top 90%", once: true}}); });
    if (!reduce) gsap.from(".cta h2", {scale: .8, ease: "none", scrollTrigger: {trigger: ".cta", start: "top bottom", end: "center center", scrub: true}});
  },
  how(el) {
    const path = $("#tlPath"), svg = $(".tl-line"), steps = $$(".tl-step", el);
    const draw = () => { const h = $(".timeline").offsetHeight, m = mobile(); svg.setAttribute("viewBox", `0 0 6 ${h}`); svg.style.height = h + "px"; path.setAttribute("d", `M3 0 L3 ${h}`); };
    draw();
    const len = () => path.getTotalLength();
    gsap.fromTo(path, {strokeDasharray: () => len(), strokeDashoffset: () => len()}, {strokeDashoffset: 0, ease: "none", scrollTrigger: {trigger: ".timeline", start: "top 60%", end: "bottom 60%", scrub: true, invalidateOnRefresh: true, onRefresh: draw}});
    if (!reduce) steps.forEach(s => gsap.from($(".tl-vid", s), {scale: .85, rotate: s.matches(":nth-child(odd of .tl-step)") ? 3 : -3, ease: "none", scrollTrigger: {trigger: s, start: "top bottom", end: "center center", scrub: true}}));
    $$(".flink .pkt", el).forEach((p, i) => gsap.fromTo(p, mobile() ? {top: 0} : {left: 0}, Object.assign(mobile() ? {top: "100%"} : {left: "100%"}, {duration: 1.4, ease: "power1.inOut", repeat: -1, delay: i * .45, repeatDelay: .4})));
  },
  features(el) {
    if (!built.features) { built.features = true; buildPlay(); buildFacePick(); buildBattery(); }
    initRadar($("#radar"), true);
    const st = $("#nfcStage");
    if (!reduce && st) {
      const tl = gsap.timeline({repeat: -1, repeatDelay: .6, scrollTrigger: {trigger: st, start: "top 80%", toggleActions: "play pause resume pause"}});
      tl.set(".np-card", {opacity: 0, y: 30, scale: .9})
        .fromTo(".nfc-phone", {x: 40, rotate: 8}, {x: () => mobile() ? -30 : -80, rotate: -4, duration: 1, ease: "power3.inOut"})
        .fromTo(".nfc-waves i", {scale: .3, opacity: .9}, {scale: 2.2, opacity: 0, duration: 1.1, stagger: .18, ease: "power2.out"}, "-=.2")
        .to(".np-card", {opacity: 1, y: 0, scale: 1, duration: .6, ease: "back.out(2)"}, "-=.9")
        .add(() => { const s = $("#nfcStage canvas")._screen; if (s) { s.face = 3; s.last = -1; } }, "<")
        .to(".nfc-phone", {x: 40, rotate: 8, duration: 1, ease: "power3.inOut", delay: 1.4})
        .add(() => { const s = $("#nfcStage canvas")._screen; if (s) { s.face = 0; s.last = -1; } });
    }
    if (pendingAnchor === null && location.hash.startsWith("#f-")) pendingAnchor = location.hash;
  },
  app(el) { initApp(); if (!reduce) gsap.from(".phone-frame", {y: 120, rotate: -6, ease: "none", scrollTrigger: {trigger: ".app-grid", start: "top bottom", end: "center center", scrub: true}}); },
  manual(el) { initManual(el); },
  specs(el) {
    if (!built.specs) { built.specs = true; buildExplode(); }
    ScrollTrigger.create({trigger: "#explode", start: "top top", end: () => "+=" + innerHeight * 2.4, pin: ".explode-pin", scrub: true, onUpdate: s => scroll.explode = s.progress});
  },
  support() { renderSeller(); },
  policies() {},
  buy(el) { if (!built.buy) { built.buy = true; buildBuy(); initBuy(); } },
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
    const acc = COL[colour].accent, dark = r.main || cv.closest(".bcard.big");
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
    if (!r.main) { x.fillStyle = "#fff"; x.beginPath(); x.arc(cx, cy, 6, 0, 7); x.fill(); x.fillStyle = dark ? "rgba(255,255,255,.7)" : "#000"; x.font = "800 13px Nunito"; x.textAlign = "center"; x.fillText(near > .75 ? "Very close" : near > .45 ? "Nearby" : "Far away", cx, cy + R * near + 18); }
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
    clearTimeout(appTimer); appTimer = setTimeout(() => current === "app" && show(i + 1), 4000);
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

/* support: seller details */
function renderSeller() {
  const rows = [["Business", SELLER.business], ["Address", SELLER.address], ["Email", SELLER.email], ["Phone / WhatsApp", SELLER.phone], ["GSTIN", SELLER.gstin], ["Grievance officer", SELLER.grievance]];
  $("#seller").innerHTML = rows.map(([k, v]) => `<li><span>${k}</span>${v ? `<b>${esc(v)}</b>` : '<i class="todo">to be added</i>'}</li>`).join("");
}

/* buy: quantity, pair pack, totals */
const PRICE = 1999;
let qty = 1;
const inr = n => "₹" + n.toLocaleString("en-IN");
function initBuy() {
  const upd = () => {
    $("#qty").textContent = qty; $("#subtotal").textContent = inr(qty * PRICE); $("#total").textContent = inr(qty * PRICE);
    $("#pairPack").setAttribute("aria-pressed", String(qty === 2));
    gsap.fromTo("#total", {scale: 1.15}, {scale: 1, duration: .4, ease: "back.out(3)"});
  };
  $("#qMinus").onclick = () => { qty = Math.max(1, qty - 1); upd(); };
  $("#qPlus").onclick = () => { qty = Math.min(10, qty + 1); upd(); };
  $("#pairPack").onclick = () => { qty = 2; upd(); };
  const ob = $("#orderBtn");
  if (SELLER.orderUrl) { ob.href = SELLER.orderUrl; ob.removeAttribute("data-link"); $("#orderNote").textContent = "Secure checkout. Free shipping across India."; }
  upd();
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
    const b = document.createElement("button"); b.className = "vcard tilt"; b.dataset.cursor = "Play"; b.setAttribute("aria-label", "Play: " + CLIPS[id][0]);
    b.appendChild(mk(id)); b.insertAdjacentHTML("beforeend", `<span class="vplay" aria-hidden="true"></span><span class="vcap"><b>${CLIPS[id][0]}</b><span>${CLIPS[id][1]}</span></span>`);
    b.onclick = () => openClip(id); grid.appendChild(b);
  });
  $$(".tl-vid[data-clip]").forEach(box => { const id = box.dataset.clip; if (clipUrl[id]) box.appendChild(mk(id)); });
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
  for (const k in scroll) scroll[k] = 0;
  pages.forEach(p => p.hidden = p.dataset.page !== id);
  current = id;
  if (lenis) lenis.scrollTo(0, {immediate: true, force: true}); window.scrollTo(0, 0);
  setTabs(id);
  document.title = id === "home" ? "Pocket Reo" : `${$(`.tabs a[href="#${id}"]`) ? $(`.tabs a[href="#${id}"]`).textContent : "Buy"} · Pocket Reo`;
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
const DARK = ".hero, .pair-sec, .counters, .page-hero, .feat-sec.dark, .explode-sec, footer, #menu.open";
let lastY = 0;
function onScroll() {
  const y = scrollY, h = document.documentElement.scrollHeight - innerHeight;
  $("#progress").style.transform = `scaleX(${h > 0 ? y / h : 0})`;
  const hd = $("header#top"); if (!$("#menu").classList.contains("open")) hd.classList.toggle("hide", y > lastY + 4 && y > 300 && current !== "manual" ? true : y < lastY - 4 ? false : hd.classList.contains("hide"));
  lastY = y;
  const under = document.elementsFromPoint(innerWidth / 2, 36).find(e => !e.closest("header, #gl, #fx, #cursor, #progress"));
  const dark = !!(under && under.closest(DARK)) || (current === "buy" && !mobile() && false);
  document.body.classList.toggle("on-night", dark);
  if (lenis && !reduce) { const v = clamp(lenis.velocity || 0, -40, 40); $$(".mq-track span").forEach(s => s.style.transform = `skewX(${-v * .25}deg)`); }
}

/* ---------------------------------------------------------------- loader */
function initLoader() {
  const m = $(".ld-reo"); if (!m) return null;
  const s = addScreen(makeMini(m), 0); s.vis = true; return s;
}
async function boot() {
  const ld = initLoader();
  const pct = $("#ldPct"); let shown = 0; const setPct = p => { shown = Math.max(shown, p); pct.textContent = Math.round(shown) + "%"; };
  setPct(10);
  await decodeFaces(); setPct(40);
  applyColourVars(colour);
  if (ld) { ld.face = 0; ld.last = -1; }
  (D.img ? Object.entries(D.img) : []).forEach(([k, src]) => $$(`img[data-img="${k}"]`).forEach(i => { i.src = src; i.decoding = "async"; }));
  $$(".fic.reo").forEach(f => { f.innerHTML = `<div class="mini-reo" data-c="${f.dataset.c}" data-face="${f.dataset.c === "2" ? 2 : 3}"></div>`; });
  $$(".mini-reo").forEach(m => { if (m.classList.contains("ld-reo")) return; addScreen(makeMini(m), +(m.dataset.face || 0)); });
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
  gsap.timeline({delay: .25}).to(".ld-reo", {scale: .6, opacity: 0, duration: .4, ease: "back.in(2)"}).to(".ld-txt", {opacity: 0, duration: .2}, "<")
    .to(loader, {clipPath: "circle(0% at 50% 50%)", duration: .8, ease: "power3.inOut"}).add(() => { loader.remove(); if (ld) screens.delete(ld); });
}
if (!T || !R3 || !window.gsap) { document.documentElement.classList.add("no-js"); const l = document.getElementById("loader"); if (l) l.remove(); }
else boot();
})();
