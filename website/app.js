(() => {
  const RELEASE_API = "https://api.github.com/repos/asarcode/asartube/releases/latest";
  const FALLBACK_APK =
    "https://github.com/asarcode/asartube/releases/latest/download/AsarTube_3.8.9_arm64-v8a.apk";

  const $ = (id) => document.getElementById(id);

  function showToast(msg) {
    const t = $("toast");
    if (!t) return;
    t.textContent = msg;
    t.classList.add("show");
    clearTimeout(showToast._timer);
    showToast._timer = setTimeout(() => t.classList.remove("show"), 2300);
  }

  function formatBytes(bytes) {
    if (!Number.isFinite(bytes) || bytes <= 0) return "";
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  function extractVersion(filename, releaseName, tagName) {
    const m = filename && filename.match(/AsarTube_([^_]+)_arm64-v8a\.apk/i);
    if (m) return m[1];
    const t = releaseName && releaseName.match(/(\d+\.\d+\.\d+)/);
    if (t) return t[1];
    return tagName && tagName !== "latest" ? tagName.replace(/^v/, "") : "latest";
  }

  function formatDate(iso) {
    if (!iso) return "";
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return "";
    return d.toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" });
  }

  function applyReleaseData({ url, v7aUrl, name, version, size, date, sha256, htmlUrl }) {
    [$("nav-download-btn"), $("hero-download-btn"), $("card-download-btn")].forEach((btn) => {
      if (btn && url) btn.href = url;
    });
    if ($("card-download-v7a-btn") && v7aUrl) $("card-download-v7a-btn").href = v7aUrl;
    if (htmlUrl && $("release-notes-link")) $("release-notes-link").href = htmlUrl;
    if (version) {
      if ($("meta-version")) $("meta-version").textContent = version.startsWith("v") ? version : `v${version}`;
      if ($("spec-version")) $("spec-version").textContent = version;
      if ($("card-download-label")) $("card-download-label").textContent = `Download AsarTube ${version} (arm64)`;
      if ($("card-download-v7a-label")) $("card-download-v7a-label").textContent = `Download v7a ${version}`;
      if ($("hero-download-label")) $("hero-download-label").textContent = `Download v${version} APK`;
    }
    if (name && $("spec-file")) $("spec-file").textContent = name;
    if (size) {
      if ($("meta-size")) $("meta-size").textContent = size;
      if ($("spec-size")) $("spec-size").textContent = size;
    }
    if (date && $("spec-date")) $("spec-date").textContent = date;
    if (sha256 && $("spec-sha256")) $("spec-sha256").textContent = sha256;
  }

  async function loadLatestRelease() {
    try {
      const res = await fetch(RELEASE_API, { headers: { Accept: "application/vnd.github+json" } });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const release = await res.json();
      const assets = Array.isArray(release.assets) ? release.assets : [];
      const apk =
        assets.find((a) => /arm64-v8a\.apk$/i.test(a.name)) ||
        assets.find((a) => /\.apk$/i.test(a.name));
      const v7a = assets.find((a) => /armeabi-v7a\.apk$/i.test(a.name));
      if (!apk) {
        applyReleaseData({
          url: FALLBACK_APK,
          v7aUrl: v7a ? v7a.browser_download_url : "",
          htmlUrl: release.html_url,
        });
        return;
      }
      const version = extractVersion(apk.name, release.name, release.tag_name);
      let sha256 = "";
      if (typeof apk.digest === "string" && apk.digest.startsWith("sha256:")) {
        sha256 = apk.digest.slice("sha256:".length);
      }
      applyReleaseData({
        url: apk.browser_download_url,
        v7aUrl: v7a ? v7a.browser_download_url : "",
        name: apk.name,
        version,
        size: formatBytes(apk.size),
        date: formatDate(apk.updated_at || release.published_at),
        sha256,
        htmlUrl: release.html_url,
      });
    } catch {
      // Keep fallback data if GitHub API is rate-limited
    }
  }

  // ===== Real-screenshot phone mockup + floating glass bottom dock =====
  function initPreview() {
    const modeButtons = document.querySelectorAll(".mode-btn");
    const navVideo = $("phone-nav-video");
    const navMusic = $("phone-nav-music");
    const shotImg = $("phone-shot-img");
    const playingBtn = $("music-playing-btn");
    if (!shotImg) return;

    [
      "/assets/screens/video-home.jpg",
      "/assets/screens/video-shorts.jpg",
      "/assets/screens/video-downloads.jpg",
      "/assets/screens/video-you.jpg",
      "/assets/screens/music-home.jpg",
      "/assets/screens/music-explore.jpg",
      "/assets/screens/music-library.jpg",
      "/assets/screens/music-search.jpg",
      "/assets/screens/music-playing.jpg",
    ].forEach((src) => {
      const pre = new Image();
      pre.src = src;
    });

    function showShot(src, alt) {
      if (!src) return;
      if (shotImg.getAttribute("src") === src && shotImg.classList.contains("is-active")) return;
      shotImg.classList.remove("is-active");
      clearTimeout(showShot._t);
      showShot._t = setTimeout(() => {
        shotImg.src = src;
        if (alt) shotImg.alt = alt;
        requestAnimationFrame(() => shotImg.classList.add("is-active"));
      }, 105);
    }

    function wireNav(navEl) {
      if (!navEl) return;
      const btns = navEl.querySelectorAll(".pnav-btn");
      btns.forEach((btn) => {
        btn.addEventListener("click", (e) => {
          e.stopPropagation();
          btns.forEach((b) => b.classList.toggle("is-active", b === btn));
          if (playingBtn) playingBtn.classList.remove("is-active");
          showShot(btn.dataset.shot, btn.dataset.alt);
        });
      });
    }

    wireNav(navVideo);
    wireNav(navMusic);

    if (playingBtn) {
      playingBtn.addEventListener("click", (e) => {
        e.stopPropagation();
        const active = !playingBtn.classList.contains("is-active");
        playingBtn.classList.toggle("is-active", active);
        if (active) {
          navMusic?.querySelectorAll(".pnav-btn").forEach((b) => b.classList.remove("is-active"));
          showShot("/assets/screens/music-playing.jpg", "AsarTube Music Now Playing preview");
        } else {
          const first = navMusic?.querySelector(".pnav-btn");
          if (first) {
            first.classList.add("is-active");
            showShot(first.dataset.shot, first.dataset.alt);
          }
        }
      });
    }

    modeButtons.forEach((btn) => {
      btn.addEventListener("click", () => {
        const isMusic = btn.dataset.mode === "music";
        modeButtons.forEach((b) => {
          const active = b === btn;
          b.classList.toggle("active", active);
          b.setAttribute("aria-selected", String(active));
        });
        if (navVideo) navVideo.hidden = isMusic;
        if (navMusic) navMusic.hidden = !isMusic;
        if (playingBtn) {
          playingBtn.hidden = !isMusic;
          playingBtn.classList.remove("is-active");
        }
        const activeNav = isMusic ? navMusic : navVideo;
        if (activeNav) {
          const btns = activeNav.querySelectorAll(".pnav-btn");
          btns.forEach((b, i) => b.classList.toggle("is-active", i === 0));
          if (btns[0]) showShot(btns[0].dataset.shot, btns[0].dataset.alt);
        }
      });
    });
  }

  // ===== 3D Interactive Phone & Bento Card Tilt + Dynamic Glass Glare =====
  function init3DTilt() {
    const phone = $("phone-3d");
    const glare = $("phone-glare");
    const scene = $("phone-scene");

    if (phone && scene) {
      let rx = 0, ry = 0, tx = 0, ty = 0;

      scene.addEventListener("pointermove", (e) => {
        const r = scene.getBoundingClientRect();
        const nx = (e.clientX - r.left) / r.width - 0.5;
        const ny = (e.clientY - r.top) / r.height - 0.5;
        tx = -ny * 18;
        ty = nx * 20;
        if (glare) {
          glare.style.opacity = "1";
          glare.style.background = `radial-gradient(circle at ${(nx + 0.5) * 100}% ${(ny + 0.5) * 100}%, rgba(255,255,255,0.22), transparent 52%)`;
        }
      }, { passive: true });

      scene.addEventListener("pointerleave", () => {
        tx = 0;
        ty = 0;
        if (glare) glare.style.opacity = "0";
      });

      function tickPhone() {
        rx += (tx - rx) * 0.1;
        ry += (ty - ry) * 0.1;
        phone.style.transform = `rotateX(${rx.toFixed(2)}deg) rotateY(${ry.toFixed(2)}deg)`;
        requestAnimationFrame(tickPhone);
      }
      requestAnimationFrame(tickPhone);
    }

    document.querySelectorAll(".tilt-card").forEach((card) => {
      card.addEventListener("pointermove", (e) => {
        const r = card.getBoundingClientRect();
        const nx = (e.clientX - r.left) / r.width - 0.5;
        const ny = (e.clientY - r.top) / r.height - 0.5;
        card.style.transform = `perspective(900px) rotateX(${(-ny * 6).toFixed(2)}deg) rotateY(${(nx * 6).toFixed(2)}deg) translateY(-3px)`;
      }, { passive: true });
      card.addEventListener("pointerleave", () => {
        card.style.transform = "";
      });
    });
  }

  // ===== Copy SHA-256 =====
  function initCopyHash() {
    const btn = $("copy-hash-btn");
    if (!btn) return;
    btn.addEventListener("click", async () => {
      const hash = $("spec-sha256")?.textContent?.trim();
      if (!hash) return;
      try {
        await navigator.clipboard.writeText(hash);
        btn.textContent = "Copied";
        showToast("SHA-256 checksum copied");
        setTimeout(() => { btn.textContent = "Copy"; }, 1800);
      } catch {
        showToast("Could not copy automatically");
      }
    });
  }

  // ===== Scroll Reveal =====
  function initReveal() {
    const items = document.querySelectorAll(".reveal");
    if (!("IntersectionObserver" in window)) {
      items.forEach((el) => el.classList.add("in"));
      return;
    }
    const io = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add("in");
            io.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.1 }
    );
    items.forEach((el) => io.observe(el));
  }

  // ===== Ultra-Smooth Zero-Lag Realistic 3D Soaring Birds Engine =====
  function initSmooth3DBirds() {
    const canvas = $("fx-canvas");
    if (!canvas) return;
    if (window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const ctx = canvas.getContext("2d", { alpha: true });
    if (!ctx) return;

    let W = 0, H = 0, dpr = 1;
    const MAX_BIRDS = 18;
    const birds = [];
    const ripples = [];

    function resize() {
      // Cap DPR at 1.5 for razor-sharp visuals with ~44% fewer pixels on mobile GPUs
      dpr = Math.min(window.devicePixelRatio || 1, 1.5);
      W = window.innerWidth;
      H = window.innerHeight;
      canvas.width = Math.floor(W * dpr);
      canvas.height = Math.floor(H * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }

    function createBird(x, y, ambient = false, dirOverride = null) {
      const depth = ambient ? (0.48 + Math.random() * 0.36) : (0.65 + Math.random() * 0.7);
      const dir = dirOverride !== null ? dirOverride : (Math.random() < 0.5 ? 1 : -1);
      const speed = (ambient ? 0.75 + Math.random() * 0.5 : 1.7 + Math.random() * 1.6) * depth;
      return {
        x,
        y,
        z: depth,
        vx: dir * speed,
        vy: ambient ? (Math.random() - 0.5) * 0.14 : -(0.9 + Math.random() * 1.4) * depth,
        size: (ambient ? 15 : 16 + Math.random() * 8) * depth,
        phase: Math.random() * Math.PI * 2,
        flapSpeed: ambient ? 0.1 + Math.random() * 0.05 : 0.15 + Math.random() * 0.07,
        glideTick: Math.floor(Math.random() * 180),
        ambient,
        life: 1,
        decay: ambient ? 0 : 0.0026 + Math.random() * 0.0018,
      };
    }

    // 4 peaceful ambient birds gliding across the sky
    function seedAmbient() {
      birds.length = 0;
      for (let i = 0; i < 4; i++) {
        birds.push(createBird(Math.random() * W, H * (0.14 + Math.random() * 0.38), true, i % 2 === 0 ? 1 : -1));
      }
    }

    function spawnFlock(x, y) {
      ripples.push({ x, y, r: 8, maxR: 110, speed: 3.6 });
      if (ripples.length > 4) ripples.shift();
      const count = 4;
      for (let i = 0; i < count; i++) {
        if (birds.length >= MAX_BIRDS) {
          const nonAmb = birds.findIndex((b) => !b.ambient);
          if (nonAmb !== -1) birds.splice(nonAmb, 1);
          else break;
        }
        birds.push(createBird(x + (Math.random() - 0.5) * 24, y + (Math.random() - 0.5) * 14, false, i % 2 === 0 ? 1 : -1));
      }
    }

    // Fast, crisp, realistic 3D-shaded soaring bird (ZERO shadowBlur = butter smooth 60/120fps)
    function drawBird(b) {
      b.glideTick++;
      const gliding = (b.glideTick % 240) > 175;
      b.phase += gliding ? b.flapSpeed * 0.15 : b.flapSpeed;

      const flap = Math.sin(b.phase);
      const wrist = Math.sin(b.phase - 0.52);

      b.x += b.vx;
      b.y += b.vy - flap * 0.18 * b.z;
      if (b.ambient) {
        if (b.x < -70) b.x = W + 70;
        else if (b.x > W + 70) b.x = -70;
        if (b.y < 36 || b.y > H * 0.6) b.vy = -b.vy;
      } else {
        b.vy -= 0.007;
        b.life -= b.decay;
      }

      const s = b.size;
      const facing = b.vx >= 0 ? 1 : -1;
      const pitch = Math.atan2(b.vy, Math.abs(b.vx)) * 0.5;
      const alpha = b.ambient ? 0.58 * b.z : Math.max(0, 0.92 * b.life);

      ctx.save();
      ctx.translate(b.x, b.y);
      ctx.scale(facing, 1);
      ctx.rotate(pitch);
      ctx.globalAlpha = alpha;

      // Far wing (cool dark slate for real 3D separation)
      ctx.fillStyle = "#1c2842";
      ctx.beginPath();
      ctx.moveTo(s * 0.08, -s * 0.03);
      ctx.quadraticCurveTo(-s * 0.14, -s * (0.46 * flap + 0.16), -s * 0.72, -s * (0.72 * wrist + 0.1));
      ctx.quadraticCurveTo(-s * 0.34, -s * (0.24 * flap - 0.05), -s * 0.26, s * 0.05);
      ctx.closePath();
      ctx.fill();

      // Forked tapered tail
      ctx.fillStyle = "#22304d";
      ctx.beginPath();
      ctx.moveTo(-s * 0.34, 0);
      ctx.lineTo(-s * 0.9, -s * 0.13);
      ctx.lineTo(-s * 0.7, s * 0.02);
      ctx.lineTo(-s * 0.92, s * 0.15);
      ctx.lineTo(-s * 0.32, s * 0.09);
      ctx.closePath();
      ctx.fill();

      // Sculpted aerodynamic body (silver top -> navy belly)
      ctx.fillStyle = "#dbe7ff";
      ctx.beginPath();
      ctx.moveTo(s * 0.54, -s * 0.02); // beak tip
      ctx.quadraticCurveTo(s * 0.36, -s * 0.13, s * 0.2, -s * 0.14); // head
      ctx.quadraticCurveTo(-s * 0.05, -s * 0.18, -s * 0.4, s * 0.02); // back
      ctx.quadraticCurveTo(-s * 0.02, s * 0.2, s * 0.28, s * 0.06); // breast
      ctx.closePath();
      ctx.fill();

      // Dark underside belly crease for 3D volume
      ctx.fillStyle = "#2b3a59";
      ctx.beginPath();
      ctx.moveTo(s * 0.28, s * 0.06);
      ctx.quadraticCurveTo(-s * 0.04, s * 0.2, -s * 0.38, s * 0.05);
      ctx.quadraticCurveTo(-s * 0.02, s * 0.08, s * 0.28, s * 0.06);
      ctx.closePath();
      ctx.fill();

      // Near wing (bright sunlit white/frost curved wing)
      ctx.fillStyle = "#f4f8ff";
      ctx.beginPath();
      ctx.moveTo(s * 0.16, s * 0.02);
      ctx.bezierCurveTo(
        s * 0.12, -s * (0.6 * flap + 0.2),
        -s * 0.24, -s * (0.98 * wrist + 0.12),
        -s * 0.96, -s * (0.82 * wrist + 0.05)
      );
      ctx.quadraticCurveTo(-s * 0.58, -s * (0.3 * wrist - 0.12), -s * 0.3, s * 0.11);
      ctx.closePath();
      ctx.fill();

      // Subtle cool rim shading on wing trailing edge
      ctx.fillStyle = "#95b2e0";
      ctx.beginPath();
      ctx.moveTo(-s * 0.3, s * 0.11);
      ctx.quadraticCurveTo(-s * 0.58, -s * (0.3 * wrist - 0.12), -s * 0.96, -s * (0.82 * wrist + 0.05));
      ctx.quadraticCurveTo(-s * 0.56, -s * (0.42 * wrist - 0.04), -s * 0.2, s * 0.05);
      ctx.closePath();
      ctx.fill();

      ctx.restore();
    }

    window.addEventListener("resize", resize);
    window.addEventListener("pointerdown", (e) => spawnFlock(e.clientX, e.clientY), { passive: true });

    resize();
    seedAmbient();

    function frame() {
      ctx.clearRect(0, 0, W, H);

      for (let i = ripples.length - 1; i >= 0; i--) {
        const rp = ripples[i];
        rp.r += rp.speed;
        const a = 1 - rp.r / rp.maxR;
        if (a <= 0) { ripples.splice(i, 1); continue; }
        ctx.strokeStyle = `rgba(148, 224, 255, ${(a * 0.42).toFixed(2)})`;
        ctx.lineWidth = 1.4;
        ctx.beginPath();
        ctx.arc(rp.x, rp.y, rp.r, 0, Math.PI * 2);
        ctx.stroke();
      }

      birds.sort((a, b) => a.z - b.z);
      for (let i = birds.length - 1; i >= 0; i--) {
        const b = birds[i];
        drawBird(b);
        if (!b.ambient && (b.life <= 0 || b.x < -100 || b.x > W + 100 || b.y < -100)) {
          birds.splice(i, 1);
        }
      }

      requestAnimationFrame(frame);
    }

    requestAnimationFrame(frame);
  }

  initSmooth3DBirds();
  initPreview();
  init3DTilt();
  initCopyHash();
  initReveal();
  loadLatestRelease();
})();
