/* Unified Zero-API-Key Voice I/O Engine for Chrome on Steroids (Windows Desktop)
 *
 * STT Fallback Chain:
 *   1. Local Whisper WASM Web Worker (16kHz mono PCM + energy-based VAD auto-stop ~1.2s after speech ends)
 *   2. Native local SpeechRecognition (processLocally: true check) when Option 1 selected
 *   3. Optional BYOK Groq whisper-large-v3-turbo (strictly user-supplied key in Settings; empty by default)
 *
 * TTS Fallback Chain:
 *   1. Windows Native window.speechSynthesis (instant 0 MB, real-time sentence-chunking queue)
 *   2. Local Neural Kokoro-82M ONNX worker (when user picks Option 2 or enables Natural Neural Voice)
 *      with automatic fallback to window.speechSynthesis on failure or while downloading.
 */
(function (root) {
  class VoiceEngine {
    constructor(callbacks) {
      this.cb = callbacks || {};
      this.whisperWorker = null;
      this.ttsWorker = null;
      this.whisperReady = false;
      this.ttsWorkerReady = false;

      this.isListening = false;
      this.isSpeaking = false;
      this.audioCtx = null;
      this.mediaStream = null;
      this.scriptNode = null;
      this.nativeRec = null;

      // Real-time sentence-chunking TTS queue
      this.speechQueue = [];
      this.streamBuffer = "";
      this.queueActive = false;
      this.activeAudioSource = null;
      this.playbackCtx = null;
    }

    getSettings() {
      return this.cb.getSettings ? this.cb.getSettings() : {};
    }

    /* ── Preload / Download Local AI Natural Voice Pack (Whisper + Kokoro) ── */
    preloadLocalPack(modelId = "onnx-community/whisper-tiny.en") {
      this.ensureWhisperWorker();
      this.ensureTtsWorker();
      this.whisperWorker.postMessage({ type: "preload", modelId });
      this.ttsWorker.postMessage({ type: "preload" });
    }

    ensureWhisperWorker() {
      if (this.whisperWorker) return this.whisperWorker;
      const url = browser.runtime.getURL("voice/whisper-worker.bundle.js");
      this.whisperWorker = new Worker(url);
      this.whisperWorker.onmessage = (ev) => {
        const msg = ev.data || {};
        if (msg.type === "progress") {
          this.cb.onDownloadProgress?.("stt", msg.percent || 0, msg.status || "Downloading Whisper…");
        } else if (msg.type === "ready") {
          this.whisperReady = true;
          this.cb.onDownloadProgress?.("stt", 100, "Whisper ready (offline)");
        } else if (msg.type === "result") {
          this.cb.onListeningState?.(false);
          if (msg.text) this.cb.onTranscript?.(msg.text);
        } else if (msg.type === "error") {
          this.cb.onListeningState?.(false);
          this.cb.onVoiceError?.(msg.error || "Local Whisper error");
        }
      };
      return this.whisperWorker;
    }

    ensureTtsWorker() {
      if (this.ttsWorker) return this.ttsWorker;
      const url = browser.runtime.getURL("voice/tts-worker.bundle.js");
      this.ttsWorker = new Worker(url);
      this.ttsWorker.onmessage = (ev) => {
        const msg = ev.data || {};
        if (msg.type === "progress") {
          this.cb.onDownloadProgress?.("tts", msg.percent || 0, msg.status || "Downloading Neural Voice…");
        } else if (msg.type === "ready") {
          this.ttsWorkerReady = true;
          this.cb.onDownloadProgress?.("tts", 100, "Natural Voice ready (offline)");
        } else if (msg.type === "audio" && msg.pcm) {
          this._playPcmAndAdvance(msg.pcm, msg.samplingRate || 24000);
        } else if (msg.type === "error") {
          // Automatic graceful fallback to Windows native speechSynthesis
          this.cb.onVoiceError?.(`Neural TTS fallback to Windows voice: ${msg.error || ""}`);
          if (this._currentSentence) {
            this._speakWithNative(this._currentSentence, () => this._drainQueue());
          } else {
            this._drainQueue();
          }
        }
      };
      return this.ttsWorker;
    }

    /* ── STT Entry Point ── */
    async startListening() {
      if (this.isListening) {
        this.stopListening();
        return;
      }
      this.stopSpeaking();
      const s = this.getSettings();

      // Optional BYOK Groq Whisper Cloud STT (strictly user-supplied)
      if (s.voiceEngine === "byok_groq" && s.groqApiKey && s.groqApiKey.trim()) {
        return this._startVadCapture({ mode: "groq", apiKey: s.groqApiKey.trim() });
      }

      // Option 1: Try native local SpeechRecognition (processLocally: true) first
      if (s.voiceEngine === "windows") {
        const recCtor = window.SpeechRecognition || window.webkitSpeechRecognition;
        if (recCtor) {
          const started = await this._tryNativeSpeechRecognition(recCtor);
          if (started) return;
        }
        // LibreWolf strips Mozilla ML endpoints; smoothly offer/fall back to Local Whisper
        if (this.whisperReady || s.whisperAutoFallback) {
          return this._startVadCapture({ mode: "whisper", modelId: s.whisperModel || "onnx-community/whisper-tiny.en" });
        }
        this.cb.onRequestWhisperUpgrade?.();
        return;
      }

      // Option 2: Local Whisper WASM (default offline natural pack)
      return this._startVadCapture({ mode: "whisper", modelId: s.whisperModel || "onnx-community/whisper-tiny.en" });
    }

    stopListening() {
      this.isListening = false;
      this.cb.onListeningState?.(false);
      try { this.nativeRec?.stop(); } catch {}
      this.nativeRec = null;
      this._finishVadCapture?.();
    }

    async _tryNativeSpeechRecognition(RecCtor) {
      return new Promise((resolve) => {
        try {
          const rec = new RecCtor();
          rec.continuous = false;
          rec.interimResults = true;
          rec.lang = navigator.language || "en-US";
          // Request local-only processing where supported
          if ("processLocally" in rec) rec.processLocally = true;
          let resolved = false;
          const ok = () => { if (!resolved) { resolved = true; resolve(true); } };

          rec.onstart = () => {
            this.isListening = true;
            this.cb.onListeningState?.(true);
            ok();
          };
          rec.onresult = (ev) => {
            let finalText = "";
            let interim = "";
            for (let i = ev.resultIndex; i < ev.results.length; i++) {
              const t = ev.results[i][0]?.transcript || "";
              if (ev.results[i].isFinal) finalText += t;
              else interim += t;
            }
            if (interim) this.cb.onInterimTranscript?.(interim);
            if (finalText.trim()) {
              this.isListening = false;
              this.cb.onListeningState?.(false);
              this.cb.onTranscript?.(finalText.trim());
            }
          };
          rec.onerror = () => {
            this.isListening = false;
            this.cb.onListeningState?.(false);
            if (!resolved) { resolved = true; resolve(false); }
          };
          rec.onend = () => {
            this.isListening = false;
            this.cb.onListeningState?.(false);
          };
          this.nativeRec = rec;
          rec.start();
          setTimeout(() => { if (!resolved) { resolved = true; resolve(false); } }, 900);
        } catch {
          resolve(false);
        }
      });
    }

    async _startVadCapture(target) {
      try {
        const stream = await navigator.mediaDevices.getUserMedia({
          audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true }
        });
        const AudioCtx = window.AudioContext || window.webkitAudioContext;
        const ctx = new AudioCtx();
        const source = ctx.createMediaStreamSource(stream);
        const proc = ctx.createScriptProcessor(4096, 1, 1);

        const chunks = [];
        let speechStarted = false;
        let lastSpeechAt = Date.now();
        const startedAt = Date.now();
        const SILENCE_MS = 1200; // Auto-stop ~1.2s after speech ends
        const SPEECH_RMS = 0.018;

        this.isListening = true;
        this.audioCtx = ctx;
        this.mediaStream = stream;
        this.scriptNode = proc;
        this.cb.onListeningState?.(true);

        const finalize = async () => {
          this._finishVadCapture = null;
          this.isListening = false;
          try { proc.disconnect(); source.disconnect(); } catch {}
          try { stream.getTracks().forEach((t) => t.stop()); } catch {}
          const inRate = ctx.sampleRate || 48000;
          try { await ctx.close(); } catch {}

          const total = chunks.reduce((a, b) => a + b.length, 0);
          if (total < 1600) {
            this.cb.onListeningState?.(false);
            return;
          }
          const merged = new Float32Array(total);
          let off = 0;
          for (const c of chunks) { merged.set(c, off); off += c.length; }
          const pcm16k = downsampleTo16k(merged, inRate);

          this.cb.onInterimTranscript?.("Transcribing…");
          if (target.mode === "groq") {
            await this._transcribeWithGroq(pcm16k, target.apiKey);
          } else {
            this.ensureWhisperWorker().postMessage({
              type: "transcribe",
              id: Date.now(),
              modelId: target.modelId,
              audio: pcm16k
            });
          }
        };
        this._finishVadCapture = finalize;

        proc.onaudioprocess = (ev) => {
          if (!this.isListening) return;
          const input = ev.inputBuffer.getChannelData(0);
          chunks.push(new Float32Array(input));
          let sum = 0;
          for (let i = 0; i < input.length; i++) sum += input[i] * input[i];
          const rms = Math.sqrt(sum / input.length);
          this.cb.onAudioLevel?.(Math.min(1, rms * 14));

          const now = Date.now();
          if (rms >= SPEECH_RMS) {
            speechStarted = true;
            lastSpeechAt = now;
          } else if (speechStarted && now - lastSpeechAt >= SILENCE_MS) {
            finalize();
          } else if (!speechStarted && now - startedAt >= 12000) {
            finalize();
          }
        };

        source.connect(proc);
        proc.connect(ctx.destination);
      } catch (err) {
        this.isListening = false;
        this.cb.onListeningState?.(false);
        this.cb.onVoiceError?.(`Microphone access denied or unavailable: ${err?.message || err}`);
      }
    }

    async _transcribeWithGroq(pcm16k, apiKey) {
      try {
        const wavBlob = encodeWav16k(pcm16k);
        const form = new FormData();
        form.append("file", wavBlob, "speech.wav");
        form.append("model", "whisper-large-v3-turbo");
        const resp = await fetch("https://api.groq.com/openai/v1/audio/transcriptions", {
          method: "POST",
          headers: { Authorization: `Bearer ${apiKey}` },
          body: form
        });
        if (!resp.ok) throw new Error(`Groq STT HTTP ${resp.status}`);
        const json = await resp.json();
        this.cb.onListeningState?.(false);
        if (json.text && json.text.trim()) this.cb.onTranscript?.(json.text.trim());
      } catch (err) {
        this.cb.onListeningState?.(false);
        this.cb.onVoiceError?.(String(err?.message || err));
      }
    }

    /* ── Real-Time Sentence-Chunking TTS Queue ── */
    feedStreamingText(fullText, isFinal = false) {
      const s = this.getSettings();
      if (s.autoSpeak === false) return;
      const clean = stripMarkdownForSpeech(fullText);
      if (clean.length <= this._lastFedLen && !isFinal) return;
      const delta = clean.slice(this._lastFedLen || 0);
      this._lastFedLen = clean.length;
      this.streamBuffer += delta;

      const sentenceRe = /[^.!?\n]+[.!?\n]+/g;
      let match;
      let lastIdx = 0;
      while ((match = sentenceRe.exec(this.streamBuffer)) !== null) {
        const sentence = match[0].trim();
        if (sentence) this.speechQueue.push(sentence);
        lastIdx = sentenceRe.lastIndex;
      }
      this.streamBuffer = this.streamBuffer.slice(lastIdx);

      if (isFinal) {
        const tail = this.streamBuffer.trim();
        if (tail) this.speechQueue.push(tail);
        this.streamBuffer = "";
        this._lastFedLen = 0;
      }
      if (!this.queueActive && this.speechQueue.length > 0) {
        this._drainQueue();
      }
    }

    speakFullText(text) {
      this.stopSpeaking();
      const clean = stripMarkdownForSpeech(text);
      if (!clean) return;
      const parts = clean.match(/[^.!?\n]+[.!?\n]*/g) || [clean];
      for (const p of parts) {
        const t = p.trim();
        if (t) this.speechQueue.push(t);
      }
      this._drainQueue();
    }

    stopSpeaking() {
      this.speechQueue = [];
      this.streamBuffer = "";
      this._lastFedLen = 0;
      this.queueActive = false;
      this.isSpeaking = false;
      this._currentSentence = null;
      try { window.speechSynthesis?.cancel(); } catch {}
      try { this.activeAudioSource?.stop(); } catch {}
      this.activeAudioSource = null;
      this.cb.onSpeakingState?.(false);
    }

    _drainQueue() {
      if (this.speechQueue.length === 0) {
        this.queueActive = false;
        this.isSpeaking = false;
        this._currentSentence = null;
        this.cb.onSpeakingState?.(false);
        this.cb.onSpeechFinished?.();
        return;
      }
      this.queueActive = true;
      this.isSpeaking = true;
      this.cb.onSpeakingState?.(true);
      const sentence = this.speechQueue.shift();
      this._currentSentence = sentence;

      const s = this.getSettings();
      if (s.ttsEngine === "local_neural" && this.ttsWorkerReady) {
        this.ensureTtsWorker().postMessage({ type: "synthesize", id: Date.now(), text: sentence, voice: s.neuralVoice || "af_heart" });
      } else {
        this._speakWithNative(sentence, () => this._drainQueue());
      }
    }

    _speakWithNative(sentence, onDone) {
      if (!("speechSynthesis" in window)) { onDone(); return; }
      const u = new SpeechSynthesisUtterance(sentence);
      const s = this.getSettings();
      u.rate = Number(s.ttsRate || 1.0);
      if (s.ttsVoiceName) {
        const match = window.speechSynthesis.getVoices().find((v) => v.name === s.ttsVoiceName);
        if (match) u.voice = match;
      }
      u.onend = onDone;
      u.onerror = onDone;
      try {
        window.speechSynthesis.speak(u);
      } catch {
        onDone();
      }
    }

    _playPcmAndAdvance(pcm, sampleRate) {
      try {
        const AudioCtx = window.AudioContext || window.webkitAudioContext;
        if (!this.playbackCtx || this.playbackCtx.state === "closed") {
          this.playbackCtx = new AudioCtx();
        }
        const buf = this.playbackCtx.createBuffer(1, pcm.length, sampleRate);
        buf.copyToChannel(pcm, 0);
        const src = this.playbackCtx.createBufferSource();
        src.buffer = buf;
        src.playbackRate.value = Number(this.getSettings().ttsRate || 1.0);
        src.connect(this.playbackCtx.destination);
        src.onended = () => {
          this.activeAudioSource = null;
          if (this.queueActive) this._drainQueue();
        };
        this.activeAudioSource = src;
        src.start();
      } catch {
        if (this._currentSentence) this._speakWithNative(this._currentSentence, () => this._drainQueue());
        else this._drainQueue();
      }
    }
  }

  function stripMarkdownForSpeech(text) {
    return String(text || "")
      .replace(/```[\s\S]*?```/g, " Code block omitted. ")
      .replace(/`([^`]+)`/g, "$1")
      .replace(/\*\*([^*]+)\*\*/g, "$1")
      .replace(/\*([^*]+)\*/g, "$1")
      .replace(/#+\s*/g, "")
      .replace(/\[([^\]]+)\]\([^)]+\)/g, "$1")
      .replace(/\s+/g, " ")
      .trim();
  }

  function downsampleTo16k(buffer, inputRate) {
    if (inputRate === 16000) return buffer;
    const ratio = inputRate / 16000;
    const newLen = Math.round(buffer.length / ratio);
    const out = new Float32Array(newLen);
    let offsetResult = 0;
    let offsetBuffer = 0;
    while (offsetResult < out.length) {
      const next = Math.round((offsetResult + 1) * ratio);
      let acc = 0, count = 0;
      for (let i = offsetBuffer; i < next && i < buffer.length; i++) {
        acc += buffer[i]; count++;
      }
      out[offsetResult++] = count > 0 ? acc / count : 0;
      offsetBuffer = next;
    }
    return out;
  }

  function encodeWav16k(samples) {
    const buf = new ArrayBuffer(44 + samples.length * 2);
    const v = new DataView(buf);
    const writeStr = (o, s) => { for (let i = 0; i < s.length; i++) v.setUint8(o + i, s.charCodeAt(i)); };
    writeStr(0, "RIFF");
    v.setUint32(4, 36 + samples.length * 2, true);
    writeStr(8, "WAVE");
    writeStr(12, "fmt ");
    v.setUint32(16, 16, true);
    v.setUint16(20, 1, true);
    v.setUint16(22, 1, true);
    v.setUint32(24, 16000, true);
    v.setUint32(28, 32000, true);
    v.setUint16(32, 2, true);
    v.setUint16(34, 16, true);
    writeStr(36, "data");
    v.setUint32(40, samples.length * 2, true);
    let offset = 44;
    for (let i = 0; i < samples.length; i++, offset += 2) {
      const s = Math.max(-1, Math.min(1, samples[i]));
      v.setInt16(offset, s < 0 ? s * 0x8000 : s * 0x7fff, true);
    }
    return new Blob([buf], { type: "audio/wav" });
  }

  root.CosVoiceEngine = VoiceEngine;
})(typeof globalThis !== "undefined" ? globalThis : window);
