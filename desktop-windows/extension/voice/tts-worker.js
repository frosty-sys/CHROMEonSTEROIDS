/* Local Neural TTS Web Worker using Kokoro-82M ONNX (kokoro-js).
 * Cached permanently in CacheStorage/IndexedDB for offline natural speech with zero API keys.
 */
import { env } from "@huggingface/transformers";
import { KokoroTTS } from "kokoro-js";

try {
  env.useBrowserCache = true;
  if (env.backends && env.backends.onnx && env.backends.onnx.wasm) {
    env.backends.onnx.wasm.wasmPaths = self.location.href.replace(/\/voice\/.*$/, "/vendor/");
    env.backends.onnx.wasm.numThreads = 1;
  }
} catch {}

let ttsInstance = null;

async function ensureTts() {
  if (ttsInstance) return ttsInstance;
  const modelId = "onnx-community/Kokoro-82M-v1.0-ONNX";
  self.postMessage({ type: "progress", stage: "loading", percent: 5, status: "Preparing Kokoro Neural Voice…" });
  ttsInstance = await KokoroTTS.from_pretrained(modelId, {
    dtype: "q8",
    device: "wasm",
    progress_callback: (info) => {
      if (info && typeof info.progress === "number") {
        self.postMessage({
          type: "progress",
          stage: "downloading",
          percent: Math.round(info.progress),
          status: info.file ? `Downloading ${info.file} (${Math.round(info.progress)}%)` : `Downloading (${Math.round(info.progress)}%)`
        });
      }
    }
  });
  self.postMessage({ type: "ready" });
  return ttsInstance;
}

self.onmessage = async (ev) => {
  const msg = ev.data || {};
  try {
    if (msg.type === "preload") {
      await ensureTts();
      return;
    }
    if (msg.type === "synthesize") {
      const tts = await ensureTts();
      const audio = await tts.generate(msg.text, { voice: msg.voice || "af_heart" });
      const pcm = audio.audio instanceof Float32Array ? audio.audio : new Float32Array(audio.audio);
      self.postMessage(
        { type: "audio", id: msg.id, pcm, samplingRate: audio.sampling_rate || 24000 },
        [pcm.buffer]
      );
    }
  } catch (err) {
    self.postMessage({ type: "error", id: msg.id, error: String(err?.message || err) });
  }
};
