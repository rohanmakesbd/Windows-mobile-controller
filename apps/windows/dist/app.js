// Universal Gamepad dashboard frontend.
// Plain JS, no bundler: Tauri's `withGlobalTauri` injects `window.__TAURI__`,
// so every call below goes through `invoke()` to the Rust commands in
// `src-tauri/src/commands.rs`. Nothing here ever creates a binding directly;
// the wizard and scanner screens only ever send the user's *confirmed*
// choices to the backend.

const { invoke } = window.__TAURI__.core;

const content = document.getElementById("content");
const views = {};
let currentView = "home";
let lastStatus = null;

function toast(message, kind = "ok") {
  const el = document.createElement("div");
  el.className = `toast ${kind}`;
  el.textContent = message;
  document.body.appendChild(el);
  setTimeout(() => el.remove(), 3200);
}

async function call(cmd, args) {
  try {
    return await invoke(cmd, args);
  } catch (err) {
    toast(typeof err === "string" ? err : JSON.stringify(err), "error");
    throw err;
  }
}

function escapeHtml(s) {
  return String(s ?? "").replace(/[&<>"']/g, (c) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;",
  }[c]));
}

function confidenceBadge(conf) {
  const cls = conf.replace(/_/g, "-");
  const label = conf.replace(/_/g, " ");
  return `<span class="badge ${cls}">${escapeHtml(label)}</span>`;
}

// ------------------------------------------------------------- Nav --------

document.querySelectorAll(".nav-btn").forEach((btn) => {
  btn.addEventListener("click", () => switchView(btn.dataset.view));
});

function switchView(name) {
  currentView = name;
  document.querySelectorAll(".nav-btn").forEach((b) => {
    b.classList.toggle("active", b.dataset.view === name);
  });
  views[name]();
}

// ------------------------------------------------------------- Home -------

views.home = async function renderHome() {
  const status = lastStatus ?? (await call("get_status"));
  const pairing = status.pairing;
  content.innerHTML = `
    <h1>Home</h1>
    <p class="sub">${escapeHtml(status.pc_name)} &middot; version ${escapeHtml(status.app_version)} &middot; port ${status.port}</p>
    <div class="row">
      <div class="card">
        <h2>Agent</h2>
        <p>Status: <strong>${status.running ? "Running" : "Stopped"}</strong></p>
        <p>Active game: ${escapeHtml(status.active_game ?? "— none —")}</p>
        <p>Active profile: ${escapeHtml(status.active_profile ?? "— none —")}</p>
        <p>Input: ${status.input_enabled ? "<span style='color:var(--ok)'>enabled</span>" : "<span style='color:var(--danger)'>EMERGENCY STOPPED</span>"}</p>
        <button class="btn" id="toggle-agent">${status.running ? "Stop agent" : "Start agent"}</button>
        <button class="btn danger" id="toggle-estop">${status.input_enabled ? "Emergency stop" : "Resume input"}</button>
      </div>
      <div class="card">
        <h2>Pair a phone</h2>
        ${pairing ? `
          <div class="qr-wrap"><img alt="Pairing QR code" src="${pairing.svg_data_uri}" /></div>
          <p class="mono">${escapeHtml(pairing.uri)}</p>
          <p>Manual entry — Host: <strong>${escapeHtml(pairing.manual_host)}</strong>,
             Port: <strong>${pairing.manual_port}</strong>,
             Fingerprint: <span class="mono">${escapeHtml(pairing.manual_fingerprint)}</span>,
             Token: <span class="mono">${escapeHtml(pairing.manual_token)}</span></p>
          <button class="btn secondary" id="new-token">Generate a new one-time code</button>
          <p class="sub">Codes expire after 10 minutes or first use.</p>
        ` : `<p class="empty">Start the agent to show a pairing code.</p>`}
      </div>
    </div>
  `;
  document.getElementById("toggle-agent").onclick = async () => {
    if (status.running) await call("stop_agent");
    else await call("start_agent");
    await refreshStatus();
    views.home();
  };
  document.getElementById("toggle-estop").onclick = async () => {
    await call("toggle_emergency_stop");
    await refreshStatus();
    views.home();
  };
  const tokenBtn = document.getElementById("new-token");
  if (tokenBtn) {
    tokenBtn.onclick = async () => {
      await call("new_pairing_token");
      await refreshStatus();
      views.home();
    };
  }
};

// ---------------------------------------------------------- Devices -------

views.devices = async function renderDevices() {
  const devices = await call("list_devices");
  content.innerHTML = `
    <h1>Paired devices</h1>
    <p class="sub">Revoke a device to immediately disconnect it and require re-pairing.</p>
    <div class="card">
      ${devices.length === 0 ? `<p class="empty">No phone has paired yet.</p>` : `
        <table>
          <thead><tr><th>Device</th><th>ID</th><th></th></tr></thead>
          <tbody>
            ${devices.map((d) => `
              <tr>
                <td>${escapeHtml(d.name)}</td>
                <td class="mono">${escapeHtml(d.id)}</td>
                <td><button class="btn danger revoke-btn" data-id="${escapeHtml(d.id)}">Forget this device</button></td>
              </tr>
            `).join("")}
          </tbody>
        </table>
      `}
    </div>
  `;
  document.querySelectorAll(".revoke-btn").forEach((btn) => {
    btn.onclick = async () => {
      await call("revoke_device", { id: btn.dataset.id });
      toast("Device revoked");
      views.devices();
    };
  });
};

// ---------------------------------------------------------- Profiles ------

views.profiles = async function renderProfiles() {
  const profiles = await call("list_profiles");
  content.innerHTML = `
    <h1>Profiles</h1>
    <div class="card flex-between">
      <div>
        <input type="text" id="dup-source" placeholder="existing profile id" />
        <input type="text" id="dup-new-id" placeholder="new profile id" />
        <button class="btn secondary" id="dup-btn">Duplicate</button>
      </div>
      <div>
        <button class="btn secondary" id="import-btn">Import from clipboard / file text</button>
      </div>
    </div>
    <div class="card">
      ${profiles.length === 0 ? `<p class="empty">No profiles yet. Use the Key Capture Wizard or the Config scanner to create one.</p>` : `
        <table>
          <thead><tr><th>Game</th><th>ID</th><th>Bindings</th><th>Confidence</th><th></th></tr></thead>
          <tbody>
            ${profiles.map((p) => {
              const confidences = [...new Set(p.bindings.map((b) => b.confidence))];
              return `
              <tr>
                <td>${escapeHtml(p.game_name)}</td>
                <td class="mono">${escapeHtml(p.profile_id)}</td>
                <td>${p.bindings.length}</td>
                <td>${confidences.map(confidenceBadge).join(" ")}</td>
                <td>
                  <button class="btn activate-btn" data-id="${escapeHtml(p.profile_id)}">Activate</button>
                  <button class="btn secondary export-btn" data-id="${escapeHtml(p.profile_id)}">Export</button>
                  <button class="btn danger delete-btn" data-id="${escapeHtml(p.profile_id)}">Delete</button>
                </td>
              </tr>`;
            }).join("")}
          </tbody>
        </table>
      `}
    </div>
    <div id="export-area"></div>
  `;
  document.querySelectorAll(".activate-btn").forEach((btn) => {
    btn.onclick = async () => {
      await call("activate_profile", { id: btn.dataset.id, game: null });
      toast("Profile activated");
    };
  });
  document.querySelectorAll(".delete-btn").forEach((btn) => {
    btn.onclick = async () => {
      await call("delete_profile", { id: btn.dataset.id });
      views.profiles();
    };
  });
  document.querySelectorAll(".export-btn").forEach((btn) => {
    btn.onclick = async () => {
      const json = await call("export_profile", { id: btn.dataset.id });
      document.getElementById("export-area").innerHTML = `
        <div class="card"><h2>Exported JSON</h2><textarea style="width:100%;height:160px" readonly>${escapeHtml(json)}</textarea></div>
      `;
    };
  });
  document.getElementById("dup-btn").onclick = async () => {
    const source = document.getElementById("dup-source").value.trim();
    const newId = document.getElementById("dup-new-id").value.trim();
    if (!source || !newId) return toast("Fill in both profile ids", "error");
    await call("duplicate_profile", { source, newId });
    views.profiles();
  };
  document.getElementById("import-btn").onclick = async () => {
    document.getElementById("export-area").innerHTML = `
      <div class="card">
        <h2>Paste profile JSON</h2>
        <textarea id="import-json" style="width:100%;height:160px"></textarea><br/><br/>
        <button class="btn" id="do-import">Import</button>
      </div>
    `;
    document.getElementById("do-import").onclick = async () => {
      const json = document.getElementById("import-json").value;
      await call("import_profile", { json });
      toast("Profile imported");
      views.profiles();
    };
  };
};

// ------------------------------------------------------------ Wizard ------

let wizardCtx = null;

views.wizard = async function renderWizard(state) {
  if (!state) {
    content.innerHTML = `
      <h1>Key Capture Wizard</h1>
      <p class="sub">Nothing becomes an active binding until you click Confirm.</p>
      <div class="card">
        <label>Profile id <input type="text" id="w-id" placeholder="valorant" /></label><br/><br/>
        <label>Game name <input type="text" id="w-name" placeholder="Valorant" /></label><br/><br/>
        <label>Process name (optional) <input type="text" id="w-proc" placeholder="VALORANT-Win64-Shipping.exe" /></label><br/><br/>
        <button class="btn" id="w-start">Start wizard</button>
      </div>
    `;
    document.getElementById("w-start").onclick = async () => {
      const profileId = document.getElementById("w-id").value.trim();
      const gameName = document.getElementById("w-name").value.trim();
      const processName = document.getElementById("w-proc").value.trim() || null;
      if (!profileId || !gameName) return toast("Profile id and game name are required", "error");
      wizardCtx = { profileId, gameName };
      const s = await call("wizard_start", { profileId, gameName, processName });
      views.wizard(s);
    };
    return;
  }

  const pct = state.actions_total ? Math.round((100 * state.actions_done) / state.actions_total) : 0;
  let body = "";
  if (state.step.step === "done") {
    body = `<p>All actions captured. Click Finish to save this profile.</p>
            <button class="btn" id="w-finish">Finish &amp; save</button>
            <button class="btn secondary" id="w-cancel">Cancel</button>`;
  } else if (state.step.step === "await_key") {
    const isMove = state.step.action === "MOVE";
    body = isMove ? `
      <p>Press the four movement keys (typically WASD or arrow keys).</p>
      <div class="row">
        <input type="text" id="mv-up" placeholder="up (w)" />
        <input type="text" id="mv-down" placeholder="down (s)" />
        <input type="text" id="mv-left" placeholder="left (a)" />
        <input type="text" id="mv-right" placeholder="right (d)" />
      </div><br/>
      <button class="btn" id="w-move-confirm">Confirm movement keys</button>
      <button class="btn secondary" id="w-skip">Skip this action</button>
    ` : `
      <div class="key-capture" id="key-capture" tabindex="0">Press a key for<br/>${escapeHtml(state.step.display_name)}</div>
      <button class="btn secondary" id="w-skip">Skip this action</button>
      <button class="btn secondary" id="w-cancel">Cancel wizard</button>
    `;
  } else if (state.step.step === "confirm") {
    body = `
      <p>You pressed: <strong>${escapeHtml(state.step.key)}</strong> for <strong>${escapeHtml(state.step.display_name)}</strong></p>
      <button class="btn" id="w-confirm">Confirm</button>
      <button class="btn secondary" id="w-retry">Retry</button>
      <button class="btn secondary" id="w-skip">Skip</button>
    `;
  }

  content.innerHTML = `
    <h1>Key Capture Wizard</h1>
    <p class="sub">${escapeHtml(wizardCtx?.gameName ?? "")} &middot; ${state.actions_done} / ${state.actions_total} actions</p>
    <div class="progress-bar"><div style="width:${pct}%"></div></div>
    <div class="card">${body}</div>
  `;

  const capture = document.getElementById("key-capture");
  if (capture) {
    capture.focus();
    capture.addEventListener("keydown", async (e) => {
      e.preventDefault();
      const key = e.key.length === 1 ? e.key : e.key.toLowerCase();
      const s = await call("wizard_on_key", { raw: key });
      views.wizard(s);
    }, { once: true });
  }
  const moveBtn = document.getElementById("w-move-confirm");
  if (moveBtn) {
    moveBtn.onclick = async () => {
      const up = document.getElementById("mv-up").value.trim();
      const down = document.getElementById("mv-down").value.trim();
      const left = document.getElementById("mv-left").value.trim();
      const right = document.getElementById("mv-right").value.trim();
      const s = await call("wizard_confirm_move_keys", { up, down, left, right });
      views.wizard(s);
    };
  }
  const confirmBtn = document.getElementById("w-confirm");
  if (confirmBtn) confirmBtn.onclick = async () => views.wizard(await call("wizard_confirm"));
  const retryBtn = document.getElementById("w-retry");
  if (retryBtn) retryBtn.onclick = async () => views.wizard(await call("wizard_retry"));
  const skipBtn = document.getElementById("w-skip");
  if (skipBtn) skipBtn.onclick = async () => views.wizard(await call("wizard_skip"));
  const cancelBtn = document.getElementById("w-cancel");
  if (cancelBtn) cancelBtn.onclick = async () => { await call("wizard_cancel"); wizardCtx = null; views.wizard(); };
  const finishBtn = document.getElementById("w-finish");
  if (finishBtn) finishBtn.onclick = async () => {
    await call("wizard_finish");
    toast("Profile saved");
    wizardCtx = null;
    switchView("profiles");
  };
};

// ----------------------------------------------------------- Scanner ------

let scanResult = null;
let scanPath = null;

views.scanner = async function renderScanner() {
  content.innerHTML = `
    <h1>Config scanner</h1>
    <p class="sub">Finds "action = key" style settings in a game's own config files. Everything found is only a suggestion — nothing becomes a binding until you check it below and click Save.</p>
    <div class="card">
      <button class="btn" id="pick-folder">Choose game folder…</button>
      <span class="mono">${scanPath ? escapeHtml(scanPath) : "no folder chosen"}</span>
    </div>
    <div id="scan-results"></div>
  `;
  document.getElementById("pick-folder").onclick = async () => {
    const path = await call("pick_game_folder");
    if (!path) return;
    scanPath = path;
    const result = await call("scan_folder", { path });
    scanResult = result;
    renderScanResults();
  };
  if (scanResult) renderScanResults();
};

function renderScanResults() {
  const area = document.getElementById("scan-results");
  if (!area) return;
  const r = scanResult;
  area.innerHTML = `
    <div class="card">
      <p>Read ${r.files_read} file(s), skipped ${r.files_skipped.length}.</p>
      ${r.suggestions.length === 0 ? `<p class="empty">No "action = key" style settings found in this folder.</p>` : `
        <table>
          <thead><tr><th></th><th>Action</th><th>Key</th><th>From</th></tr></thead>
          <tbody>
            ${r.suggestions.map((s, i) => `
              <tr>
                <td><input type="checkbox" class="sugg-check" data-i="${i}" checked /></td>
                <td>${escapeHtml(s.action)} <span class="sub">(${escapeHtml(s.raw_name)})</span></td>
                <td>${escapeHtml(s.key)}</td>
                <td class="mono">${escapeHtml(s.file)}</td>
              </tr>
            `).join("")}
          </tbody>
        </table>
        <br/>
        <input type="text" id="scan-profile-id" placeholder="profile id" />
        <input type="text" id="scan-game-name" placeholder="game name" />
        <button class="btn" id="save-scan">Save checked suggestions as a profile</button>
      `}
    </div>
  `;
  const saveBtn = document.getElementById("save-scan");
  if (saveBtn) {
    saveBtn.onclick = async () => {
      const profileId = document.getElementById("scan-profile-id").value.trim();
      const gameName = document.getElementById("scan-game-name").value.trim();
      if (!profileId || !gameName) return toast("Profile id and game name are required", "error");
      const checked = [...document.querySelectorAll(".sugg-check")]
        .filter((c) => c.checked)
        .map((c) => scanResult.suggestions[Number(c.dataset.i)]);
      if (checked.length === 0) return toast("Check at least one suggestion", "error");
      await call("confirm_scan_suggestions", { profileId, gameName, suggestions: checked });
      toast("Profile saved from scan");
      scanResult = null;
      scanPath = null;
      switchView("profiles");
    };
  }
}

// ----------------------------------------------------------- Settings -----

views.settings = async function renderSettings() {
  const version = await call("get_app_version");
  content.innerHTML = `
    <h1>Settings</h1>
    <div class="row">
      <div class="card">
        <h2>Updates</h2>
        <p>Current version: <strong>${escapeHtml(version)}</strong></p>
        <button class="btn" id="check-update">Check for update</button>
        <div id="update-area"></div>
      </div>
      <div class="card">
        <h2>Diagnostics</h2>
        <p>Export a text report (status, data directory, port) to attach when asking for help.
           You'll see exactly what will be saved before anything is written.</p>
        <button class="btn secondary" id="preview-diag">Preview</button>
        <button class="btn secondary" id="export-diag">Export…</button>
        <pre id="diag-preview" class="mono" style="white-space:pre-wrap"></pre>
      </div>
      <div class="card">
        <h2>Backup</h2>
        <p>Save a copy of your profile database.</p>
        <button class="btn secondary" id="backup-btn">Backup profiles…</button>
      </div>
    </div>
  `;
  document.getElementById("check-update").onclick = async () => {
    const info = await call("check_for_update");
    const area = document.getElementById("update-area");
    if (!info) {
      area.innerHTML = `<p class="sub">You're up to date.</p>`;
      return;
    }
    area.innerHTML = `
      <p>Update available: <strong>${escapeHtml(info.version)}</strong> (you have ${escapeHtml(info.current_version)})</p>
      <p>${escapeHtml(info.body ?? "")}</p>
      <button class="btn" id="install-update">Download &amp; install, then restart</button>
    `;
    document.getElementById("install-update").onclick = async () => {
      toast("Downloading update…");
      await call("install_update_and_restart");
    };
  };
  document.getElementById("preview-diag").onclick = async () => {
    document.getElementById("diag-preview").textContent = await call("diagnostics_preview");
  };
  document.getElementById("export-diag").onclick = async () => {
    const destination = await call("pick_diagnostics_destination");
    if (!destination) return;
    await call("export_diagnostics", { destination });
    toast(`Saved to ${destination}`);
  };
  document.getElementById("backup-btn").onclick = async () => {
    const path = await call("backup_profiles");
    if (path) toast(`Backed up to ${path}`);
  };
};

// ------------------------------------------------------- Phone screen ------

views.phone = function renderPhone() {
  content.innerHTML = `
    <h1>Phone screen</h1>
    <p class="sub" id="phone-hint">On the phone, open the mode menu and tap "Show phone on PC", then press Yes on the box that pops up. It opens full screen.</p>
    <img id="phone-picture" alt="Phone screen" hidden style="max-width:100%;max-height:75vh" />`;
};

async function refreshPhone() {
  if (currentView === "phone") {
    try {
      const jpeg = await invoke("get_phone_screen");
      const picture = document.getElementById("phone-picture");
      if (picture) {
        picture.hidden = !jpeg;
        document.getElementById("phone-hint").hidden = !!jpeg;
        if (jpeg) picture.src = `data:image/jpeg;base64,${jpeg}`;
      }
    } catch (_e) {
      // transient; the next tick will try again
    }
  }
  setTimeout(refreshPhone, 200);
}
refreshPhone();

// ------------------------------------------------------------ Polling -----

async function refreshStatus() {
  try {
    lastStatus = await invoke("get_status");
    const dot = document.getElementById("agent-dot");
    const label = document.getElementById("agent-dot-label");
    dot.className = `dot ${lastStatus.running ? "on" : "off"}`;
    label.textContent = lastStatus.running ? "Agent running" : "Agent stopped";
  } catch (_e) {
    // transient; the next tick will try again
  }
}

setInterval(async () => {
  await refreshStatus();
  if (currentView === "home") views.home();
}, 1500);

refreshStatus().then(() => views.home());
