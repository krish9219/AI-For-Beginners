// Renders the website's video clips: node tools/render_clips.js [clip ...]
// Needs: a static server for pocket-reo-site on http://127.0.0.1:8766 (python3 -m http.server 8766), Playwright, ffmpeg.
// Writes src/clips/<clip>.mp4 (H.264, 720x720, 30 fps).
const { chromium } = require("playwright");
const fs = require("fs"), path = require("path"), { execFileSync } = require("child_process");
const ROOT = path.join(__dirname, ".."), OUT = path.join(ROOT, "src", "clips");
(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const b = await chromium.launch({ args: ["--use-gl=swiftshader", "--enable-webgl", "--ignore-gpu-blocklist"] });
  const p = await b.newPage({ viewport: { width: 720, height: 720 } });
  p.on("pageerror", e => console.error("page error:", e.message));
  await p.goto("http://127.0.0.1:8766/tools/studio.html");
  const durs = await p.evaluate(() => window.ready);
  const want = process.argv.slice(2).length ? process.argv.slice(2) : Object.keys(durs);
  for (const clip of want) {
    const tmp = fs.mkdtempSync(path.join(require("os").tmpdir(), "reo-" + clip + "-"));
    const n = Math.round(durs[clip] * 30);
    for (let f = 0; f < n; f++) {
      const url = await p.evaluate(([c, f]) => window.frame(c, f), [clip, f]);
      fs.writeFileSync(path.join(tmp, String(f).padStart(4, "0") + ".jpg"), Buffer.from(url.split(",")[1], "base64"));
    }
    const mp4 = path.join(OUT, clip + ".mp4");
    execFileSync("ffmpeg", ["-y", "-loglevel", "error", "-framerate", "30", "-i", path.join(tmp, "%04d.jpg"), "-c:v", "libx264", "-preset", "slow", "-crf", "27",
      "-pix_fmt", "yuv420p", "-movflags", "+faststart", "-an", mp4]);
    fs.rmSync(tmp, { recursive: true, force: true });
    console.log(clip, n, "frames,", Math.round(fs.statSync(mp4).size / 1024), "KB");
  }
  await b.close();
})();
