/* Local Whisper WASM Speech-to-Text Web Worker (zero API keys, offline cached in CacheStorage/IndexedDB).
 * Bundled locally via esbuild with ONNX Runtime WASM files in dist/vendor/ (never loads remote JS from CDNs).
 */
import { env, pipeline } from "@huggingface/transformers";

// Point ONNX Runtime WASM loader at bundled local vendor directory inside the XPI
try {
  env.allowLocalModels = false;
  env.useBrowserCache = true;
  if (env.backends && env.backends.onnx && env.backends.onnx.wasm) {
    env.backends.onnx.wasm.wasmPaths = self.location.href.replace(/\/voice\/.*$/, "/vendor/");
    env.backends.onnx.wasm.numThreads = 1;
  }
} catch {}

let transcriber = null;
let loadedModelId = "";

async function ensureModel(modelId) {
  if (transcriber && loadedModelId === modelId) return transcriber;
  self.postMessage({ type: "progress", stage: "loading", model: modelId, percent: 5, status: `Preparing ${modelId}…` });
  transcriber = await pipeline("automatic-speech-recognition", modelId, {
    dtype: "q8",
    progress_callback: (info) => {
      if (info && typeof info.progress === "number") {
        self.postMessage({
          type: "progress",
          stage: "downloading",
          model: modelId,
          percent: Math.round(info.progress),
          status: info.file ? `Downloading ${info.file} (${Math.round(info.progress)}%)` : `Downloading (${Math.round(info.progress)}%)`
        });
      }
    }
  });
  loadedModelId = modelId;
  self.postMessage({ type: "ready", model: modelId });
  return transcriber;
}

self.onmessage = async (ev) => {
  const msg = ev.data || {};
  try {
    if (msg.type === "preload") {
      await ensureModel(msg.modelId || "onnx-community/whisper-tiny.en");
      return;
    }
    if (msg.type === "transcribe") {
      const modelId = msg.modelId || "onnx-community/whisper-tiny.en";
      const asr = await ensureModel(modelId);
      const audio = msg.audio; // Float32Array 16kHz mono PCM
      const result = await asr(audio, {
        language: modelId.endsWith(".en") ? undefined : "english",
        task: "transcribe",
        chunk_length_s: 20,
        stride_length_s: 4
      });
      const text = (result && result.text ? String(result.text) : "").trim();
      self.postMessage({ type: "result", id: msg.id, text });
    }
  } catch (err) {
    self.postMessage({ type: "error", id: msg.id, error: String(err?.message || err) });
  }
};
