(function () {
  var wasmExports = null;
  var hits = 0;

  var wasmStatus = document.getElementById("wasmStatus");
  var bridgeStatus = document.getElementById("bridgeStatus");
  var modeStatus = document.getElementById("modeStatus");
  var counterStatus = document.getElementById("counterStatus");
  var noteInput = document.getElementById("noteInput");
  var logEl = document.getElementById("log");

  function setLog(text) {
    logEl.textContent = text;
  }

  function refreshBridge() {
    if (window.rna) {
      bridgeStatus.textContent = "window.rna: OK";
      bridgeStatus.className = "pill ok";
      var mode = window.rna.getNavMode();
      modeStatus.textContent = "Mode: " + mode;
      var savedHits = window.rna.storageGet("hits");
      if (savedHits !== null && savedHits !== undefined) {
        hits = parseInt(savedHits, 10) || 0;
        counterStatus.textContent = "Hits: " + hits;
      }
      var savedNote = window.rna.storageGet("note");
      if (savedNote) {
        noteInput.value = savedNote;
      }
    } else {
      bridgeStatus.textContent = "window.rna: Missing";
    }
  }

  function loadWasm() {
    fetch("demo.wasm")
      .then(function (resp) {
        var ct = resp.headers.get("content-type") || "";
        return resp.arrayBuffer().then(function (buf) {
          return { buf: buf, ct: ct };
        });
      })
      .then(function (data) {
        return WebAssembly.instantiate(data.buf, {}).then(function (result) {
          wasmExports = result.instance.exports;
          var sample = wasmExports.add(19, 23);
          wasmStatus.textContent = "Wasm OK • " + (data.ct || "application/wasm") + " • 19+23=" + sample;
          wasmStatus.className = "pill ok";
          setLog("Instantiated single-threaded demo.wasm (" + data.buf.byteLength + " bytes).");
        });
      })
      .catch(function (err) {
        wasmStatus.textContent = "Wasm Error";
        setLog("Failed to load demo.wasm: " + String(err));
      });
  }

  document.getElementById("btnCompute").addEventListener("click", function () {
    hits += 1;
    counterStatus.textContent = "Hits: " + hits;
    if (wasmExports) {
      var sum = wasmExports.add(19, 23);
      var score = wasmExports.hit_score(hits);
      setLog("Wasm add(19,23) = " + sum + " | hit_score(" + hits + ") = " + score);
    } else {
      setLog("Wasm module not ready yet.");
    }
  });

  document.getElementById("btnSave").addEventListener("click", function () {
    if (window.rna && window.rna.storageSet("hits", String(hits))) {
      window.rna.showToast("Saved hits: " + hits);
      setLog("Saved hits=" + hits + " to isolated app storage.");
    } else {
      setLog("Storage capability unavailable.");
    }
  });

  document.getElementById("btnToast").addEventListener("click", function () {
    if (window.rna) {
      window.rna.showToast("RNA Wasm Bridge Active (hits=" + hits + ")");
      setLog("Triggered native toast via window.rna.showToast().");
    }
  });

  document.getElementById("btnCursor").addEventListener("click", function () {
    if (window.rna) {
      window.rna.requestNavMode("cursor");
      modeStatus.textContent = "Mode: cursor";
      setLog("Switched runtime input to cursor mode.");
    }
  });

  document.getElementById("btnDpad").addEventListener("click", function () {
    if (window.rna) {
      window.rna.requestNavMode("dpad");
      modeStatus.textContent = "Mode: dpad";
      setLog("Switched runtime input to dpad mode.");
    }
  });

  document.getElementById("btnSaveNote").addEventListener("click", function () {
    var val = noteInput.value || "";
    if (window.rna && window.rna.storageSet("note", val)) {
      window.rna.showToast("Note saved");
      setLog("Saved note (" + val.length + " chars).");
    }
  });

  document.getElementById("btnExit").addEventListener("click", function () {
    if (window.rna) {
      window.rna.exitApp();
    }
  });

  refreshBridge();
  loadWasm();
})();
