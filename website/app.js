(() => {
  const RELEASE_API = "https://api.github.com/repos/asarcode/asartube/releases/latest";
  const $ = (id) => document.getElementById(id);

  function showToast(msg) {
    const t = $("toast");
    if (!t) return;
    t.textContent = msg;
    t.classList.add("show");
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => t.classList.remove("show"), 2000);
  }

  function formatBytes(b) {
    return Number.isFinite(b) && b > 0 ? `${(b / 1048576).toFixed(1)} MB` : "";
  }

  function formatDate(iso) {
    if (!iso) return "";
    const d = new Date(iso);
    return Number.isNaN(d.getTime()) ? "" : d.toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" });
  }

  function extractVersion(name, relName, tag) {
    const m = name && name.match(/AsarTube_([^_]+)_arm64-v8a\.apk/i);
    if (m) return m[1];
    const t = relName && relName.match(/(\d+\.\d+\.\d+)/);
    if (t) return t[1];
    return tag && tag !== "latest" ? tag.replace(/^v/, "") : "latest";
  }

  async function loadLatestRelease() {
    try {
      const res = await fetch(RELEASE_API, { headers: { Accept: "application/vnd.github+json" } });
      if (!res.ok) return;
      const release = await res.json();
      const assets = Array.isArray(release.assets) ? release.assets : [];
      const apk = assets.find((a) => /arm64-v8a\.apk$/i.test(a.name)) || assets.find((a) => /\.apk$/i.test(a.name));
      const v7a = assets.find((a) => /armeabi-v7a\.apk$/i.test(a.name));
      if (!apk) return;
      const version = extractVersion(apk.name, release.name, release.tag_name);
      const sha = typeof apk.digest === "string" && apk.digest.startsWith("sha256:") ? apk.digest.slice(7) : "";
      [$("nav-download-btn"), $("hero-download-btn"), $("card-download-btn"), $("footer-download-btn")].forEach((el) => {
        if (el) el.href = apk.browser_download_url;
      });
      if (v7a && $("card-download-v7a-btn")) $("card-download-v7a-btn").href = v7a.browser_download_url;
      if (release.html_url && $("release-notes-link")) $("release-notes-link").href = release.html_url;
      if ($("meta-version")) $("meta-version").textContent = `v${version} Latest`;
      if ($("stat-version")) $("stat-version").textContent = version;
      if ($("spec-version")) $("spec-version").textContent = version;
      if ($("spec-file")) $("spec-file").textContent = apk.name;
      if ($("spec-size")) $("spec-size").textContent = formatBytes(apk.size);
      if ($("spec-date")) $("spec-date").textContent = formatDate(apk.updated_at || release.published_at);
      if ($("hero-download-label")) $("hero-download-label").textContent = `Download v${version}`;
      if ($("card-download-label")) $("card-download-label").textContent = `Download ${version} (arm64)`;
      if (v7a && $("card-download-v7a-label")) $("card-download-v7a-label").textContent = `Download v7a ${version}`;
      if (sha && $("spec-sha256")) $("spec-sha256").textContent = sha;
    } catch {}
  }

  // Phone preview switcher & 3D tilt
  function initPhone() {
    const modeButtons = document.querySelectorAll(".mode-btn");
    const navVideo = $("phone-nav-video");
    const navMusic = $("phone-nav-music");
    const img = $("phone-shot-img");
    const frame = $("phone-frame");
    if (!img) return;
    modeButtons.forEach((btn) => {
      btn.addEventListener("click", () => {
        const mode = btn.dataset.mode;
        modeButtons.forEach((b) => {
          const on = b === btn;
          b.classList.toggle("active", on);
          b.setAttribute("aria-selected", on ? "true" : "false");
        });
        if (navVideo) navVideo.hidden = mode !== "video";
        if (navMusic) navMusic.hidden = mode !== "music";
        const first = (mode === "video" ? navVideo : navMusic)?.querySelector(".pnav-btn");
        if (first) first.click();
      });
    });
    document.querySelectorAll(".phone-dock .pnav-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        btn.closest(".phone-dock")?.querySelectorAll(".pnav-btn").forEach((b) => b.classList.remove("is-active"));
        btn.classList.add("is-active");
        if (btn.dataset.shot && img.getAttribute("src") !== btn.dataset.shot) {
          img.style.opacity = "0.25";
          setTimeout(() => { img.src = btn.dataset.shot; img.style.opacity = "1"; }, 110);
        }
      });
    });
    if (frame) {
      window.addEventListener("pointermove", (e) => {
        if (window.innerWidth < 720) return;
        const r = frame.getBoundingClientRect();
        const dx = Math.max(-1, Math.min(1, (e.clientX - (r.left + r.width / 2)) / 360));
        const dy = Math.max(-1, Math.min(1, (e.clientY - (r.top + r.height / 2)) / 360));
        frame.style.transform = `perspective(1100px) rotateY(${dx * 8}deg) rotateX(${-dy * 6}deg)`;
      });
    }
  }

  // Copy SHA-256
  $("copy-hash-btn")?.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText($("spec-sha256")?.textContent || "");
      showToast("SHA-256 copied!");
    } catch { showToast("Couldn't copy"); }
  });

  // Web Audio subtle click synth
  let audioCtx = null;
  let soundOn = false;
  function tick(freq = 540) {
    if (!soundOn) return;
    try {
      if (!audioCtx) audioCtx = new (window.AudioContext || window.webkitAudioContext)();
      const o = audioCtx.createOscillator();
      const g = audioCtx.createGain();
      o.type = "triangle";
      o.frequency.value = freq;
      g.gain.setValueAtTime(0.035, audioCtx.currentTime);
      g.gain.exponentialRampToValueAtTime(0.0001, audioCtx.currentTime + 0.06);
      o.connect(g).connect(audioCtx.destination);
      o.start();
      o.stop(audioCtx.currentTime + 0.065);
    } catch {}
  }

  // ===== Footer Cursor Swarm Canvas (dense interactive "ASAR" pointer cloud) =====
  function initSwarm() {
    const canvas = $("swarm");
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    const COLORS = ["#1f9dff", "#56c2ff", "#74d4ff", "#38bdf8", "#a78bfa", "#35e0c2", "#7dff8f", "#ffb02e", "#ff6b5e"];
    const COUNT = 130;
    const shapes = ["ASAR", "ASAR", "TUBE", "HEART"];
    let w = 780, h = 210;
    let shapeIdx = 0;
    const dots = [];
    const mouse = { x: -9999, y: -9999, active: false };

    function resize() {
      const r = canvas.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      w = Math.max(300, Math.round(r.width));
      h = Math.max(140, Math.round(r.height));
      canvas.width = Math.round(w * dpr);
      canvas.height = Math.round(h * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }

    function sampleShape(name) {
      const off = document.createElement("canvas");
      off.width = w; off.height = h;
      const o = off.getContext("2d");
      o.fillStyle = "#fff";
      if (name === "HEART") {
        o.translate(w / 2, h / 2 + 12);
        o.beginPath();
        const s = Math.min(w, h) / 48;
        for (let t = 0; t < Math.PI * 2; t += 0.04) {
          const x = 16 * Math.pow(Math.sin(t), 3) * s;
          const y = -(13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) * s;
          if (t === 0) o.moveTo(x, y); else o.lineTo(x, y);
        }
        o.fill();
      } else {
        const fontSize = Math.round(Math.min(h * 0.92, w * (name === "ASAR" ? 0.32 : 0.28)));
        o.font = `900 ${fontSize}px "Big Shoulders Display", Impact, sans-serif`;
        o.textAlign = "center";
        o.textBaseline = "middle";
        o.fillText(name, w / 2, h / 2 + 6);
      }
      const data = o.getImageData(0, 0, w, h).data;
      const pts = [];
      const step = Math.max(6, Math.round(Math.sqrt((w * h) / 3600)));
      for (let y = 0; y < h; y += step) {
        for (let x = 0; x < w; x += step) {
          if (data[(y * w + x) * 4 + 3] > 140) pts.push({ x, y });
        }
      }
      // Shuffle lightly so cursors spread evenly across all letters
      for (let i = pts.length - 1; i > 0; i--) {
        const j = (i * 2654435761 >>> 0) % (i + 1);
        const tmp = pts[i]; pts[i] = pts[j]; pts[j] = tmp;
      }
      return pts;
    }

    function applyTargets(name) {
      const pts = sampleShape(name);
      if (!pts.length) return;
      dots.forEach((d, i) => {
        const t = pts[i % pts.length];
        d.tx = t.x;
        d.ty = t.y;
      });
    }

    resize();
    const initial = sampleShape(shapes[0]);
    for (let i = 0; i < COUNT; i++) {
      const t = initial[i % Math.max(1, initial.length)] || { x: w / 2, y: h / 2 };
      dots.push({
        x: Math.random() * w,
        y: Math.random() * h,
        vx: 0,
        vy: 0,
        tx: t.x,
        ty: t.y,
        c: i < COUNT * 0.55 ? COLORS[i % 4] : COLORS[i % COLORS.length],
        p: Math.random() * Math.PI * 2,
        s: 0.9 + (i % 3) * 0.14,
      });
    }

    setInterval(() => {
      shapeIdx = (shapeIdx + 1) % shapes.length;
      applyTargets(shapes[shapeIdx]);
    }, 3800);

    canvas.addEventListener("pointermove", (e) => {
      const r = canvas.getBoundingClientRect();
      mouse.x = e.clientX - r.left;
      mouse.y = e.clientY - r.top;
      mouse.active = true;
    });
    canvas.addEventListener("pointerleave", () => { mouse.active = false; });

    window.addEventListener("resize", () => {
      resize();
      applyTargets(shapes[shapeIdx]);
    });

    function draw(ts) {
      const time = ts * 0.0022;
      ctx.clearRect(0, 0, w, h);
      for (const d of dots) {
        const gx = d.tx + Math.sin(time + d.p) * 1.9;
        const gy = d.ty + Math.cos(time * 0.9 + d.p) * 1.9;
        let ax = (gx - d.x) * 0.045;
        let ay = (gy - d.y) * 0.045;

        if (mouse.active) {
          const dx = d.x - mouse.x;
          const dy = d.y - mouse.y;
          const dist = Math.hypot(dx, dy);
          const radius = 92;
          if (dist > 0.1 && dist < radius) {
            const push = ((radius - dist) / radius) * 3.8;
            ax += (dx / dist) * push;
            ay += (dy / dist) * push;
          }
        }

        d.vx = (d.vx + ax) * 0.78;
        d.vy = (d.vy + ay) * 0.78;
        d.x += d.vx;
        d.y += d.vy;

        ctx.save();
        ctx.translate(d.x, d.y);
        ctx.scale(d.s, d.s);
        ctx.fillStyle = d.c;
        ctx.beginPath();
        ctx.moveTo(0, 0);
        ctx.lineTo(8.5, 5.2);
        ctx.lineTo(3.8, 6);
        ctx.lineTo(2.4, 10.2);
        ctx.closePath();
        ctx.fill();
        ctx.restore();
      }
      requestAnimationFrame(draw);
    }
    requestAnimationFrame(draw);
  }

  // ===== 18-Agent Live Build Engine (exact ravi-paribrajak experience) =====
  const AGENT_COLORS = [
    "#ff6b5e", "#ffb02e", "#38bdf8", "#7dff8f", "#35e0c2", "#1f9dff",
    "#a78bfa", "#f472b6", "#60a5fa", "#34d399", "#fbbf24", "#fb7185",
    "#22d3ee", "#818cf8", "#4ade80", "#f97316", "#56c2ff", "#c084fc",
  ];
  const AGENT_LABELS = ["layout", "type", "color", "copy", "motion", "pixels"];
  const SPEEDS = [1, 2, 0.5];

  function initAgents() {
    const layer = $("agents");
    const boot = $("boot");
    const wire = $("wire");
    const wireSize = $("wire-size");
    const scan = $("scan");
    const picker = $("picker");
    const countEl = $("hud-count");
    const barEl = $("hud-progress");
    const statusEl = $("hud-status");
    const bTour = $("bTour");
    const bTourIcon = $("bTourIcon");
    const bAuto = $("bAuto");
    const bSpeed = $("bSpeed");
    const bSound = $("bSound");
    const bReplay = $("bReplay");
    const blocks = Array.from(document.querySelectorAll("[data-b]")).sort((a, b) => Number(a.dataset.b) - Number(b.dataset.b));
    const total = blocks.length;

    let speedIdx = 0, speed = 1, autoScroll = true, running = false, done = false, idx = 0, timer = null;
    if (bAuto) bAuto.classList.add("on");

    const agents = AGENT_COLORS.map((color, i) => {
      const el = document.createElement("div");
      el.className = "agent";
      const tag = i < AGENT_LABELS.length ? `<span class="tag" style="background:${color}">${AGENT_LABELS[i]}</span>` : "";
      el.innerHTML = `<span class="ring" style="border-color:${color}"></span><svg viewBox="0 0 24 24" fill="${color}" stroke="#030712" stroke-width="1.2"><path d="M5 3l14 9-6.2 1.2L9.5 19.5 5 3Z"/></svg>${tag}`;
      layer.appendChild(el);
      return {
        el,
        a: (Math.PI * 2 * i) / AGENT_COLORS.length,
        r: 108 + (i % 3) * 30,
        driftX: (Math.random() * 0.7 + 0.15) * window.innerWidth,
        driftY: (Math.random() * 0.7 + 0.15) * window.innerHeight,
      };
    });

    function setIcon(mode) {
      if (!bTourIcon) return;
      bTourIcon.innerHTML =
        mode === "pause"
          ? `<rect x="6" y="5" width="4" height="14" rx="1"/><rect x="14" y="5" width="4" height="14" rx="1"/>`
          : mode === "replay"
          ? `<path fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" d="M3 12a9 9 0 1 0 3-6.7L3 8M3 3v5h5"/>`
          : `<path d="M8 5.5v13l10-6.5L8 5.5Z"/>`;
    }

    function updateHud() {
      if (countEl) countEl.textContent = `${idx} / ${total} layers`;
      if (barEl) barEl.style.width = `${Math.round((idx / Math.max(1, total)) * 100)}%`;
    }

    let activeBlock = null;

    function syncWire() {
      if (!wire || !activeBlock) return;
      const rect = activeBlock.getBoundingClientRect();
      wire.style.opacity = "1";
      wire.style.left = `${rect.left - 4}px`;
      wire.style.top = `${rect.top - 4}px`;
      wire.style.width = `${rect.width + 8}px`;
      wire.style.height = `${rect.height + 8}px`;
      if (wireSize) wireSize.textContent = `${Math.round(rect.width)} × ${Math.round(rect.height)}`;
    }

    let wireScrollTick = false;
    window.addEventListener("scroll", () => {
      if (!running || !activeBlock || wireScrollTick) return;
      wireScrollTick = true;
      requestAnimationFrame(() => {
        wireScrollTick = false;
        if (running && activeBlock) syncWire();
      });
    }, { passive: true });
    window.addEventListener("resize", () => {
      if (running && activeBlock) syncWire();
    }, { passive: true });

    // Idle orbit (on boot screen) or soft roam (after Done) — zero layout thrash
    function loop(ts) {
      const t = ts * 0.001;
      const cx = window.innerWidth / 2, cy = window.innerHeight / 2;
      if (!boot.classList.contains("hidden")) {
        agents.forEach((ag, i) => {
          const ang = ag.a + t * (i % 2 === 0 ? 0.65 : -0.55);
          const x = cx + Math.cos(ang) * ag.r;
          const y = cy + Math.sin(ang) * (ag.r * 0.62);
          ag.el.style.transform = `translate3d(${x}px, ${y}px, 0)`;
        });
      } else if (done && !running) {
        agents.forEach((ag, i) => {
          if (i >= 6) return;
          const x = cx + Math.cos(t * 0.28 + i * 1.1) * (window.innerWidth * 0.36);
          const y = cy + Math.sin(t * 0.22 + i * 1.4) * (window.innerHeight * 0.34);
          ag.el.style.transform = `translate3d(${x}px, ${y}px, 0)`;
        });
      }
      requestAnimationFrame(loop);
    }
    requestAnimationFrame(loop);

    function sendCursorTo(ag, tx, ty, durMs) {
      const x = Math.max(16, Math.min(window.innerWidth - 36, tx));
      const y = Math.max(16, Math.min(window.innerHeight - 86, ty));
      ag.el.style.transition = `transform ${durMs}ms cubic-bezier(.22,1,.36,1)`;
      ag.el.style.transform = `translate3d(${x}px, ${y}px, 0)`;
    }

    function rippleCursor(ag) {
      ag.el.classList.remove("click");
      void ag.el.offsetWidth;
      ag.el.classList.add("click");
    }

    function sendCursorsForBlock(i, rect, durMs) {
      const spots = [
        [0.14, 0.25],
        [0.84, 0.32],
        [0.48, 0.72],
      ];
      spots.forEach((pt, k) => {
        const ag = agents[(i * 2 + k) % agents.length];
        sendCursorTo(ag, rect.left + rect.width * pt[0], rect.top + rect.height * pt[1], durMs + k * 55);
      });
    }

    function triggerScan() {
      if (!scan) return;
      const scanMs = Math.round(1450 / speed);
      scan.style.transition = "none";
      scan.style.opacity = "1";
      scan.style.top = "-4px";
      void scan.offsetWidth;
      scan.style.transition = `top ${scanMs}ms cubic-bezier(.22,1,.36,1), opacity 380ms ease ${Math.round(scanMs * 0.78)}ms`;
      scan.style.top = "100vh";
      scan.style.opacity = "0";
    }

    function wait(ms, fn) {
      clearTimeout(timer);
      timer = setTimeout(() => {
        if (running) fn();
      }, Math.max(40, Math.round(ms / speed)));
    }

    function runColorPickerMoment() {
      if (statusEl) statusEl.textContent = "Coloring";
      activeBlock = null;
      if (wire) wire.style.opacity = "0";
      picker?.classList.add("show");
      const swatches = Array.from(picker?.querySelectorAll(".swatch") || []);
      const colorAgent = agents[2]; // "color" labeled agent
      let sIdx = 0;

      function stepSwatch() {
        if (!running) return;
        const target = swatches[sIdx];
        if (target) {
          swatches.forEach((el) => el.classList.toggle("active", el === target));
          const sr = target.getBoundingClientRect();
          sendCursorTo(colorAgent, sr.left + sr.width / 2, sr.top + sr.height / 2, Math.round(280 / speed));
          wait(260, () => {
            rippleCursor(colorAgent);
            tick(520 + sIdx * 90);
            if (sIdx < 2) {
              sIdx++;
              wait(260, stepSwatch);
            } else {
              // Landed on electric blue #1f9dff!
              wait(280, () => {
                document.documentElement.classList.add("inked");
                picker?.classList.remove("show");
                triggerScan();
                tick(880);
                wait(1050, runStep);
              });
            }
          });
        } else {
          document.documentElement.classList.add("inked");
          picker?.classList.remove("show");
          triggerScan();
          wait(800, runStep);
        }
      }
      wait(260, stepSwatch);
    }

    function runStep() {
      if (!running) return;
      if (idx >= total) {
        running = false;
        done = true;
        activeBlock = null;
        document.body.classList.remove("building");
        if (wire) wire.style.opacity = "0";
        if (statusEl) statusEl.textContent = "Done";
        setIcon("replay");
        tick(780);
        // Keep 6 labeled agents gently alive; fade the others
        agents.forEach((ag, i) => {
          ag.el.style.transition = "opacity 0.45s ease";
          ag.el.style.opacity = i < 6 ? "0.7" : "0";
        });
        return;
      }

      // Signature color picker moment right after Hero finishes (all 16 hero layers) -> monochrome to blue liquid glass!
      if (idx === 16 && !document.documentElement.classList.contains("inked")) {
        runColorPickerMoment();
        return;
      }

      const block = blocks[idx];
      if (statusEl) statusEl.textContent = autoScroll && idx > 16 ? "Touring" : "Building";

      const r0 = block.getBoundingClientRect();
      const needsScroll = autoScroll && (r0.top < 56 || r0.bottom > window.innerHeight - 96);
      if (needsScroll) {
        block.scrollIntoView({ behavior: "smooth", block: "center" });
      }

      // Phase 1: settle scroll cleanly, then glide cursors & Figma wireframe
      wait(needsScroll ? 320 : 60, () => {
        activeBlock = block;
        syncWire();
        const rect = block.getBoundingClientRect();
        const glideMs = Math.round(280 / speed);
        sendCursorsForBlock(idx, rect, glideMs);

        // Phase 2: arrive, click ripple, reveal frame
        wait(220, () => {
          [0, 1, 2].forEach((k) => rippleCursor(agents[(idx * 2 + k) % agents.length]));
          tick(420 + (idx % 6) * 55);
          block.classList.add("built");
          idx++;
          updateHud();

          // Phase 3: balanced dwell (extra time for giant ASARTUBE stroke-draw wordmark)
          const dwell = block.dataset.b === "2" ? 950 : 185;
          wait(dwell, runStep);
        });
      });
    }

    function start(reset = false) {
      clearTimeout(timer);
      if (reset) {
        idx = 0;
        done = false;
        activeBlock = null;
        if (wire) wire.style.opacity = "0";
        picker?.classList.remove("show");
        document.documentElement.classList.remove("inked");
        blocks.forEach((b) => b.classList.remove("built"));
        window.scrollTo({ top: 0, behavior: "instant" });
      }
      boot.classList.add("hidden");
      document.documentElement.classList.remove("locked");
      document.body.classList.add("building");
      agents.forEach((ag) => { ag.el.style.opacity = "1"; });
      running = true;
      setIcon("pause");
      if (statusEl) statusEl.textContent = "Building";
      updateHud();
      wait(260, runStep);
    }

    function pause() {
      running = false;
      clearTimeout(timer);
      if (statusEl) statusEl.textContent = "Paused";
      setIcon("play");
    }

    boot.addEventListener("click", () => start(true));
    boot.addEventListener("keydown", (e) => {
      if (e.key === " " || e.key === "Enter") { e.preventDefault(); start(true); }
    });
    bTour?.addEventListener("click", () => {
      if (running) pause();
      else if (done) start(true);
      else start(false);
    });
    bAuto?.addEventListener("click", () => {
      autoScroll = !autoScroll;
      bAuto.classList.toggle("on", autoScroll);
      showToast(autoScroll ? "Auto-scroll ON" : "Auto-scroll OFF");
    });
    bSpeed?.addEventListener("click", () => {
      speedIdx = (speedIdx + 1) % SPEEDS.length;
      speed = SPEEDS[speedIdx];
      bSpeed.textContent = `${speed}x`;
    });
    bSound?.addEventListener("click", () => {
      soundOn = !soundOn;
      bSound.classList.toggle("on", soundOn);
      const wave = $("soundWave");
      if (wave) wave.style.opacity = soundOn ? "1" : "0.25";
      if (soundOn) tick(640);
      showToast(soundOn ? "Sound ON" : "Sound OFF");
    });
    bReplay?.addEventListener("click", () => start(true));

    window.addEventListener("keydown", (e) => {
      if (e.target.tagName === "INPUT" || e.target.tagName === "TEXTAREA") return;
      if (e.code === "Space" && (!boot.classList.contains("hidden") || running || !done)) {
        e.preventDefault();
        if (running) pause(); else start(idx === 0);
      } else if (e.key.toLowerCase() === "r") {
        start(true);
      } else if (e.key.toLowerCase() === "a") {
        bAuto?.click();
      } else if (e.key.toLowerCase() === "m") {
        bSound?.click();
      }
    });
  }

  loadLatestRelease();
  initPhone();
  initSwarm();
  initAgents();
})();
