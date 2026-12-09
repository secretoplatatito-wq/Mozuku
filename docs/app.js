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

  function parseSemver(tag) {
    const nums = String(tag || "").match(/\d+/g);
    return nums ? nums.map((n) => parseInt(n, 10)) : [0];
  }

  function compareSemver(aTag, bTag) {
    const a = parseSemver(aTag);
    const b = parseSemver(bTag);
    const len = Math.max(a.length, b.length);
    for (let i = 0; i < len; i++) {
      const av = a[i] || 0;
      const bv = b[i] || 0;
      if (av !== bv) return av - bv;
    }
    return 0;
  }

  function formatBytesMb(bytes) {
    if (!bytes || bytes <= 0) return "";
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  function toReleaseCandidate(raw) {
    if (!raw || raw.draft) return null;
    if (raw.tag_name) {
      const apkAsset = (raw.assets || []).find(
        (a) => a && a.name && a.name.toLowerCase().endsWith(".apk")
      );
      return {
        tag: raw.tag_name,
        name: raw.name || `Mozuku ${raw.tag_name}`,
        apkName: (apkAsset && apkAsset.name) || "",
        apkUrl: (apkAsset && apkAsset.browser_download_url) || raw.html_url,
        apkSize: apkAsset ? formatBytesMb(apkAsset.size) : "",
        hasApk: Boolean(apkAsset && apkAsset.browser_download_url),
        releaseUrl: raw.html_url || "https://github.com/secretoplatatito-wq/Mozuku/releases/latest",
        publishedAt: raw.published_at || raw.created_at || "",
      };
    }
    if (raw.tag) {
      return {
        tag: raw.tag,
        name: raw.name || `Mozuku ${raw.tag}`,
        apkName: raw.apkName || "",
        apkUrl: raw.apkUrl || raw.releaseUrl,
        apkSize: raw.apkSize || "",
        hasApk: Boolean(raw.apkUrl && raw.apkUrl.toLowerCase().endsWith(".apk")),
        releaseUrl: raw.releaseUrl || "https://github.com/secretoplatatito-wq/Mozuku/releases/latest",
        publishedAt: raw.publishedAt || "",
      };
    }
    return null;
  }

  function pickNewestRelease(candidates) {
    const valid = candidates.map(toReleaseCandidate).filter(Boolean);
    if (!valid.length) return null;
    valid.sort((a, b) => {
      if (a.hasApk !== b.hasApk) return (b.hasApk ? 1 : 0) - (a.hasApk ? 1 : 0);
      const cmp = compareSemver(b.tag, a.tag);
      if (cmp !== 0) return cmp;
      return String(b.publishedAt || "").localeCompare(String(a.publishedAt || ""));
    });
    return valid[0];
  }

  function applyLatestReleaseToDom(rel) {
    if (!rel) return;
    const tagEl = document.getElementById("repoLatestTag");
    const relBtn = document.getElementById("latestReleaseBtn");
    const relLabel = document.getElementById("latestReleaseLabel");
    const apkLink = document.getElementById("repoReleaseApkLink");
    const metaEl = document.getElementById("latestApkMeta");

    const sizePart = rel.apkSize ? ` (${rel.apkSize})` : "";
    const dlUrl = rel.apkUrl || rel.releaseUrl;

    if (tagEl && rel.tag) tagEl.textContent = rel.tag;
    if (relLabel && rel.tag) {
      relLabel.textContent = `Download ${rel.tag} APK${sizePart}`;
    }
    if (relBtn && dlUrl) relBtn.href = dlUrl;
    if (apkLink && dlUrl) {
      apkLink.href = dlUrl;
      if (rel.tag) apkLink.textContent = `Download ${rel.tag} APK`;
    }
    if (metaEl) {
      const dateStr = rel.publishedAt ? rel.publishedAt.slice(0, 10) : "Auto-synced";
      const filePart = rel.apkName ? `${rel.apkName} • ` : "";
      metaEl.textContent = `Newest build detected: ${rel.tag} (${filePart}${dateStr})`;
    }
  }

  async function hydrateFromRepoAndLiveApis(forceFresh = false) {
    const releaseCandidates = [];
    const cacheBust = forceFresh ? `&_=${Date.now()}` : "";

    try {
      const res = await fetch(`data/socials.json?v=${Date.now()}`, { cache: "no-store" });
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

        if (socials.latestRelease) {
          releaseCandidates.push(socials.latestRelease);
          applyLatestReleaseToDom(pickNewestRelease(releaseCandidates));
        }

        // Kick off live client-side refresh for both TikTok accounts
        refreshLiveTikTokProfile("tiktokMain", socials.tiktokMain);
        refreshLiveTikTokProfile("tiktokAlt", socials.tiktokAlt);
      }
    } catch (_) {}

    // Live GitHub Developer + Repo + All Releases + Latest Release lookup (no-store)
    try {
      const fetchOpts = { cache: "no-store" };
      const [userRes, repoRes, relListRes, relLatestRes] = await Promise.all([
        fetch("https://api.github.com/users/secretoplatatito-wq", fetchOpts),
        fetch("https://api.github.com/repos/secretoplatatito-wq/Mozuku", fetchOpts),
        fetch(`https://api.github.com/repos/secretoplatatito-wq/Mozuku/releases?per_page=30${cacheBust}`, fetchOpts),
        fetch(`https://api.github.com/repos/secretoplatatito-wq/Mozuku/releases/latest${forceFresh ? `?t=${Date.now()}` : ""}`, fetchOpts),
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

      if (relListRes.ok) {
        const list = await relListRes.json();
        if (Array.isArray(list)) {
          list.forEach((item) => releaseCandidates.push(item));
        }
      }

      if (relLatestRes.ok) {
        const latest = await relLatestRes.json();
        if (latest) releaseCandidates.push(latest);
      }

      const newest = pickNewestRelease(releaseCandidates);
      if (newest) {
        applyLatestReleaseToDom(newest);
      } else {
        const tagEl = document.getElementById("repoLatestTag");
        if (tagEl) tagEl.textContent = "Releases Page";
      }
    } catch (_) {
      const newest = pickNewestRelease(releaseCandidates);
      if (newest) applyLatestReleaseToDom(newest);
    }
  }

  const refreshBtn = document.getElementById("refreshReleaseBtn");
  if (refreshBtn) {
    refreshBtn.addEventListener("click", async () => {
      refreshBtn.textContent = "Checking...";
      refreshBtn.disabled = true;
      await hydrateFromRepoAndLiveApis(true);
      refreshBtn.textContent = "Synced ✓";
      refreshBtn.disabled = false;
      setTimeout(() => {
        refreshBtn.textContent = "Check Newest APK";
      }, 2200);
    });
  }

  hydrateFromRepoAndLiveApis(false);
})();
