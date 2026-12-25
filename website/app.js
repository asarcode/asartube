(() => {
  const RELEASE_API = "https://api.github.com/repos/asarcode/asartube/releases/latest";
  const $ = (id) => document.getElementById(id);

  function showToast(msg) {
    const t = $("toast");
    if (!t) return;
    t.textContent = msg;
    t.classList.add("show");
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => t.classList.remove("show"), 2200);
  }

  function formatBytes(bytes) {
    if (!Number.isFinite(bytes) || bytes <= 0) return "";
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  function formatDate(iso) {
    if (!iso) return "";
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return "";
    return d.toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" });
  }

  function extractVersion(filename, releaseName, tagName) {
    const m = filename && filename.match(/AsarTube_([^_]+)_arm64-v8a\.apk/i);
    if (m) return m[1];
    const t = releaseName && releaseName.match(/(\d+\.\d+\.\d+)/);
    if (t) return t[1];
    return tagName && tagName !== "latest" ? tagName.replace(/^v/, "") : "latest";
  }

  async function loadLatestRelease() {
    try {
      const res = await fetch(RELEASE_API, { headers: { Accept: "application/vnd.github+json" } });
      if (!res.ok) return;
      const release = await res.json();
      const assets = Array.isArray(release.assets) ? release.assets : [];
      const apk =
        assets.find((a) => /arm64-v8a\.apk$/i.test(a.name)) ||
        assets.find((a) => /\.apk$/i.test(a.name));
      const v7a = assets.find((a) => /armeabi-v7a\.apk$/i.test(a.name));
      if (!apk) return;

      const version = extractVersion(apk.name, release.name, release.tag_name);
      const sha256 =
        typeof apk.digest === "string" && apk.digest.startsWith("sha256:")
          ? apk.digest.slice("sha256:".length)
          : "";

      [$("nav-download-btn"), $("hero-download-btn"), $("card-download-btn"), $("footer-download-btn")].forEach(
        (el) => {
          if (el) el.href = apk.browser_download_url;
        }
      );
      if (v7a && $("card-download-v7a-btn")) {
        $("card-download-v7a-btn").href = v7a.browser_download_url;
      }
      if (release.html_url && $("release-notes-link")) {
        $("release-notes-link").href = release.html_url;
      }
      if ($("meta-version")) $("meta-version").textContent = `v${version} Latest`;
      if ($("stat-version")) $("stat-version").textContent = version;
      if ($("spec-version")) $("spec-version").textContent = version;
      if ($("spec-file")) $("spec-file").textContent = apk.name;
      if ($("spec-size")) $("spec-size").textContent = formatBytes(apk.size);
      if ($("spec-date")) $("spec-date").textContent = formatDate(apk.updated_at || release.published_at);
      if ($("hero-download-label")) $("hero-download-label").textContent = `Download v${version} (arm64)`;
      if ($("card-download-label")) $("card-download-label").textContent = `Download ${version} (arm64)`;
      if (v7a && $("card-download-v7a-label")) $("card-download-v7a-label").textContent = `Download v7a ${version}`;
      if (sha256 && $("spec-sha256")) $("spec-sha256").textContent = sha256;
    } catch {
      // Keep fallback links if rate-limited
    }
  }

  // Interactive phone preview + 3D blue-glass tilt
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
          const active = b === btn;
          b.classList.toggle("active", active);
          b.setAttribute("aria-selected", active ? "true" : "false");
        });
        if (navVideo) navVideo.hidden = mode !== "video";
        if (navMusic) navMusic.hidden = mode !== "music";
        const activeNav = mode === "video" ? navVideo : navMusic;
        const first = activeNav && activeNav.querySelector(".pnav-btn");
        if (first) first.click();
      });
    });

    document.querySelectorAll(".phone-dock .pnav-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const parent = btn.closest(".phone-dock");
        if (parent) {
          parent.querySelectorAll(".pnav-btn").forEach((b) => b.classList.remove("is-active"));
        }
        btn.classList.add("is-active");
        const shot = btn.dataset.shot;
        if (shot && img.getAttribute("src") !== shot) {
          img.style.opacity = "0.25";
          setTimeout(() => {
            img.src = shot;
            img.style.opacity = "1";
          }, 110);
        }
      });
    });

    if (frame) {
      window.addEventListener("pointermove", (e) => {
        if (window.innerWidth < 720) return;
        const r = frame.getBoundingClientRect();
        const cx = r.left + r.width / 2;
        const cy = r.top + r.height / 2;
        const dx = Math.max(-1, Math.min(1, (e.clientX - cx) / 360));
        const dy = Math.max(-1, Math.min(1, (e.clientY - cy) / 360));
        frame.style.transform = `perspective(1100px) rotateY(${dx * 8}deg) rotateX(${-dy * 6}deg)`;
      });
    }
  }

  // Copy SHA-256
  function initCopy() {
    const btn = $("copy-hash-btn");
    if (!btn) return;
    btn.addEventListener("click", async () => {
      const val = ($("spec-sha256") && $("spec-sha256").textContent) || "";
      try {
        await navigator.clipboard.writeText(val);
        showToast("SHA-256 copied!");
      } catch {
        showToast("Couldn't copy hash");
      }
    });
  }

  // ===== 18-Agent Live Cursor Builder (matching ravi-paribrajak.vercel.app) =====
  const AGENT_COLORS = [
    "#ff6b5e", "#ffb02e", "#38bdf8", "#7dff8f", "#35e0c2", "#1f9dff",
    "#a78bfa", "#f472b6", "#60a5fa", "#34d399", "#fbbf24", "#fb7185",
    "#22d3ee", "#818cf8", "#4ade80", "#f97316", "#38bdf8", "#c084fc",
  ];
  const AGENT_LABELS = ["layout", "type", "color", "copy", "motion", "pixels"];
  const SPEEDS = [1, 2, 0.5];

  function initAgents() {
    const layer = $("agents");
    const boot = $("boot");
    const countEl = $("hud-count");
    const barEl = $("hud-progress");
    const statusEl = $("hud-status");
    const bTour = $("bTour");
    const bTourIcon = $("bTourIcon");
    const bAuto = $("bAuto");
    const bSpeed = $("bSpeed");
    const bReplay = $("bReplay");
    const blocks = Array.from(document.querySelectorAll("[data-b]")).sort(
      (a, b) => Number(a.dataset.b) - Number(b.dataset.b)
    );
    const total = blocks.length;

    let speedIdx = 0;
    let speed = 1;
    let autoScroll = false;
    let running = false;
    let builtCount = 0;
    let timer = null;

    // Create 18 animated cursor elements
    const agents = AGENT_COLORS.map((color, idx) => {
      const el = document.createElement("div");
      el.className = "agent";
      const tag = idx < AGENT_LABELS.length
        ? `<span class="tag" style="background:${color}">${AGENT_LABELS[idx]}</span>`
        : "";
      el.innerHTML = `<span class="ring" style="border-color:${color}"></span>
        <svg viewBox="0 0 24 24" fill="${color}" stroke="#030712" stroke-width="1.2">
          <path d="M5 3l14 9-6.2 1.2L9.5 19.5 5 3Z"/>
        </svg>${tag}`;
      layer.appendChild(el);
      return {
        el,
        angle: (Math.PI * 2 * idx) / AGENT_COLORS.length,
        radius: 108 + (idx % 3) * 28,
        x: window.innerWidth / 2,
        y: window.innerHeight / 2,
      };
    });

    function setPlayIcon(mode) {
      if (!bTourIcon) return;
      if (mode === "pause") {
        bTourIcon.innerHTML = `<rect x="6" y="5" width="4" height="14" rx="1"/><rect x="14" y="5" width="4" height="14" rx="1"/>`;
      } else if (mode === "replay") {
        bTourIcon.innerHTML = `<path fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" d="M3 12a9 9 0 1 0 3-6.7L3 8M3 3v5h5"/>`;
      } else {
        bTourIcon.innerHTML = `<path d="M8 5.5v13l10-6.5L8 5.5Z"/>`;
      }
    }

    function updateHud() {
      if (countEl) countEl.textContent = `${builtCount} / ${total} layers`;
      if (barEl) barEl.style.width = `${Math.round((builtCount / Math.max(1, total)) * 100)}%`;
    }

    // Orbit cursors around center while on boot screen or idle after done
    let orbitFrame;
    function orbit(ts) {
      const t = ts * 0.001 * (running ? 0.45 : 0.75);
      const cx = window.innerWidth / 2;
      const cy = window.innerHeight / 2;
      if (!running && !boot.classList.contains("hidden")) {
        agents.forEach((a, i) => {
          const ang = a.angle + t * (i % 2 === 0 ? 1 : -0.8);
          const x = cx + Math.cos(ang) * a.radius;
          const y = cy + Math.sin(ang) * (a.radius * 0.62);
          a.el.style.transform = `translate3d(${x}px, ${y}px, 0)`;
        });
      }
      orbitFrame = requestAnimationFrame(orbit);
    }
    orbitFrame = requestAnimationFrame(orbit);

    function pulseCursor(idx, rect) {
      const a = agents[idx % agents.length];
      const tx = Math.max(24, Math.min(window.innerWidth - 36, rect.left + rect.width * (0.25 + ((idx * 17) % 50) / 100)));
      const ty = Math.max(24, Math.min(window.innerHeight - 80, rect.top + rect.height * 0.35));
      a.el.style.transition = `transform ${Math.round(280 / speed)}ms cubic-bezier(.22,1,.36,1)`;
      a.el.style.transform = `translate3d(${tx}px, ${ty}px, 0)`;
      a.el.classList.remove("click");
      void a.el.offsetWidth;
      a.el.classList.add("click");
    }

    function stepBuild() {
      if (!running) return;
      if (builtCount >= total) {
        running = false;
        document.body.classList.remove("building");
        if (statusEl) statusEl.textContent = "Done";
        setPlayIcon("replay");
        agents.forEach((a) => {
          a.el.style.opacity = "0";
        });
        return;
      }

      const block = blocks[builtCount];
      const rect = block.getBoundingClientRect();
      block.dataset.size = `${Math.round(rect.width)} × ${Math.round(rect.height)}`;
      block.classList.add("wiring");

      if (autoScroll && (rect.top < 80 || rect.top > window.innerHeight * 0.68)) {
        block.scrollIntoView({ behavior: "smooth", block: "center" });
      }

      pulseCursor(builtCount, rect);
      pulseCursor(builtCount + 5, rect);

      setTimeout(() => {
        block.classList.add("built");
        block.classList.remove("wiring");
      }, Math.round(180 / speed));

      builtCount++;
      updateHud();
      timer = setTimeout(stepBuild, Math.round(190 / speed));
    }

    function startBuild(reset = false) {
      clearTimeout(timer);
      if (reset) {
        builtCount = 0;
        blocks.forEach((b) => {
          b.classList.remove("built", "wiring");
        });
        window.scrollTo({ top: 0, behavior: "instant" });
      }
      boot.classList.add("hidden");
      document.documentElement.classList.remove("locked");
      document.body.classList.add("building");
      agents.forEach((a) => {
        a.el.style.opacity = "1";
      });
      running = true;
      if (statusEl) statusEl.textContent = "Building";
      setPlayIcon("pause");
      updateHud();
      stepBuild();
    }

    function pauseBuild() {
      running = false;
      clearTimeout(timer);
      if (statusEl) statusEl.textContent = "Paused";
      setPlayIcon("play");
    }

    boot.addEventListener("click", () => startBuild(true));
    boot.addEventListener("keydown", (e) => {
      if (e.key === " " || e.key === "Enter") {
        e.preventDefault();
        startBuild(true);
      }
    });

    if (bTour) {
      bTour.addEventListener("click", () => {
        if (running) {
          pauseBuild();
        } else if (builtCount >= total) {
          startBuild(true);
        } else {
          startBuild(false);
        }
      });
    }

    if (bAuto) {
      bAuto.addEventListener("click", () => {
        autoScroll = !autoScroll;
        bAuto.classList.toggle("on", autoScroll);
        showToast(autoScroll ? "Auto-scroll ON" : "Auto-scroll OFF");
      });
    }

    if (bSpeed) {
      bSpeed.addEventListener("click", () => {
        speedIdx = (speedIdx + 1) % SPEEDS.length;
        speed = SPEEDS[speedIdx];
        bSpeed.textContent = `${speed}x`;
      });
    }

    if (bReplay) {
      bReplay.addEventListener("click", () => startBuild(true));
    }

    window.addEventListener("keydown", (e) => {
      if (e.target.tagName === "INPUT" || e.target.tagName === "TEXTAREA") return;
      if (e.code === "Space" && !boot.classList.contains("hidden")) {
        e.preventDefault();
        startBuild(true);
      } else if (e.key.toLowerCase() === "r") {
        startBuild(true);
      } else if (e.key.toLowerCase() === "a" && bAuto) {
        bAuto.click();
      }
    });

    // Auto-launch the smooth 18-agent build quickly so visitors never get stuck on a locked screen
    setTimeout(() => {
      if (!running && builtCount === 0) {
        startBuild(true);
      }
    }, 650);
  }

  loadLatestRelease();
  initPhone();
  initCopy();
  initAgents();
})();
