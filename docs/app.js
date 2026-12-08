(() => {
  const SURFACES = [
    { key: "dark", label: "Dark" },
    { key: "oled", label: "OLED" },
    { key: "dusk", label: "Dusk" },
    { key: "light", label: "Light" },
  ];

  const PALETTES = [
    { key: "orchid", label: "Orchid" },
    { key: "emerald", label: "Emerald" },
    { key: "crimson", label: "Crimson" },
    { key: "ocean", label: "Ocean" },
  ];

  const root = document.documentElement;
  const surfaceBtn = document.getElementById("surfaceCycleBtn");
  const surfaceLabel = document.getElementById("surfaceLabel");
  const paletteBtn = document.getElementById("paletteCycleBtn");
  const paletteLabel = document.getElementById("paletteLabel");

  let surfaceIdx = Math.max(0, SURFACES.findIndex((s) => s.key === (localStorage.getItem("mozuku_surface") || "dark")));
  let paletteIdx = Math.max(0, PALETTES.findIndex((p) => p.key === (localStorage.getItem("mozuku_palette") || "orchid")));

  function applyTheme() {
    const s = SURFACES[surfaceIdx];
    const p = PALETTES[paletteIdx];
    root.setAttribute("data-surface", s.key);
    root.setAttribute("data-palette", p.key);
    if (surfaceLabel) surfaceLabel.textContent = s.label;
    if (paletteLabel) paletteLabel.textContent = p.label;
    localStorage.setItem("mozuku_surface", s.key);
    localStorage.setItem("mozuku_palette", p.key);
  }

  applyTheme();

  if (surfaceBtn) {
    surfaceBtn.addEventListener("click", () => {
      surfaceIdx = (surfaceIdx + 1) % SURFACES.length;
      applyTheme();
    });
  }

  if (paletteBtn) {
    paletteBtn.addEventListener("click", () => {
      paletteIdx = (paletteIdx + 1) % PALETTES.length;
      applyTheme();
    });
  }

  // Reveal on scroll with spring animation
  const reveals = document.querySelectorAll(".m3e-reveal");
  if ("IntersectionObserver" in window) {
    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add("visible");
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.08 }
    );
    reveals.forEach((el) => observer.observe(el));
  } else {
    reveals.forEach((el) => el.classList.add("visible"));
  }

  function applySocialCard(prefix, data) {
    if (!data) return;
    const link = document.getElementById(`${prefix}Link`);
    const pfp = document.getElementById(`${prefix}Pfp`);
    const name = document.getElementById(`${prefix}Name`);
    const handle = document.getElementById(`${prefix}Handle`);
    const status = document.getElementById(`${prefix}Status`);

    if (link && data.url) link.href = data.url;
    if (pfp && data.avatarUrl) pfp.src = data.avatarUrl;
    if (name && data.displayName) name.textContent = data.displayName;
    if (handle && data.handle) handle.textContent = data.handle;
    if (status && data.initialHandle && data.handle && data.initialHandle !== data.handle) {
      status.textContent = `Username updated (${data.initialHandle} → ${data.handle})`;
    }
  }

  async function refreshLiveTikTokProfile(prefix, currentData) {
    if (!currentData || !currentData.handle) return;
    const cleanHandle = currentData.handle.replace(/^@/, "");
    try {
      // 1. Live TikTok oEmbed query for display name & canonical unique_id check
      const oembedResp = await fetch(
        `https://www.tiktok.com/oembed?url=${encodeURIComponent(`https://www.tiktok.com/@${cleanHandle}`)}`
      );
      if (oembedResp.ok) {
        const oembed = await oembedResp.json();
        if (oembed.author_name) {
          const nameEl = document.getElementById(`${prefix}Name`);
          if (nameEl) nameEl.textContent = oembed.author_name;
        }
        if (oembed.author_unique_id) {
          const liveHandle = `@${oembed.author_unique_id}`;
          const handleEl = document.getElementById(`${prefix}Handle`);
          const linkEl = document.getElementById(`${prefix}Link`);
          if (handleEl) handleEl.textContent = liveHandle;
          if (linkEl) linkEl.href = `https://www.tiktok.com/${liveHandle}`;
        }
      }
    } catch (_) {
      // Silent fallback to server-synced docs/data/socials.json
    }

    try {
      // 2. Public CORS-safe TikTok profile avatar & live rename check via tikwm public endpoint
      const infoResp = await fetch(
        `https://www.tikwm.com/api/user/info?unique_id=${encodeURIComponent(cleanHandle)}`
      );
      if (infoResp.ok) {
        const payload = await infoResp.json();
        const user = payload && payload.data && payload.data.user;
        if (user) {
          const updatedHandle = user.uniqueId ? `@${user.uniqueId}` : currentData.handle;
          applySocialCard(prefix, {
            initialHandle: currentData.initialHandle || currentData.handle,
            handle: updatedHandle,
            displayName: user.nickname || currentData.displayName,
            avatarUrl: user.avatarLarger || user.avatarMedium || currentData.avatarUrl,
            url: `https://www.tiktok.com/${updatedHandle}`,
          });
          const statusEl = document.getElementById(`${prefix}Status`);
          if (statusEl && updatedHandle === (currentData.initialHandle || currentData.handle)) {
            statusEl.textContent = "Live synced • PFP & handle verified";
          }
        }
      }
    } catch (_) {
      // Uses pre-synced avatar & handle from docs/data/socials.json
    }
  }

  async function hydrateFromRepoAndLiveApis() {
    try {
      const res = await fetch("data/socials.json", { cache: "no-store" });
      if (res.ok) {
        const socials = await res.json();
        if (socials.developer && socials.developer.avatarUrl) {
          const devAvatar = document.getElementById("devAvatar");
          if (devAvatar) devAvatar.src = socials.developer.avatarUrl;
        }
        applySocialCard("tiktokMain", socials.tiktokMain);
        applySocialCard("tiktokAlt", socials.tiktokAlt);
        applySocialCard("youtubeMain", socials.youtubeMain);

        if (socials.updatedAt) {
          const updatedEl = document.getElementById("lastUpdatedAt");
          if (updatedEl) updatedEl.textContent = socials.updatedAt.slice(0, 10);
        }

        // Kick off live client-side refresh for both TikTok accounts
        refreshLiveTikTokProfile("tiktokMain", socials.tiktokMain);
        refreshLiveTikTokProfile("tiktokAlt", socials.tiktokAlt);
      }
    } catch (_) {}

    // Live GitHub Developer + Repo + Latest Release lookup
    try {
      const [userRes, repoRes, relRes] = await Promise.all([
        fetch("https://api.github.com/users/secretoplatatito-wq"),
        fetch("https://api.github.com/repos/secretoplatatito-wq/Mozuku"),
        fetch("https://api.github.com/repos/secretoplatatito-wq/Mozuku/releases/latest"),
      ]);

      if (userRes.ok) {
        const user = await userRes.json();
        const ghPfp = document.getElementById("githubUserPfp");
        const devAvatar = document.getElementById("devAvatar");
        const ghStats = document.getElementById("githubUserStats");
        if (ghPfp && user.avatar_url) ghPfp.src = user.avatar_url;
        if (devAvatar && user.avatar_url) devAvatar.src = user.avatar_url;
        if (ghStats) {
          ghStats.textContent = `${user.public_repos ?? 0} public repos • ${user.followers ?? 0} followers`;
        }
      }

      if (repoRes.ok) {
        const repo = await repoRes.json();
        const starsEl = document.getElementById("repoStars");
        if (starsEl) {
          starsEl.textContent = `${repo.stargazers_count ?? 0} ★ / ${repo.forks_count ?? 0} ⑂`;
        }
      }

      if (relRes.ok) {
        const rel = await relRes.json();
        const tagEl = document.getElementById("repoLatestTag");
        const relBtn = document.getElementById("latestReleaseBtn");
        const relLabel = document.getElementById("latestReleaseLabel");
        const apkLink = document.getElementById("repoReleaseApkLink");
        const apkAsset = (rel.assets || []).find((a) => a.name && a.name.endsWith(".apk"));
        const targetUrl = (apkAsset && apkAsset.browser_download_url) || rel.html_url;
        if (tagEl && rel.tag_name) tagEl.textContent = rel.tag_name;
        if (relLabel && rel.tag_name) relLabel.textContent = `Download ${rel.tag_name} APK`;
        if (relBtn && targetUrl) relBtn.href = targetUrl;
        if (apkLink && targetUrl) apkLink.href = targetUrl;
      } else {
        const tagEl = document.getElementById("repoLatestTag");
        if (tagEl) tagEl.textContent = "Latest CI Build";
      }
    } catch (_) {}
  }

  hydrateFromRepoAndLiveApis();
})();
