// Bundles Ask Steroids WebExtension completely offline (zero CDN scripts) into chrome-on-steroids-agent@frostysys.xpi
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createRequire } from "node:module";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, "../..");
const distDir = path.join(__dirname, "dist");
const outXpi = path.join(__dirname, "chrome-on-steroids-agent@frostysys.xpi");
const require = createRequire(import.meta.url);

function copyDir(src, dst) {
  if (!fs.existsSync(src)) return;
  fs.mkdirSync(dst, { recursive: true });
  for (const entry of fs.readdirSync(src, { withFileTypes: true })) {
    const s = path.join(src, entry.name);
    const d = path.join(dst, entry.name);
    if (entry.isDirectory()) copyDir(s, d);
    else fs.copyFileSync(s, d);
  }
}

async function bundleWorkers(esbuild) {
  const vendorDir = path.join(distDir, "vendor");
  fs.mkdirSync(vendorDir, { recursive: true });

  // Bundle local Whisper WASM worker & Kokoro neural TTS worker with all JS deps embedded
  await esbuild.build({
    entryPoints: [path.join(__dirname, "voice/whisper-worker.js")],
    bundle: true,
    format: "iife",
    platform: "browser",
    target: ["firefox115"],
    minify: true,
    outfile: path.join(distDir, "voice/whisper-worker.bundle.js"),
    logLevel: "warning",
  });

  await esbuild.build({
    entryPoints: [path.join(__dirname, "voice/tts-worker.js")],
    bundle: true,
    format: "iife",
    platform: "browser",
    target: ["firefox115"],
    minify: true,
    outfile: path.join(distDir, "voice/tts-worker.bundle.js"),
    logLevel: "warning",
  });

  // Copy ONNX Runtime WASM / MJS binaries locally so transformers.js / kokoro-js never touch a CDN
  const wasmSources = [
    path.join(__dirname, "node_modules/@huggingface/transformers/dist"),
    path.join(__dirname, "node_modules/onnxruntime-web/dist"),
  ];
  for (const src of wasmSources) {
    if (!fs.existsSync(src)) continue;
    for (const file of fs.readdirSync(src)) {
      if (file.endsWith(".wasm") || (file.startsWith("ort-wasm") && file.endsWith(".mjs"))) {
        fs.copyFileSync(path.join(src, file), path.join(vendorDir, file));
      }
    }
  }
}

function copyBrandAssets() {
  const assetsDst = path.join(distDir, "assets");
  fs.mkdirSync(assetsDst, { recursive: true });

  const builtAssets = path.join(repoRoot, "desktop-windows/build/branding-assets");
  const svgFallback = path.join(repoRoot, "website/assets/chrome-steroids-logo.svg");
  const pngFallback = path.join(repoRoot, "website/assets/chrome-steroids-logo.png");
  const fontSrc = path.join(repoRoot, "app/src/main/res/font/plus_jakarta_sans.ttf");

  // Logo PNGs (from build_ico.py if already generated, else repo fallback)
  for (const sz of [16, 32, 48, 128]) {
    const built = path.join(builtAssets, `logo-${sz}.png`);
    const target = path.join(assetsDst, `logo-${sz}.png`);
    if (fs.existsSync(built)) fs.copyFileSync(built, target);
    else if (fs.existsSync(pngFallback)) fs.copyFileSync(pngFallback, target);
  }
  if (fs.existsSync(svgFallback)) {
    fs.copyFileSync(svgFallback, path.join(assetsDst, "chrome-steroids-logo.svg"));
  }
  if (fs.existsSync(fontSrc)) {
    fs.copyFileSync(fontSrc, path.join(assetsDst, "plus_jakarta_sans.ttf"));
  }

  // Exact Android ic_steroids.xml syringe+lightning icon
  fs.writeFileSync(
    path.join(assetsDst, "agent-icon.svg"),
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="64" height="64">\n` +
      `  <path fill="#E3E3E3" d="M18.7,2.3l-1.4,1.4 1.3,1.3 -2.2,2.2 -1.3,-1.3 -1.4,1.4 1.3,1.3 -6.4,6.4c-0.6,0.6 -0.6,1.5 0,2.1l0.3,0.3 -2.3,2.3 -1.3,-1.3 -1.4,1.4 3.4,3.4 1.4,-1.4 -1.3,-1.3 2.3,-2.3 0.3,0.3c0.6,0.6 1.5,0.6 2.1,0l6.4,-6.4 1.3,1.3 1.4,-1.4 -1.3,-1.3 2.2,-2.2 1.3,1.3 1.4,-1.4 -3,-3zM10.4,16.1l-2.5,-2.5 5.7,-5.7 2.5,2.5 -5.7,5.7z"/>\n` +
      `  <path fill="#A8C7FA" d="M5.5,3L4,6.5 2,6.5 4.2,10.5 5.8,7 7.8,7z"/>\n` +
      `</svg>\n`,
    "utf8"
  );
}

async function packXpi() {
  const archiver = require("archiver");
  if (fs.existsSync(outXpi)) fs.unlinkSync(outXpi);
  await new Promise((resolve, reject) => {
    const output = fs.createWriteStream(outXpi);
    const archive = archiver("zip", { zlib: { level: 6 } });
    output.on("close", resolve);
    archive.on("error", reject);
    archive.pipe(output);
    archive.directory(distDir, false);
    archive.finalize();
  });
  const mb = (fs.statSync(outXpi).size / (1024 * 1024)).toFixed(2);
  console.log(`Built ${outXpi} (${mb} MB)`);
}

async function main() {
  if (fs.existsSync(distDir)) fs.rmSync(distDir, { recursive: true, force: true });
  fs.mkdirSync(distDir, { recursive: true });

  // Validate manifest JSON
  const manifest = JSON.parse(fs.readFileSync(path.join(__dirname, "manifest.json"), "utf8"));
  fs.writeFileSync(path.join(distDir, "manifest.json"), JSON.stringify(manifest, null, 2));

  // Copy static extension files
  for (const file of ["background.js", "sidebar.html", "sidebar.css", "sidebar.js"]) {
    fs.copyFileSync(path.join(__dirname, file), path.join(distDir, file));
  }
  copyDir(path.join(__dirname, "drivers"), path.join(distDir, "drivers"));
  copyDir(path.join(__dirname, "content"), path.join(distDir, "content"));
  copyDir(path.join(__dirname, "voice"), path.join(distDir, "voice"));
  copyBrandAssets();

  // Bundle heavy local AI workers if node_modules are installed (CI runs npm ci)
  let esbuild = null;
  try {
    esbuild = (await import("esbuild")).default;
  } catch (err) {
    if (process.env.CI) {
      throw new Error(`esbuild is required in CI to bundle WASM voice workers: ${err?.message || err}`);
    }
    console.warn("WARN: esbuild not installed — copying raw worker sources (run npm ci to bundle WASM workers).");
  }
  if (esbuild) {
    await bundleWorkers(esbuild);
  } else {
    fs.copyFileSync(path.join(__dirname, "voice/whisper-worker.js"), path.join(distDir, "voice/whisper-worker.bundle.js"));
    fs.copyFileSync(path.join(__dirname, "voice/tts-worker.js"), path.join(distDir, "voice/tts-worker.bundle.js"));
  }

  // Final secret scan
  const secretPatterns = [/gsk_[A-Za-z0-9]{20,}/, /sk-[A-Za-z0-9_-]{24,}/, /AIza[0-9A-Za-z_-]{32,}/];
  for (const rel of ["background.js", "sidebar.js", "voice/voice-engine.js", "content/site-driver.js"]) {
    const content = fs.readFileSync(path.join(distDir, rel), "utf8");
    for (const pat of secretPatterns) {
      if (pat.test(content)) {
        throw new Error(`SECURITY ERROR: Hardcoded API key detected in ${rel}`);
      }
    }
  }

  await packXpi();
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
