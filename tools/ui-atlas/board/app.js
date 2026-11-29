const PIN_TAGS = [
  "Layout",
  "Liquid Glass",
  "Spacing",
  "Typography",
  "Dark Mode",
  "Copy/VI",
  "Bug",
];

const LS_KEY = "voi.uiAtlas.notes.v1";

const state = {
  atlas: null,
  notes: { updatedAt: null, statuses: {}, pins: [], screenNotes: {}, cardNotes: {} },
  themeMode: "both", // "both" | "light" | "dark"
  activeGroup: "all",
  statusFilter: "all",
  search: "",
  density: "md",
  enabledTargets: new Set(),
  inspector: {
    open: false,
    screenId: null,
    targetId: null,
    theme: "light",
    zoom: "fit",
    draftPin: null, // { x, y, tag }
    activePinId: null,
  },
  compare: {
    open: false,
    screenId: null,
    leftTarget: "web-mobile",
    leftTheme: "light",
    rightTarget: "ios-26",
    rightTheme: "light",
    mode: "side", // "side" | "curtain" | "onion"
    value: 50,
  },
};

const $ = (id) => document.getElementById(id);

function showToast(msg) {
  const el = $("toast");
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(showToast._t);
  showToast._t = setTimeout(() => el.classList.add("hidden"), 2400);
}

async function copyText(text, toastMsg = "Đã copy vào clipboard!") {
  try {
    await navigator.clipboard.writeText(text);
    showToast(toastMsg);
  } catch {
    const ta = document.createElement("textarea");
    ta.value = text;
    document.body.appendChild(ta);
    ta.select();
    document.execCommand("copy");
    ta.remove();
    showToast(toastMsg);
  }
}

async function loadAll() {
  const [atlasRes, notesRes] = await Promise.all([
    fetch("/api/atlas"),
    fetch("/api/notes").catch(() => null),
  ]);
  state.atlas = await atlasRes.json();

  let serverNotes = null;
  if (notesRes && notesRes.ok) {
    serverNotes = await notesRes.json();
  }
  let localNotes = null;
  try {
    localNotes = JSON.parse(localStorage.getItem(LS_KEY) || "null");
  } catch {
    localNotes = null;
  }

  // Prefer whichever has newer updatedAt or any saved content
  const hasContent = (n) =>
    Boolean(
      n &&
        (n.pins?.length ||
          Object.keys(n.statuses || {}).length ||
          Object.keys(n.screenNotes || {}).length ||
          Object.keys(n.cardNotes || {}).length),
    );
  const chosen = hasContent(serverNotes) ? serverNotes : hasContent(localNotes) ? localNotes : null;
  state.notes = {
    updatedAt: chosen?.updatedAt ?? null,
    statuses: chosen?.statuses && typeof chosen.statuses === "object" ? chosen.statuses : {},
    pins: Array.isArray(chosen?.pins) ? chosen.pins : [],
    screenNotes: chosen?.screenNotes && typeof chosen.screenNotes === "object" ? chosen.screenNotes : {},
    cardNotes: chosen?.cardNotes && typeof chosen.cardNotes === "object" ? chosen.cardNotes : {},
  };

  if (state.enabledTargets.size === 0) {
    for (const t of state.atlas.targets) {
      if (t.hasScreenshots || t.id === "ios-18") {
        state.enabledTargets.add(t.id);
      }
    }
    if (state.enabledTargets.size === 0) {
      for (const t of state.atlas.targets) state.enabledTargets.add(t.id);
    }
  }

  // Smart default compare pair
  const capturedIds = state.atlas.targets.filter((t) => t.hasScreenshots).map((t) => t.id);
  if (capturedIds.includes("ios-18") && capturedIds.includes("ios-26")) {
    state.compare.leftTarget = "ios-18";
    state.compare.rightTarget = "ios-26";
  } else if (capturedIds.includes("web-mobile") && capturedIds.includes("ios-26")) {
    state.compare.leftTarget = "web-mobile";
    state.compare.rightTarget = "ios-26";
  } else if (capturedIds.length >= 2) {
    state.compare.leftTarget = capturedIds[0];
    state.compare.rightTarget = capturedIds[1];
  }

  renderAll();
}

async function persistNotes() {
  state.notes.updatedAt = new Date().toISOString();
  try {
    localStorage.setItem(LS_KEY, JSON.stringify(state.notes));
  } catch {
    // ignore quota
  }
  try {
    await fetch("/api/notes", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify(state.notes),
    });
  } catch {
    // static mode fallback
  }
  updateCounters();
}

function getShot(targetId, theme, screenId) {
  return state.atlas?.files?.[targetId]?.[theme]?.[screenId] || null;
}

function getScreenStatus(screenId) {
  return state.notes.statuses[screenId] || "unreviewed";
}

function getScreenPins(screenId, targetId = null, theme = null) {
  return state.notes.pins.filter(
    (p) =>
      p.screenId === screenId &&
      (!targetId || p.targetId === targetId) &&
      (!theme || p.theme === theme),
  );
}

function cardNoteKey(screenId, targetId) {
  return `${screenId}::${targetId}`;
}

function getScreenInlineNotesCount(screenId) {
  let count = 0;
  if ((state.notes.screenNotes[screenId] || "").trim()) count += 1;
  for (const [k, v] of Object.entries(state.notes.cardNotes)) {
    if (k.startsWith(`${screenId}::`) && String(v || "").trim()) count += 1;
  }
  return count;
}

function getUnresolvedCount() {
  const openPins = state.notes.pins.filter((p) => !p.resolved).length;
  const screenTextNotes = Object.values(state.notes.screenNotes).filter((v) => String(v || "").trim()).length;
  const cardTextNotes = Object.values(state.notes.cardNotes).filter((v) => String(v || "").trim()).length;
  const flaggedOnly = Object.entries(state.notes.statuses).filter(
    ([id, st]) =>
      st === "needs-work" &&
      !state.notes.pins.some((p) => p.screenId === id && !p.resolved) &&
      getScreenInlineNotesCount(id) === 0,
  ).length;
  return openPins + screenTextNotes + cardTextNotes + flaggedOnly;
}

function updateCounters() {
  if (!state.atlas) return;
  const totalShots = state.atlas.targets.reduce((acc, t) => acc + t.capturedCount, 0);
  const totalFeedback = getUnresolvedCount();
  const approved = Object.values(state.notes.statuses).filter((s) => s === "approved").length;
  const updated = state.atlas.generatedAt
    ? new Date(state.atlas.generatedAt).toLocaleString("vi-VN")
    : "";
  $("metaSummary").textContent =
    `${state.atlas.screens.length} màn hình · ${totalShots} ảnh chụp · ${totalFeedback} ghi chú cần sửa · ${approved} đã duyệt${updated ? ` · Cập nhật ${updated}` : ""}`;
  $("feedbackCountBadge").textContent = String(totalFeedback);
}

let _saveTimer = null;
function schedulePersistNotes(hintEl = null) {
  clearTimeout(_saveTimer);
  _saveTimer = setTimeout(async () => {
    await persistNotes();
    if (hintEl) {
      hintEl.classList.add("visible");
      clearTimeout(hintEl._t);
      hintEl._t = setTimeout(() => hintEl.classList.remove("visible"), 1500);
    }
  }, 350);
}

function targetDisplayName(target, short = false) {
  if (target.kind === "ios" && target.meta?.version) {
    return `iOS ${target.meta.version}`;
  }
  return short ? target.shortLabel : target.label;
}

function renderPlatformToggles() {
  const wrap = $("platformToggles");
  wrap.innerHTML = "";
  for (const t of state.atlas.targets) {
    const active = state.enabledTargets.has(t.id);
    const btn = document.createElement("button");
    btn.className = `platform-pill ${active ? "active" : ""} ${!t.hasScreenshots ? "missing" : ""}`;
    btn.innerHTML = `<span>${targetDisplayName(t)}</span><span class="cnt">${t.capturedCount}</span>`;
    btn.title = t.hasScreenshots
      ? `${targetDisplayName(t)}: ${t.lightCount} Light, ${t.darkCount} Dark`
      : `${targetDisplayName(t)}: Chưa có ảnh chụp`;
    btn.onclick = () => {
      if (state.enabledTargets.has(t.id) && state.enabledTargets.size > 1) {
        state.enabledTargets.delete(t.id);
      } else {
        state.enabledTargets.add(t.id);
      }
      renderPlatformToggles();
      renderMatrix();
    };
    wrap.appendChild(btn);
  }
}

function renderIos18Banner() {
  const ios18 = state.atlas.targets.find((t) => t.id === "ios-18");
  const banner = $("ios18Banner");
  if (!ios18 || ios18.hasScreenshots || !state.enabledTargets.has("ios-18")) {
    banner.classList.add("hidden");
    return;
  }
  const cmd = "xcrun simctl runtime add ~/Downloads/iOS_18.2_Simulator_Runtime.dmg && pnpm ui:atlas --only ios18";
  banner.classList.remove("hidden");
  banner.innerHTML = `
    <div>
      <strong>Cột iOS 18 đang chờ runtime:</strong> Xcode 27.2 không cho tải tự động iOS 18 qua CLI.
      Tải <code>iOS 18.2 Simulator Runtime.dmg</code> từ
      <a href="https://developer.apple.com/download/all/" target="_blank" rel="noreferrer" style="color:#6ee7b7">developer.apple.com/download/all</a>
      rồi chạy lệnh bên phải — cột iOS 18 sẽ tự lên hình ngay.
    </div>
    <div class="banner-cmd">
      <code>${cmd}</code>
      <button class="btn btn-secondary" id="copyIos18Cmd">Copy lệnh</button>
    </div>
  `;
  $("copyIos18Cmd").onclick = () => copyText(cmd, "Đã copy lệnh thêm iOS 18!");
}

function renderGroupTabs() {
  const nav = $("groupTabs");
  nav.innerHTML = "";
  const allBtn = document.createElement("button");
  allBtn.className = `group-tab ${state.activeGroup === "all" ? "active" : ""}`;
  allBtn.innerHTML = `Tất cả <span class="tab-count">${state.atlas.screens.length}</span>`;
  allBtn.onclick = () => {
    state.activeGroup = "all";
    renderGroupTabs();
    renderMatrix();
  };
  nav.appendChild(allBtn);

  for (const g of state.atlas.groups) {
    const count = state.atlas.screens.filter((s) => s.group === g.id).length;
    const btn = document.createElement("button");
    btn.className = `group-tab ${state.activeGroup === g.id ? "active" : ""}`;
    btn.innerHTML = `${g.label} <span class="tab-count">${count}</span>`;
    btn.onclick = () => {
      state.activeGroup = g.id;
      renderGroupTabs();
      renderMatrix();
    };
    nav.appendChild(btn);
  }
}

function getFilteredScreens() {
  const q = state.search.trim().toLowerCase();
  return state.atlas.screens.filter((s) => {
    if (state.activeGroup !== "all" && s.group !== state.activeGroup) return false;
    const st = getScreenStatus(s.id);
    const hasNotes =
      state.notes.pins.some((p) => p.screenId === s.id && !p.resolved) ||
      getScreenInlineNotesCount(s.id) > 0;
    if (state.statusFilter === "needs-work" && st !== "needs-work" && !hasNotes) return false;
    if (state.statusFilter === "approved" && st !== "approved") return false;
    if (state.statusFilter === "unreviewed" && (st !== "unreviewed" || hasNotes)) return false;
    if (q) {
      const hay = `${s.id} ${s.title} ${s.description} ${s.sourceFiles?.web || ""} ${s.sourceFiles?.ios || ""} ${state.notes.screenNotes[s.id] || ""}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });
}

function renderMatrix() {
  renderIos18Banner();
  const root = $("matrixRoot");
  root.innerHTML = "";

  const screens = getFilteredScreens();
  if (!screens.length) {
    root.innerHTML = `<div class="device-missing" style="max-width:460px;margin:40px auto">Không có màn hình nào khớp bộ lọc hiện tại.</div>`;
    return;
  }

  const activeTargets = state.atlas.targets.filter((t) => state.enabledTargets.has(t.id));
  const themesToShow = state.themeMode === "both" ? ["light", "dark"] : [state.themeMode];

  for (const group of state.atlas.groups) {
    const items = screens.filter((s) => s.group === group.id);
    if (!items.length) continue;

    const section = document.createElement("section");
    section.className = "group-section";
    section.innerHTML = `
      <div class="group-header">
        <h2>${group.label}</h2>
        <span>${items.length} màn hình</span>
      </div>
    `;

    for (const screen of items) {
      section.appendChild(buildScreenRow(screen, activeTargets, themesToShow));
    }
    root.appendChild(section);
  }
}

function buildScreenRow(screen, activeTargets, themesToShow) {
  const status = getScreenStatus(screen.id);
  const openPins = state.notes.pins.filter((p) => p.screenId === screen.id && !p.resolved);
  const inlineNotesCount = getScreenInlineNotesCount(screen.id);
  const totalNoteCount = openPins.length + inlineNotesCount;

  const card = document.createElement("article");
  card.className = `screen-row status-${status}`;
  card.dataset.screenId = screen.id;

  const filesHtml = [
    screen.sourceFiles?.web ? `<span class="file-chip">Web: ${screen.sourceFiles.web}</span>` : "",
    screen.sourceFiles?.ios ? `<span class="file-chip">iOS: ${screen.sourceFiles.ios}</span>` : "",
  ].join("");

  const head = document.createElement("div");
  head.className = "screen-row-head";
  head.innerHTML = `
    <div class="screen-meta">
      <h3>${screen.title} <span class="screen-id-tag">${screen.id}</span></h3>
      <p class="screen-desc">${screen.description}</p>
      <div class="file-chips">${filesHtml}</div>
    </div>
    <div class="row-actions">
      <span class="note-badge ${totalNoteCount ? "" : "hidden"}">📝 ${totalNoteCount} ghi chú</span>
      <button class="btn btn-secondary compare-row-btn" title="So sánh màn hình này">⇄ So sánh</button>
      <div class="status-pills">
        <button data-status="unreviewed" class="${status === "unreviewed" ? "active" : ""}">Chưa xem</button>
        <button data-status="needs-work" class="${status === "needs-work" ? "active" : ""}">Cần sửa</button>
        <button data-status="approved" class="${status === "approved" ? "active" : ""}">OK</button>
      </div>
    </div>
  `;

  const rowBadge = head.querySelector(".note-badge");
  const refreshRowBadge = () => {
    const cnt =
      state.notes.pins.filter((p) => p.screenId === screen.id && !p.resolved).length +
      getScreenInlineNotesCount(screen.id);
    rowBadge.textContent = `📝 ${cnt} ghi chú`;
    rowBadge.classList.toggle("hidden", cnt === 0);
  };

  head.querySelector(".compare-row-btn").onclick = () => openCompare(screen.id);
  head.querySelectorAll(".status-pills button").forEach((btn) => {
    btn.onclick = () => {
      state.notes.statuses[screen.id] = btn.dataset.status;
      persistNotes();
      renderMatrix();
    };
  });

  const track = document.createElement("div");
  track.className = "frames-track";

  for (const target of activeTargets) {
    const applicable = target.kind === "web" ? screen.web : screen.ios;
    const col = document.createElement("div");
    col.className = `frame-col frame-${target.frame}`;

    const deviceStr = target.meta?.deviceModel ? ` · ${target.meta.deviceModel}` : "";
    const colHead = document.createElement("div");
    colHead.className = "frame-label";
    colHead.innerHTML = `<span><strong>${targetDisplayName(target, true)}</strong>${deviceStr}</span>`;
    col.appendChild(colHead);

    if (!applicable) {
      const na = document.createElement("div");
      na.className = "device-missing na";
      na.innerHTML = `<span>Chỉ có trên ${target.kind === "web" ? "iOS" : "Web"}</span>`;
      col.appendChild(na);
    } else {
      const stack = document.createElement("div");
      stack.className = "theme-shots-stack";

      for (const theme of themesToShow) {
        const block = document.createElement("div");
        block.className = "shot-block";
        const shot = getShot(target.id, theme, screen.id);

        const themeBadge = document.createElement("div");
        themeBadge.className = "frame-label";
        themeBadge.innerHTML = `<span class="theme-tag">${theme === "dark" ? "🌙 Tối" : "☀️ Sáng"}</span>`;
        block.appendChild(themeBadge);

        if (!shot) {
          const miss = document.createElement("div");
          miss.className = "device-missing";
          miss.innerHTML =
            target.id === "ios-18"
              ? `<strong>Chưa có runtime iOS 18</strong><span>Import iOS 18.2 DMG rồi chạy <code>pnpm ui:atlas --only ios18</code></span>`
              : `<strong>Chưa chụp ảnh</strong><span>Chạy lại <code>pnpm ui:atlas</code></span>`;
          block.appendChild(miss);
        } else {
          const shell = document.createElement("div");
          shell.className = `device-shell frame-${target.frame}`;
          const pins = getScreenPins(screen.id, target.id, theme);

          shell.innerHTML = `
            ${target.frame === "desktop" ? `<div class="browser-chrome"><i></i><i></i><i></i></div>` : ""}
            <div class="shot-wrap">
              <img src="${shot.url}" alt="${screen.title} — ${target.label} (${theme})" loading="lazy" />
              <div class="pins-layer"></div>
            </div>
          `;
          const layer = shell.querySelector(".pins-layer");
          pins.forEach((pin, idx) => {
            const dot = document.createElement("span");
            dot.className = `pin-dot small ${pin.resolved ? "resolved" : ""}`;
            dot.style.left = `${pin.x}%`;
            dot.style.top = `${pin.y}%`;
            dot.textContent = String(idx + 1);
            dot.title = `[${pin.tag}] ${pin.text}`;
            layer.appendChild(dot);
          });

          shell.onclick = () => openInspector(screen.id, target.id, theme);
          block.appendChild(shell);
        }
        stack.appendChild(block);
      }

      col.appendChild(stack);

      // Direct inline note box under each platform column
      const cKey = cardNoteKey(screen.id, target.id);
      const cNote = document.createElement("textarea");
      cNote.className = `card-note-box ${(state.notes.cardNotes[cKey] || "").trim() ? "has-note" : ""}`;
      cNote.rows = 2;
      cNote.placeholder = `Ghi chú cho ${targetDisplayName(target, true)}...`;
      cNote.value = state.notes.cardNotes[cKey] || "";
      cNote.addEventListener("input", () => {
        const val = cNote.value;
        if (val.trim()) {
          state.notes.cardNotes[cKey] = val;
          if (getScreenStatus(screen.id) === "unreviewed") {
            state.notes.statuses[screen.id] = "needs-work";
            card.className = "screen-row status-needs-work";
            head.querySelectorAll(".status-pills button").forEach((b) =>
              b.classList.toggle("active", b.dataset.status === "needs-work"),
            );
          }
        } else {
          delete state.notes.cardNotes[cKey];
        }
        cNote.classList.toggle("has-note", Boolean(val.trim()));
        refreshRowBadge();
        updateCounters();
        schedulePersistNotes();
      });
      cNote.addEventListener("blur", () => {
        clearTimeout(_saveTimer);
        persistNotes();
      });
      col.appendChild(cNote);
    }

    track.appendChild(col);
  }

  // Full-width general note bar right underneath each screen row
  const noteBar = document.createElement("div");
  noteBar.className = "screen-note-bar";
  const noteLabel = document.createElement("span");
  noteLabel.className = "screen-note-label";
  noteLabel.textContent = "📝 Note chung:";

  const screenInput = document.createElement("textarea");
  screenInput.className = `screen-note-input ${(state.notes.screenNotes[screen.id] || "").trim() ? "has-note" : ""}`;
  screenInput.rows = 1;
  screenInput.placeholder = `Ghi chú chung cho màn hình "${screen.title}" (tự động lưu)...`;
  screenInput.value = state.notes.screenNotes[screen.id] || "";

  const saveHint = document.createElement("span");
  saveHint.className = "save-hint";
  saveHint.textContent = "✓ Đã lưu";

  screenInput.addEventListener("input", () => {
    const val = screenInput.value;
    if (val.trim()) {
      state.notes.screenNotes[screen.id] = val;
      if (getScreenStatus(screen.id) === "unreviewed") {
        state.notes.statuses[screen.id] = "needs-work";
        card.className = "screen-row status-needs-work";
        head.querySelectorAll(".status-pills button").forEach((b) =>
          b.classList.toggle("active", b.dataset.status === "needs-work"),
        );
      }
    } else {
      delete state.notes.screenNotes[screen.id];
    }
    screenInput.classList.toggle("has-note", Boolean(val.trim()));
    refreshRowBadge();
    updateCounters();
    schedulePersistNotes(saveHint);
  });
  screenInput.addEventListener("blur", () => {
    clearTimeout(_saveTimer);
    persistNotes();
  });

  noteBar.appendChild(noteLabel);
  noteBar.appendChild(screenInput);
  noteBar.appendChild(saveHint);

  card.appendChild(head);
  card.appendChild(track);
  card.appendChild(noteBar);
  return card;
}

/* ==================== INSPECTOR & PINNING ==================== */

function openInspector(screenId, targetId, theme) {
  state.inspector.open = true;
  state.inspector.screenId = screenId;
  state.inspector.targetId = targetId;
  state.inspector.theme = theme;
  state.inspector.draftPin = null;
  state.inspector.activePinId = null;
  $("inspectorModal").classList.remove("hidden");
  renderInspector();
}

function closeInspector() {
  state.inspector.open = false;
  state.inspector.draftPin = null;
  $("inspectorModal").classList.add("hidden");
  renderMatrix();
}

function renderInspector() {
  const { screenId, targetId, theme, zoom, draftPin, activePinId } = state.inspector;
  const screen = state.atlas.screens.find((s) => s.id === screenId);
  if (!screen) return;

  $("inspectorTitle").textContent = screen.title;
  $("inspectorSubtitle").textContent = `${screen.id} · ${screen.description}`;

  // Target tabs
  const tabsWrap = $("inspectorTargetTabs");
  tabsWrap.innerHTML = "";
  for (const t of state.atlas.targets) {
    const applicable = t.kind === "web" ? screen.web : screen.ios;
    if (!applicable) continue;
    const btn = document.createElement("button");
    btn.className = t.id === targetId ? "active" : "";
    btn.textContent = targetDisplayName(t, true);
    btn.onclick = () => {
      state.inspector.targetId = t.id;
      state.inspector.draftPin = null;
      renderInspector();
    };
    tabsWrap.appendChild(btn);
  }

  // Theme tabs
  $("inspectorThemeTabs").querySelectorAll("button").forEach((b) => {
    b.classList.toggle("active", b.dataset.theme === theme);
  });

  // Zoom tabs
  $("inspectorZoomTabs").querySelectorAll("button").forEach((b) => {
    b.classList.toggle("active", b.dataset.zoom === zoom);
  });

  // Status & files
  const st = getScreenStatus(screenId);
  $("inspectorStatusPills").querySelectorAll("button").forEach((b) => {
    b.classList.toggle("active", b.dataset.status === st);
  });
  $("inspectorFiles").innerHTML = [
    screen.sourceFiles?.web ? `<span class="file-chip">Web: ${screen.sourceFiles.web}</span>` : "",
    screen.sourceFiles?.ios ? `<span class="file-chip">iOS: ${screen.sourceFiles.ios}</span>` : "",
  ].join("");

  // Image + Pins
  const shot = getShot(targetId, theme, screenId);
  const imgContainer = $("inspectorImageContainer");
  const missingEl = $("inspectorMissing");
  imgContainer.className = `inspector-image-container zoom-${zoom}`;

  if (!shot) {
    imgContainer.classList.add("hidden");
    missingEl.classList.remove("hidden");
    missingEl.innerHTML =
      targetId === "ios-18"
        ? `<h3>Chưa có ảnh iOS 18</h3><p>Import iOS 18.6 Simulator Runtime (.dmg) bằng <code>xcrun simctl runtime add ...</code> rồi chạy <code>pnpm ui:atlas --only ios18</code>.</p>`
        : `<h3>Chưa có ảnh chụp cho mục này</h3><p>Chạy lại <code>pnpm ui:atlas</code> để cập nhật.</p>`;
  } else {
    imgContainer.classList.remove("hidden");
    missingEl.classList.add("hidden");
    const img = $("inspectorImg");
    img.src = shot.url;
    img.alt = `${screen.title} — ${targetId} (${theme})`;

    const layer = $("inspectorPinsLayer");
    layer.innerHTML = "";
    const pinsHere = getScreenPins(screenId, targetId, theme);
    pinsHere.forEach((pin, idx) => {
      const dot = document.createElement("button");
      dot.type = "button";
      dot.className = `pin-dot ${pin.resolved ? "resolved" : ""} ${pin.id === activePinId ? "active" : ""}`;
      dot.style.left = `${pin.x}%`;
      dot.style.top = `${pin.y}%`;
      dot.textContent = String(idx + 1);
      dot.title = `[${pin.tag}] ${pin.text}`;
      dot.onclick = (e) => {
        e.stopPropagation();
        state.inspector.activePinId = pin.id;
        renderInspector();
      };
      layer.appendChild(dot);
    });

    if (draftPin) {
      const dot = document.createElement("span");
      dot.className = "pin-dot draft";
      dot.style.left = `${draftPin.x}%`;
      dot.style.top = `${draftPin.y}%`;
      dot.textContent = "+";
      layer.appendChild(dot);
    }
  }

  // Composer
  const composer = $("pinComposer");
  if (draftPin) {
    composer.classList.remove("hidden");
    $("composerTitle").textContent = `Pin mới tại (${draftPin.x}%, ${draftPin.y}%)`;
    const tagWrap = $("tagPicker");
    tagWrap.innerHTML = "";
    for (const tag of PIN_TAGS) {
      const b = document.createElement("button");
      b.type = "button";
      b.className = `tag-btn ${draftPin.tag === tag ? "active" : ""}`;
      b.textContent = tag;
      b.onclick = () => {
        state.inspector.draftPin.tag = tag;
        renderInspector();
      };
      tagWrap.appendChild(b);
    }
    setTimeout(() => $("pinTextInput").focus(), 20);
  } else {
    composer.classList.add("hidden");
  }

  // Pins list (all pins for this screen, current target/theme highlighted first)
  const allPins = getScreenPins(screenId);
  $("screenPinsCount").textContent = String(allPins.length);
  const list = $("inspectorPinsList");
  list.innerHTML = "";
  if (!allPins.length) {
    list.innerHTML = `<p class="muted-small">Chưa có ghi chú nào. Click trực tiếp lên ảnh bên trái để thêm pin.</p>`;
  } else {
    const sorted = [...allPins].sort((a, b) => {
      const aHere = a.targetId === targetId && a.theme === theme ? 0 : 1;
      const bHere = b.targetId === targetId && b.theme === theme ? 0 : 1;
      return aHere - bHere || a.createdAt.localeCompare(b.createdAt);
    });
    const currentList = getScreenPins(screenId, targetId, theme);
    for (const pin of sorted) {
      const isHere = pin.targetId === targetId && pin.theme === theme;
      const num = isHere ? currentList.findIndex((p) => p.id === pin.id) + 1 : "•";
      const targetObj = state.atlas.targets.find((t) => t.id === pin.targetId);
      const card = document.createElement("div");
      card.className = `pin-card ${pin.resolved ? "resolved" : ""}`;
      if (pin.id === activePinId) card.style.borderColor = "var(--accent)";
      card.innerHTML = `
        <div class="pin-card-head">
          <div class="pin-card-meta">
            <span class="pin-num">${num}</span>
            <span class="pin-tag">${pin.tag}</span>
            <button type="button" class="pin-target-link" title="Nhảy đến ảnh này">
              ${targetObj?.shortLabel || pin.targetId} · ${pin.theme === "dark" ? "Tối" : "Sáng"} (${pin.x}%, ${pin.y}%)
            </button>
          </div>
          <div class="controls-inline" style="gap:4px">
            <button type="button" class="btn-text toggle-res">${pin.resolved ? "Mở lại" : "✓ Xong"}</button>
            <button type="button" class="btn-text del-pin" style="color:var(--danger)">Xoá</button>
          </div>
        </div>
        <p class="pin-body"></p>
      `;
      card.querySelector(".pin-body").textContent = pin.text;
      card.querySelector(".pin-target-link").onclick = () => {
        state.inspector.targetId = pin.targetId;
        state.inspector.theme = pin.theme;
        state.inspector.activePinId = pin.id;
        renderInspector();
      };
      card.querySelector(".toggle-res").onclick = () => {
        pin.resolved = !pin.resolved;
        persistNotes();
        renderInspector();
      };
      card.querySelector(".del-pin").onclick = () => {
        state.notes.pins = state.notes.pins.filter((p) => p.id !== pin.id);
        persistNotes();
        renderInspector();
      };
      list.appendChild(card);
    }
  }
}

function saveDraftPin() {
  const draft = state.inspector.draftPin;
  const text = $("pinTextInput").value.trim();
  if (!draft || !text) return;
  const pin = {
    id: `pin-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
    screenId: state.inspector.screenId,
    targetId: state.inspector.targetId,
    theme: state.inspector.theme,
    x: draft.x,
    y: draft.y,
    tag: draft.tag,
    text,
    resolved: false,
    createdAt: new Date().toISOString(),
  };
  state.notes.pins.push(pin);
  if (getScreenStatus(pin.screenId) === "unreviewed") {
    state.notes.statuses[pin.screenId] = "needs-work";
  }
  $("pinTextInput").value = "";
  state.inspector.draftPin = null;
  state.inspector.activePinId = pin.id;
  persistNotes();
  renderInspector();
  showToast("Đã lưu ghi chú!");
}

function stepInspectorScreen(delta) {
  const list = getFilteredScreens();
  const idx = list.findIndex((s) => s.id === state.inspector.screenId);
  if (idx === -1) return;
  const next = list[(idx + delta + list.length) % list.length];
  if (!next) return;
  state.inspector.screenId = next.id;
  state.inspector.draftPin = null;
  // Ensure target applies to next screen
  const curTarget = state.atlas.targets.find((t) => t.id === state.inspector.targetId);
  if (curTarget && !(curTarget.kind === "web" ? next.web : next.ios)) {
    const fallback = state.atlas.targets.find(
      (t) => (t.kind === "web" ? next.web : next.ios) && t.hasScreenshots,
    );
    if (fallback) state.inspector.targetId = fallback.id;
  }
  renderInspector();
}

/* ==================== COMPARE MODAL ==================== */

function openCompare(screenId = null) {
  state.compare.open = true;
  state.compare.screenId = screenId || state.inspector.screenId || state.atlas.screens[0]?.id;
  $("compareModal").classList.remove("hidden");
  renderCompareControls();
  renderCompareStage();
}

function renderCompareControls() {
  const screenSel = $("compareScreenSelect");
  screenSel.innerHTML = state.atlas.screens
    .map((s) => `<option value="${s.id}" ${s.id === state.compare.screenId ? "selected" : ""}>${s.title} (${s.id})</option>`)
    .join("");

  const optsHtml = (selected) =>
    state.atlas.targets
      .map((t) => `<option value="${t.id}" ${t.id === selected ? "selected" : ""}>${targetDisplayName(t)}</option>`)
      .join("");

  $("compareLeftTarget").innerHTML = optsHtml(state.compare.leftTarget);
  $("compareRightTarget").innerHTML = optsHtml(state.compare.rightTarget);
  $("compareLeftTheme").value = state.compare.leftTheme;
  $("compareRightTheme").value = state.compare.rightTheme;

  $("compareModeTabs").querySelectorAll("button").forEach((b) => {
    b.classList.toggle("active", b.dataset.mode === state.compare.mode);
  });

  const sliderCtrl = $("compareSliderControl");
  if (state.compare.mode === "side") {
    sliderCtrl.classList.add("hidden");
  } else {
    sliderCtrl.classList.remove("hidden");
    $("compareRange").value = String(state.compare.value);
    $("compareRangeLabel").textContent =
      state.compare.mode === "curtain" ? `Màn che: ${state.compare.value}%` : `Độ mờ B: ${state.compare.value}%`;
  }
}

function renderCompareStage() {
  const { screenId, leftTarget, leftTheme, rightTarget, rightTheme, mode, value } = state.compare;
  const shotA = getShot(leftTarget, leftTheme, screenId);
  const shotB = getShot(rightTarget, rightTheme, screenId);
  const tA = state.atlas.targets.find((t) => t.id === leftTarget);
  const tB = state.atlas.targets.find((t) => t.id === rightTarget);
  const labelA = `${tA?.label || leftTarget} · ${leftTheme === "dark" ? "Tối" : "Sáng"}`;
  const labelB = `${tB?.label || rightTarget} · ${rightTheme === "dark" ? "Tối" : "Sáng"}`;

  const stage = $("compareStage");
  if (mode === "side") {
    stage.innerHTML = `
      <div class="compare-side-grid">
        <div class="compare-pane">
          <div class="picker-group"><span class="badge-a">A</span><strong>${labelA}</strong></div>
          ${shotA ? `<img src="${shotA.url}" alt="${labelA}" />` : `<div class="device-missing">Không có ảnh A</div>`}
        </div>
        <div class="compare-pane">
          <div class="picker-group"><span class="badge-b">B</span><strong>${labelB}</strong></div>
          ${shotB ? `<img src="${shotB.url}" alt="${labelB}" />` : `<div class="device-missing">Không có ảnh B</div>`}
        </div>
      </div>
    `;
    return;
  }

  if (!shotA || !shotB) {
    stage.innerHTML = `<div class="missing-large">Cần có cả ảnh A và ảnh B để dùng chế độ ${mode === "curtain" ? "Kéo màn" : "Chồng lớp"}.</div>`;
    return;
  }

  if (mode === "curtain") {
    stage.innerHTML = `
      <div class="compare-overlay-box">
        <img class="base-img" src="${shotA.url}" alt="${labelA}" />
        <img class="top-img" src="${shotB.url}" alt="${labelB}" style="clip-path: inset(0 0 0 ${value}%);" />
        <div class="curtain-line" style="left: ${value}%;"></div>
      </div>
    `;
  } else {
    stage.innerHTML = `
      <div class="compare-overlay-box">
        <img class="base-img" src="${shotA.url}" alt="${labelA}" />
        <img class="top-img" src="${shotB.url}" alt="${labelB}" style="opacity: ${value / 100};" />
      </div>
    `;
  }
}

/* ==================== EXPORT FEEDBACK PROMPT ==================== */

function buildFeedbackPrompt(includeResolved = false) {
  const pins = state.notes.pins.filter((p) => includeResolved || !p.resolved);
  const flaggedScreens = state.atlas.screens.filter(
    (s) =>
      getScreenStatus(s.id) === "needs-work" ||
      pins.some((p) => p.screenId === s.id) ||
      getScreenInlineNotesCount(s.id) > 0,
  );

  if (!flaggedScreens.length) {
    return "Chưa có ghi chú/pin nào cần sửa.\n\nHãy gõ note trực tiếp bên dưới từng màn hình (hoặc click vào ảnh để chấm pin) rồi quay lại đây copy prompt gửi cho Antigravity!";
  }

  const lines = [
    "Mình vừa review UI trên Voi UI Atlas và cần bạn chỉnh các điểm sau:",
    "",
  ];

  for (const screen of flaggedScreens) {
    const screenPins = pins.filter((p) => p.screenId === screen.id);
    const generalNote = (state.notes.screenNotes[screen.id] || "").trim();
    const targetNotes = state.atlas.targets
      .map((t) => ({
        target: t,
        text: (state.notes.cardNotes[cardNoteKey(screen.id, t.id)] || "").trim(),
      }))
      .filter((x) => x.text);

    lines.push(`### ${screen.title} (\`${screen.id}\`)`);
    const files = [screen.sourceFiles?.web, screen.sourceFiles?.ios].filter(Boolean);
    if (files.length) {
      lines.push(`- File nguồn: ${files.map((f) => `\`${f}\``).join(", ")}`);
    }
    if (generalNote) {
      lines.push(`- **Ghi chú chung:** ${generalNote}`);
    }
    for (const item of targetNotes) {
      lines.push(`- **${targetDisplayName(item.target)}:** ${item.text}`);
    }
    screenPins.forEach((p, idx) => {
      const tObj = state.atlas.targets.find((t) => t.id === p.targetId);
      const where = `${tObj ? targetDisplayName(tObj) : p.targetId} / ${p.theme === "dark" ? "Dark" : "Light"} @ (${p.x}%, ${p.y}%)`;
      const statusMark = p.resolved ? "[ĐÃ XONG] " : "";
      lines.push(`${idx + 1}. ${statusMark}**[${p.tag}]** (${where}): ${p.text}`);
    });
    if (!generalNote && !targetNotes.length && !screenPins.length) {
      lines.push(`- Trạng thái: Đánh dấu cần sửa (chưa có ghi chú cụ thể).`);
    }
    lines.push("");
  }

  lines.push("Sau khi sửa xong, hãy chạy lại `pnpm ui:atlas` để mình kiểm tra lại trên Review Board nhé.");
  return lines.join("\n");
}

function openExportModal() {
  $("exportModal").classList.remove("hidden");
  $("exportTextarea").value = buildFeedbackPrompt($("includeResolvedCheck").checked);
}

/* ==================== WIRE EVENTS ==================== */

function wireEvents() {
  $("themeSwitch").querySelectorAll("button").forEach((btn) => {
    btn.onclick = () => {
      state.themeMode = btn.dataset.themeMode;
      $("themeSwitch").querySelectorAll("button").forEach((b) => b.classList.toggle("active", b === btn));
      renderMatrix();
    };
  });

  $("densitySwitch").querySelectorAll("button").forEach((btn) => {
    btn.onclick = () => {
      state.density = btn.dataset.density;
      document.body.className = `density-${state.density}`;
      $("densitySwitch").querySelectorAll("button").forEach((b) => b.classList.toggle("active", b === btn));
    };
  });

  $("searchInput").oninput = (e) => {
    state.search = e.target.value;
    renderMatrix();
  };
  $("statusFilter").onchange = (e) => {
    state.statusFilter = e.target.value;
    renderMatrix();
  };

  $("refreshBtn").onclick = () => loadAll().then(() => showToast("Đã tải lại bộ ảnh mới nhất!"));
  $("openCompareBtn").onclick = () => openCompare();
  $("openExportBtn").onclick = () => openExportModal();

  // Inspector controls
  $("closeInspectorBtn").onclick = closeInspector;
  $("prevScreenBtn").onclick = () => stepInspectorScreen(-1);
  $("nextScreenBtn").onclick = () => stepInspectorScreen(1);
  $("inspectorCompareBtn").onclick = () => {
    const sid = state.inspector.screenId;
    closeInspector();
    openCompare(sid);
  };
  $("inspectorThemeTabs").querySelectorAll("button").forEach((b) => {
    b.onclick = () => {
      state.inspector.theme = b.dataset.theme;
      state.inspector.draftPin = null;
      renderInspector();
    };
  });
  $("inspectorZoomTabs").querySelectorAll("button").forEach((b) => {
    b.onclick = () => {
      state.inspector.zoom = b.dataset.zoom;
      renderInspector();
    };
  });
  $("inspectorStatusPills").querySelectorAll("button").forEach((b) => {
    b.onclick = () => {
      state.notes.statuses[state.inspector.screenId] = b.dataset.status;
      persistNotes();
      renderInspector();
    };
  });

  // Click on image to drop a pin
  $("inspectorImageContainer").onclick = (e) => {
    const img = $("inspectorImg");
    const rect = img.getBoundingClientRect();
    if (!rect.width || !rect.height) return;
    const x = Math.max(0, Math.min(100, Math.round(((e.clientX - rect.left) / rect.width) * 1000) / 10));
    const y = Math.max(0, Math.min(100, Math.round(((e.clientY - rect.top) / rect.height) * 1000) / 10));
    state.inspector.draftPin = {
      x,
      y,
      tag: state.inspector.draftPin?.tag || PIN_TAGS[0],
    };
    renderInspector();
  };
  $("cancelPinBtn").onclick = () => {
    state.inspector.draftPin = null;
    renderInspector();
  };
  $("savePinBtn").onclick = saveDraftPin;
  $("pinTextInput").onkeydown = (e) => {
    if ((e.metaKey || e.ctrlKey) && e.key === "Enter") {
      e.preventDefault();
      saveDraftPin();
    }
  };

  // Compare controls
  $("closeCompareBtn").onclick = () => {
    state.compare.open = false;
    $("compareModal").classList.add("hidden");
  };
  $("compareScreenSelect").onchange = (e) => {
    state.compare.screenId = e.target.value;
    renderCompareStage();
  };
  $("compareLeftTarget").onchange = (e) => {
    state.compare.leftTarget = e.target.value;
    renderCompareStage();
  };
  $("compareRightTarget").onchange = (e) => {
    state.compare.rightTarget = e.target.value;
    renderCompareStage();
  };
  $("compareLeftTheme").onchange = (e) => {
    state.compare.leftTheme = e.target.value;
    renderCompareStage();
  };
  $("compareRightTheme").onchange = (e) => {
    state.compare.rightTheme = e.target.value;
    renderCompareStage();
  };
  $("swapCompareBtn").onclick = () => {
    [state.compare.leftTarget, state.compare.rightTarget] = [state.compare.rightTarget, state.compare.leftTarget];
    [state.compare.leftTheme, state.compare.rightTheme] = [state.compare.rightTheme, state.compare.leftTheme];
    renderCompareControls();
    renderCompareStage();
  };
  $("compareModeTabs").querySelectorAll("button").forEach((b) => {
    b.onclick = () => {
      state.compare.mode = b.dataset.mode;
      renderCompareControls();
      renderCompareStage();
    };
  });
  $("compareRange").oninput = (e) => {
    state.compare.value = Number(e.target.value);
    $("compareRangeLabel").textContent =
      state.compare.mode === "curtain" ? `Màn che: ${state.compare.value}%` : `Độ mờ B: ${state.compare.value}%`;
    renderCompareStage();
  };

  // Export modal
  $("closeExportBtn").onclick = () => $("exportModal").classList.add("hidden");
  $("includeResolvedCheck").onchange = () => {
    $("exportTextarea").value = buildFeedbackPrompt($("includeResolvedCheck").checked);
  };
  $("copyFeedbackBtn").onclick = () =>
    copyText($("exportTextarea").value, "Đã copy Feedback Prompt — dán thẳng vào chat!");
  $("downloadNotesBtn").onclick = () => {
    const blob = new Blob([JSON.stringify(state.notes, null, 2)], { type: "application/json" });
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = "voi-ui-atlas-notes.json";
    a.click();
  };

  // Keyboard shortcuts
  window.addEventListener("keydown", (e) => {
    if (e.target && ["INPUT", "TEXTAREA", "SELECT"].includes(e.target.tagName)) return;
    if (e.key === "Escape") {
      if (state.inspector.open) closeInspector();
      if (state.compare.open) $("compareModal").classList.add("hidden");
      $("exportModal").classList.add("hidden");
    } else if (state.inspector.open) {
      if (e.key === "ArrowLeft") stepInspectorScreen(-1);
      else if (e.key === "ArrowRight") stepInspectorScreen(1);
      else if (e.key.toLowerCase() === "l") {
        state.inspector.theme = "light";
        renderInspector();
      } else if (e.key.toLowerCase() === "d") {
        state.inspector.theme = "dark";
        renderInspector();
      }
    }
  });
}

function renderAll() {
  document.body.className = `density-${state.density}`;
  updateCounters();
  renderPlatformToggles();
  renderGroupTabs();
  renderMatrix();
}

wireEvents();
loadAll();
