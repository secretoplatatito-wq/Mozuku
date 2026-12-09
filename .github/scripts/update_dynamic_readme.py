#!/usr/bin/env python3
"""
Mozuku Dynamic README, Social Sync & Procedural SVG Visual Engine
- Syncs TikTok (@yuani.nani, @retroplasm1), YouTube (@yuangames77epic), and GitHub stats
- Computes git commit streak, recent commits, Kotlin source stats & latest APK release
- Procedurally generates Trailhead-style banner, Streak wave card, Bonsai growth SVG,
  Typing SVG, and Architecture diagram inside docs/ and docs/assets/
- Updates dynamic README.md sections cleanly between marker comments
"""

import datetime
import glob
import hashlib
import html
import json
import math
import os
import random
import re
import subprocess
import urllib.parse
import urllib.request

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SOCIALS_PATH = os.path.join(ROOT, "docs", "data", "socials.json")
README_PATH = os.path.join(ROOT, "README.md")
DOCS_DIR = os.path.join(ROOT, "docs")
ASSETS_DIR = os.path.join(DOCS_DIR, "assets")

OWNER = "secretoplatatito-wq"
REPO = "Mozuku"
UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/132.0.0.0 Safari/537.36"
)


def sh(cmd):
    try:
        return subprocess.check_output(cmd, shell=True, cwd=ROOT, text=True, stderr=subprocess.DEVNULL).strip()
    except Exception:
        return ""


def fetch_text(url, headers=None, timeout=12):
    hdrs = {"User-Agent": UA, "Accept-Language": "en-US,en;q=0.9"}
    if headers:
        hdrs.update(headers)
    req = urllib.request.Request(url, headers=hdrs)
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.geturl(), resp.read().decode("utf-8", errors="replace")


def gh_api(path):
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""
    hdrs = {"Accept": "application/vnd.github+json", "User-Agent": "Mozuku-Dynamic-README"}
    if token:
        hdrs["Authorization"] = f"Bearer {token}"
    try:
        _, body = fetch_text(f"https://api.github.com/{path.lstrip('/')}", headers=hdrs, timeout=12)
        return json.loads(body)
    except Exception:
        return None


def esc(text):
    return html.escape(str(text), quote=True)


def sync_socials():
    if not os.path.exists(SOCIALS_PATH):
        return {}
    with open(SOCIALS_PATH, "r", encoding="utf-8") as f:
        data = json.load(f)

    def sync_tiktok(entry, fallback_url):
        current_url = entry.get("url", fallback_url)
        handle = entry.get("handle", "")
        try:
            final_url, html_doc = fetch_text(current_url)
            m_handle = re.search(r"/@([A-Za-z0-9._-]+)", final_url)
            if not m_handle:
                m_handle = re.search(
                    r'<link[^>]+rel=["\']canonical["\'][^>]+href=["\'][^"\']*/@([A-Za-z0-9._-]+)',
                    html_doc,
                )
            if m_handle:
                handle = "@" + m_handle.group(1)
                entry["handle"] = handle
                entry["url"] = f"https://www.tiktok.com/{handle}"

            m_nick = re.search(r'"nickname"\s*:\s*"([^"]+)"', html_doc)
            if m_nick:
                entry["displayName"] = json.loads(f'"{m_nick.group(1)}"')

            m_avatar = (
                re.search(r'"avatarLarger"\s*:\s*"([^"]+)"', html_doc)
                or re.search(r'<meta[^>]+property=["\']og:image["\'][^>]+content=["\']([^"\']+)', html_doc)
            )
            if m_avatar:
                avatar = (
                    m_avatar.group(1)
                    .replace("\\u002F", "/")
                    .replace("\\u0026", "&")
                    .replace("&amp;", "&")
                )
                if avatar.startswith("http"):
                    entry["avatarUrl"] = avatar
        except Exception as e:
            print(f"[social-sync] TikTok HTML note for {handle}: {e}")

        try:
            clean_url = f"https://www.tiktok.com/{entry['handle']}"
            oembed_url = "https://www.tiktok.com/oembed?url=" + urllib.parse.quote(clean_url, safe="")
            _, body = fetch_text(oembed_url)
            parsed = json.loads(body)
            if parsed.get("author_name"):
                entry["displayName"] = parsed["author_name"]
            if parsed.get("author_unique_id"):
                uid = parsed["author_unique_id"]
                entry["handle"] = f"@{uid}"
                entry["url"] = f"https://www.tiktok.com/@{uid}"
        except Exception as e:
            print(f"[social-sync] TikTok oEmbed note for {handle}: {e}")

        entry["lastVerified"] = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")

    if "tiktokMain" in data:
        sync_tiktok(data["tiktokMain"], "https://www.tiktok.com/@yuani.nani")
    if "tiktokAlt" in data:
        sync_tiktok(data["tiktokAlt"], "https://www.tiktok.com/@retroplasm1")

    gh_user = gh_api(f"users/{OWNER}")
    if isinstance(gh_user, dict) and gh_user.get("avatar_url"):
        data.setdefault("developer", {})["avatarUrl"] = gh_user["avatar_url"]

    try:
        _, yt_html = fetch_text("https://www.youtube.com/@yuangames77epic")
        m_yt_img = re.search(r'<meta[^>]+property=["\']og:image["\'][^>]+content=["\']([^"\']+)', yt_html)
        if m_yt_img:
            data.setdefault("youtubeMain", {})["avatarUrl"] = m_yt_img.group(1)
        m_yt_title = re.search(r'<meta[^>]+property=["\']og:title["\'][^>]+content=["\']([^"\']+)', yt_html)
        if m_yt_title:
            data.setdefault("youtubeMain", {})["displayName"] = m_yt_title.group(1)
    except Exception as e:
        print(f"[social-sync] YouTube note: {e}")

    data["updatedAt"] = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    with open(SOCIALS_PATH, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")
    return data


def parse_semver_tuple(tag_name):
    nums = [int(x) for x in re.findall(r"\d+", str(tag_name or ""))]
    return tuple(nums) if nums else (0,)


def extract_apk_asset(rel):
    for asset in rel.get("assets", []) or []:
        name = asset.get("name", "")
        if name.lower().endswith(".apk"):
            sz = int(asset.get("size", 0) or 0)
            return {
                "apk_url": asset.get("browser_download_url") or rel.get("html_url"),
                "apk_name": name,
                "apk_size": f"{sz / (1024 * 1024):.1f} MB" if sz > 0 else "Signed Release",
            }
    return None


def update_socials_latest_release(socials, metrics):
    if not isinstance(socials, dict) or not metrics.get("release_fetched"):
        return socials
    socials["latestRelease"] = {
        "tag": metrics["latest_tag"],
        "name": metrics.get("latest_name") or f"Mozuku {metrics['latest_tag']}",
        "apkName": metrics["latest_apk_name"],
        "apkUrl": metrics["latest_apk_url"],
        "apkSize": metrics["latest_apk_size"],
        "releaseUrl": metrics.get("latest_release_url", f"https://github.com/{OWNER}/{REPO}/releases/latest"),
        "publishedAt": metrics.get("latest_published_at", ""),
    }
    with open(SOCIALS_PATH, "w", encoding="utf-8") as f:
        json.dump(socials, f, indent=2, ensure_ascii=False)
        f.write("\n")
    return socials


def compute_git_streaks(dates):
    if not dates:
        return 1, 1, 1
    unique_days = sorted({datetime.date.fromisoformat(d) for d in dates})
    longest = 1
    run = 1
    for i in range(1, len(unique_days)):
        if (unique_days[i] - unique_days[i - 1]).days == 1:
            run += 1
            longest = max(longest, run)
        else:
            run = 1
    today = datetime.date.today()
    last_day = unique_days[-1]
    current = run if (today - last_day).days <= 2 else 1
    return current, longest, len(unique_days)


def collect_metrics(socials=None):
    kt_files = glob.glob(os.path.join(ROOT, "app", "src", "main", "java", "**", "*.kt"), recursive=True)
    test_files = glob.glob(os.path.join(ROOT, "app", "src", "test", "**", "*.kt"), recursive=True)
    res_files = glob.glob(os.path.join(ROOT, "app", "src", "main", "res", "**", "*.*"), recursive=True)

    loc = 0
    for path in kt_files:
        try:
            with open(path, "r", encoding="utf-8", errors="ignore") as f:
                loc += sum(1 for _ in f)
        except Exception:
            pass

    # Local git logs first
    raw_dates = [d for d in sh("git log --pretty=format:%ad --date=short").splitlines() if re.match(r"^\d{4}-\d{2}-\d{2}$", d)]
    local_count = int(sh("git rev-list --count HEAD") or "1")
    recent_commits = []
    for line in sh("git log -n 5 --pretty=format:'%h|%an|%ad|%s' --date=short").splitlines():
        parts = line.split("|", 3)
        if len(parts) == 4:
            recent_commits.append({"sha": parts[0], "author": parts[1], "date": parts[2], "message": parts[3]})

    # Live GitHub API metrics (handles shallow clones and pulls live stars/releases!)
    repo_info = gh_api(f"repos/{OWNER}/{REPO}") or {}
    stars = int(repo_info.get("stargazers_count", 0) or 0)
    forks = int(repo_info.get("forks_count", 0) or 0)
    open_issues = int(repo_info.get("open_issues_count", 0) or 0)

    gh_commits = gh_api(f"repos/{OWNER}/{REPO}/commits?per_page=40")
    if isinstance(gh_commits, list) and gh_commits:
        api_dates = []
        api_recent = []
        for item in gh_commits:
            c = item.get("commit", {})
            d = (c.get("author") or {}).get("date", "")[:10]
            if re.match(r"^\d{4}-\d{2}-\d{2}$", d):
                api_dates.append(d)
            if len(api_recent) < 5:
                api_recent.append({
                    "sha": item.get("sha", "")[:7],
                    "author": (c.get("author") or {}).get("name", OWNER),
                    "date": d or datetime.date.today().isoformat(),
                    "message": c.get("message", "").splitlines()[0][:72],
                })
        if len(api_dates) >= len(raw_dates):
            raw_dates = api_dates
        if len(gh_commits) > local_count:
            local_count = len(gh_commits)
        if len(recent_commits) < 2 and api_recent:
            recent_commits = api_recent

    releases_list = gh_api(f"repos/{OWNER}/{REPO}/releases?per_page=50")
    latest_single = gh_api(f"repos/{OWNER}/{REPO}/releases/latest")

    merged_releases = {}
    if isinstance(releases_list, list):
        for rel in releases_list:
            if isinstance(rel, dict) and not rel.get("draft"):
                tag = rel.get("tag_name") or str(rel.get("id", ""))
                if tag:
                    merged_releases[tag] = rel
    if isinstance(latest_single, dict) and not latest_single.get("draft") and latest_single.get("tag_name"):
        merged_releases.setdefault(latest_single["tag_name"], latest_single)

    sorted_releases = sorted(
        merged_releases.values(),
        key=lambda r: (
            1 if extract_apk_asset(r) else 0,
            parse_semver_tuple(r.get("tag_name")),
            r.get("published_at") or r.get("created_at") or "",
        ),
        reverse=True,
    )

    existing_rel = socials.get("latestRelease", {}) if isinstance(socials, dict) else {}
    release_fetched = bool(sorted_releases)
    release_count = len(sorted_releases) if sorted_releases else 1
    latest_tag = existing_rel.get("tag") or "Latest"
    latest_name = existing_rel.get("name") or "Mozuku Release"
    latest_apk_url = existing_rel.get("apkUrl") or f"https://github.com/{OWNER}/{REPO}/releases/latest"
    latest_apk_name = existing_rel.get("apkName") or "Mozuku Release APK"
    latest_apk_size = existing_rel.get("apkSize") or "Signed Release"
    latest_release_url = existing_rel.get("releaseUrl") or f"https://github.com/{OWNER}/{REPO}/releases/latest"
    latest_published_at = existing_rel.get("publishedAt") or ""
    recent_releases = []

    if sorted_releases:
        top = sorted_releases[0]
        latest_tag = top.get("tag_name") or latest_tag
        latest_name = top.get("name") or f"Mozuku {latest_tag}"
        latest_release_url = top.get("html_url") or latest_release_url
        latest_published_at = top.get("published_at") or top.get("created_at") or ""
        apk_info = extract_apk_asset(top)
        if apk_info:
            latest_apk_url = apk_info["apk_url"]
            latest_apk_name = apk_info["apk_name"]
            latest_apk_size = apk_info["apk_size"]
        else:
            latest_apk_url = latest_release_url

        for r in sorted_releases[:5]:
            r_tag = r.get("tag_name") or "release"
            r_date = (r.get("published_at") or r.get("created_at") or "")[:10]
            r_apk = extract_apk_asset(r)
            recent_releases.append({
                "tag": r_tag,
                "date": r_date or "recent",
                "apk_name": r_apk["apk_name"] if r_apk else r_tag,
                "apk_url": r_apk["apk_url"] if r_apk else (r.get("html_url") or latest_release_url),
                "apk_size": r_apk["apk_size"] if r_apk else "Release Page",
                "release_url": r.get("html_url") or latest_release_url,
            })

    current_streak, longest_streak, active_days = compute_git_streaks(raw_dates)
    now_utc = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d %H:%M UTC")

    return {
        "kt_files": len(kt_files),
        "test_files": len(test_files),
        "res_files": len(res_files),
        "loc": loc,
        "commits": max(local_count, len(raw_dates), 1),
        "current_streak": current_streak,
        "longest_streak": longest_streak,
        "active_days": active_days,
        "stars": stars,
        "forks": forks,
        "open_issues": open_issues,
        "release_fetched": release_fetched,
        "release_count": max(release_count, 1),
        "latest_tag": latest_tag,
        "latest_name": latest_name,
        "latest_apk_url": latest_apk_url,
        "latest_apk_name": latest_apk_name,
        "latest_apk_size": latest_apk_size,
        "latest_release_url": latest_release_url,
        "latest_published_at": latest_published_at,
        "recent_releases": recent_releases,
        "recent_commits": recent_commits,
        "now_utc": now_utc,
    }


def write_banner_svg(metrics):
    os.makedirs(DOCS_DIR, exist_ok=True)
    path = os.path.join(DOCS_DIR, "mozuku-banner.svg")
    tag = esc(metrics["latest_tag"])
    commits = metrics["commits"]
    kt_files = metrics["kt_files"]

    svg = f"""<svg xmlns="http://www.w3.org/2000/svg" width="960" height="300" viewBox="0 0 960 300" fill="none">
  <defs>
    <linearGradient id="skyGrad" x1="0" y1="0" x2="960" y2="300" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#141122"/>
      <stop offset="50%" stop-color="#1A1530"/>
      <stop offset="100%" stop-color="#0E1726"/>
    </linearGradient>
    <linearGradient id="emblemGrad" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0%" stop-color="#F0ABFC"/>
      <stop offset="50%" stop-color="#C084FC"/>
      <stop offset="100%" stop-color="#38BDF8"/>
    </linearGradient>
    <linearGradient id="ridgeBack" x1="0" y1="0" x2="1" y2="0">
      <stop offset="0%" stop-color="#3B1D5E" stop-opacity="0.65"/>
      <stop offset="100%" stop-color="#134E4A" stop-opacity="0.6"/>
    </linearGradient>
    <linearGradient id="ridgeFront" x1="0" y1="0" x2="1" y2="0">
      <stop offset="0%" stop-color="#581C87" stop-opacity="0.5"/>
      <stop offset="50%" stop-color="#312E81" stop-opacity="0.45"/>
      <stop offset="100%" stop-color="#0F766E" stop-opacity="0.5"/>
    </linearGradient>
    <clipPath id="bannerClip">
      <rect x="0" y="0" width="960" height="300" rx="34"/>
    </clipPath>
  </defs>

  <g clip-path="url(#bannerClip)">
    <rect width="960" height="300" fill="url(#skyGrad)"/>

    <!-- Glowing atmospheric nebula orbs -->
    <circle cx="860" cy="48" r="120" fill="#7E22CE" opacity="0.24"/>
    <circle cx="140" cy="40" r="95" fill="#0EA5E9" opacity="0.16"/>
    <circle cx="670" cy="240" r="110" fill="#10B981" opacity="0.14"/>

    <!-- Twinkling starfield dots -->
    <g fill="#E9D5FF">
      <circle cx="64" cy="44" r="2" opacity="0.7"><animate attributeName="opacity" values="0.2;0.9;0.2" dur="3.4s" repeatCount="indefinite"/></circle>
      <circle cx="290" cy="30" r="1.5" opacity="0.5"><animate attributeName="opacity" values="0.9;0.25;0.9" dur="4.1s" repeatCount="indefinite"/></circle>
      <circle cx="520" cy="42" r="2" opacity="0.6"><animate attributeName="opacity" values="0.3;0.85;0.3" dur="2.9s" repeatCount="indefinite"/></circle>
      <circle cx="715" cy="36" r="1.8" opacity="0.7"><animate attributeName="opacity" values="0.8;0.2;0.8" dur="3.8s" repeatCount="indefinite"/></circle>
      <circle cx="885" cy="112" r="2.2" opacity="0.6"><animate attributeName="opacity" values="0.25;0.95;0.25" dur="3.2s" repeatCount="indefinite"/></circle>
    </g>

    <!-- Trailhead-inspired layered alpine horizon & telemetry trail -->
    <path d="M0,252 L95,212 L190,238 L315,196 L435,232 L560,192 L690,224 L825,180 L960,218 L960,300 L0,300 Z" fill="url(#ridgeBack)"/>
    <path d="M0,268 Q160,226 320,258 T640,248 T960,254 L960,300 L0,300 Z" fill="url(#ridgeFront)"/>
    <path d="M220,295 C340,265 440,256 590,268 C730,278 830,235 940,236" stroke="#38BDF8" stroke-width="2" stroke-dasharray="6 6" opacity="0.55" fill="none"/>

    <!-- Animated Scalloped Expressive Emblem -->
    <g transform="translate(128, 138)">
      <circle r="76" fill="#C084FC" opacity="0.12">
        <animate attributeName="r" values="72;80;72" dur="4.2s" repeatCount="indefinite"/>
      </circle>
      <g>
        <animateTransform attributeName="transform" type="rotate" from="0 0 0" to="360 0 0" dur="36s" repeatCount="indefinite"/>
        <path d="M0,-64 C14,-64 20,-52 32,-56 C44,-60 54,-48 52,-35 C50,-22 64,-16 64,-2 C64,12 52,18 56,31 C60,44 47,56 34,53 C21,50 14,64 0,64 C-14,64 -21,50 -34,53 C-47,56 -60,44 -56,31 C-52,18 -64,12 -64,-2 C-64,-16 -50,-22 -52,-35 C-54,-48 -44,-60 -32,-56 C-20,-52 -14,-64 0,-64 Z" fill="url(#emblemGrad)"/>
      </g>
      <polygon points="0,-30 22,4 -22,4" fill="#FFFFFF" opacity="0.96"/>
      <circle cx="-15" cy="21" r="12" fill="#FFFFFF" opacity="0.96"/>
      <rect x="4" y="10" width="22" height="22" rx="6" fill="#FFFFFF" opacity="0.96"/>
    </g>

    <!-- Eyebrow & Display Title -->
    <text x="234" y="76" fill="#C4B5FD" font-family="system-ui, -apple-system, Segoe UI, Roboto, sans-serif" font-size="13" font-weight="700" letter-spacing="3.2">
      SHIZUKU FORK · ANDROID 17 &amp; HONOR MAGICOS 11
    </text>

    <text x="234" y="132" fill="#F8FAFC" font-family="system-ui, -apple-system, Segoe UI, Roboto, sans-serif" font-size="56" font-weight="800" letter-spacing="-1.2">
      Mozuku
    </text>

    <rect x="456" y="96" width="128" height="28" rx="14" fill="#2E1065" stroke="#A855F7" stroke-width="1"/>
    <text x="520" y="114" text-anchor="middle" fill="#F3E8FF" font-family="ui-monospace, SFMono-Regular, Menlo, monospace" font-size="12.5" font-weight="700">
      {tag}
    </text>

    <text x="234" y="166" fill="#CBD5E1" font-family="system-ui, -apple-system, Segoe UI, Roboto, sans-serif" font-size="17" font-weight="400">
      Guided Wireless ADB · Scoped UID-2000 Binder · Material 3 Expressive Studio
    </text>

    <!-- Trailhead-style live telemetry badges -->
    <g transform="translate(234, 188)">
      <rect x="0" y="0" width="132" height="32" rx="16" fill="#581C87" opacity="0.9"/>
      <text x="66" y="21" text-anchor="middle" fill="#F5D0FE" font-family="system-ui, -apple-system, Segoe UI, Roboto, sans-serif" font-size="12.5" font-weight="700">3-Step Auth Gate</text>

      <rect x="142" y="0" width="132" height="32" rx="16" fill="#064E3B" opacity="0.92"/>
      <text x="208" y="21" text-anchor="middle" fill="#A7F3D0" font-family="system-ui, -apple-system, Segoe UI, Roboto, sans-serif" font-size="12.5" font-weight="700">{kt_files} Kotlin Files</text>

      <rect x="284" y="0" width="124" height="32" rx="16" fill="#0C4A6E" opacity="0.92"/>
      <text x="346" y="21" text-anchor="middle" fill="#BAE6FD" font-family="system-ui, -apple-system, Segoe UI, Roboto, sans-serif" font-size="12.5" font-weight="700">{commits} Commits</text>

      <rect x="418" y="0" width="128" height="32" rx="16" fill="#4C1D95" opacity="0.92"/>
      <text x="482" y="21" text-anchor="middle" fill="#DDD6FE" font-family="system-ui, -apple-system, Segoe UI, Roboto, sans-serif" font-size="12.5" font-weight="700">Zero Trackers</text>

      <rect x="556" y="0" width="126" height="32" rx="16" fill="#701A75" opacity="0.92"/>
      <text x="619" y="21" text-anchor="middle" fill="#FAE8FF" font-family="system-ui, -apple-system, Segoe UI, Roboto, sans-serif" font-size="12.5" font-weight="700">14 Theme Palettes</text>
    </g>
  </g>
</svg>
"""
    with open(path, "w", encoding="utf-8") as f:
        f.write(svg)


def write_typing_svg():
    os.makedirs(ASSETS_DIR, exist_ok=True)
    path = os.path.join(ASSETS_DIR, "mozuku-typing.svg")
    lines = [
        "Android 17 &amp; Honor MagicOS 11 Hardened Bridge",
        "Material 3 Expressive · 14 Palettes · Live Theme Studio",
        "UID-2000 Scoped Binder · 15s Watchdog · Quick Tile",
        "Service Doctor · Logcat Exporter · Audio-Fixed SFX",
        "Crafted by Yuan (@secretoplatatito-wq / Yuangames77)",
    ]
    total_dur = 15
    items = []
    for idx, line in enumerate(lines):
        t0 = idx / len(lines)
        t1 = (idx + 0.06) / len(lines)
        t2 = (idx + 0.88) / len(lines)
        t3 = min(0.999, (idx + 0.96) / len(lines))
        key_times = f"0;{t0:.3f};{t1:.3f};{t2:.3f};{t3:.3f};1"
        values = "0;0;1;1;0;0"
        if idx == 0:
            key_times = f"0;{t2:.3f};{t3:.3f};1"
            values = "1;1;0;0"
        items.append(
            f'<text x="380" y="33" text-anchor="middle" fill="#E9D5FF" '
            f'font-family="ui-monospace, SFMono-Regular, Menlo, Consolas, monospace" '
            f'font-size="16" font-weight="600" opacity="0">'
            f'{line}'
            f'<animate attributeName="opacity" values="{values}" keyTimes="{key_times}" '
            f'dur="{total_dur}s" repeatCount="indefinite"/>'
            f'</text>'
        )

    svg = f"""<svg xmlns="http://www.w3.org/2000/svg" width="760" height="52" viewBox="0 0 760 52" fill="none">
  <rect x="1" y="1" width="758" height="50" rx="25" fill="#171326" stroke="#4C1D95" stroke-width="1.2"/>
  {"".join(items)}
</svg>
"""
    with open(path, "w", encoding="utf-8") as f:
        f.write(svg)


def write_streak_card_svg(metrics):
    os.makedirs(ASSETS_DIR, exist_ok=True)
    path = os.path.join(ASSETS_DIR, "mozuku-streak-card.svg")
    svg = f"""<svg xmlns="http://www.w3.org/2000/svg" width="840" height="250" viewBox="0 0 840 250" fill="none">
  <defs>
    <linearGradient id="streakBg" x1="0" y1="0" x2="840" y2="250" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#131020"/>
      <stop offset="50%" stop-color="#1B1633"/>
      <stop offset="100%" stop-color="#0D192B"/>
    </linearGradient>
    <linearGradient id="ringGrad" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0%" stop-color="#F472B6"/>
      <stop offset="50%" stop-color="#A855F7"/>
      <stop offset="100%" stop-color="#38BDF8"/>
    </linearGradient>
    <clipPath id="streakClip">
      <rect x="0" y="0" width="840" height="250" rx="26"/>
    </clipPath>
  </defs>

  <g clip-path="url(#streakClip)">
    <rect width="840" height="250" fill="url(#streakBg)"/>
    <rect x="0.75" y="0.75" width="838.5" height="248.5" rx="25.5" stroke="#4C1D95" stroke-opacity="0.7" stroke-width="1.5"/>

    <!-- Top header bar -->
    <circle cx="42" cy="34" r="14" fill="#3B0764" stroke="#C084FC" stroke-width="1.5"/>
    <text x="42" y="39" text-anchor="middle" fill="#F5D0FE" font-family="system-ui, sans-serif" font-size="13" font-weight="800">M</text>
    <text x="66" y="38" fill="#F8FAFC" font-family="system-ui, -apple-system, sans-serif" font-size="15" font-weight="700">
      Mozuku Build Streak &amp; Repository Pulse
    </text>
    <text x="812" y="38" text-anchor="end" fill="#94A3B8" font-family="ui-monospace, monospace" font-size="12">
      @{esc(OWNER)}/{esc(REPO)} · Updated {esc(metrics["now_utc"])}
    </text>
    <line x1="28" y1="56" x2="812" y2="56" stroke="#312E81" stroke-opacity="0.6"/>

    <!-- Left Stat: Current Streak -->
    <g transform="translate(150, 126)">
      <text x="0" y="-26" text-anchor="middle" fill="#F472B6" font-family="system-ui, sans-serif" font-size="13" font-weight="700" letter-spacing="1.2">CURRENT STREAK</text>
      <text x="0" y="14" text-anchor="middle" fill="#FFFFFF" font-family="system-ui, sans-serif" font-size="40" font-weight="800">{metrics["current_streak"]}</text>
      <text x="0" y="38" text-anchor="middle" fill="#CBD5E1" font-family="system-ui, sans-serif" font-size="12.5">day(s) · {metrics["active_days"]} active days</text>
    </g>

    <line x1="285" y1="74" x2="285" y2="178" stroke="#334155" stroke-opacity="0.55"/>

    <!-- Center Stat: Highlighted Ring for Total Commits -->
    <g transform="translate(420, 126)">
      <circle cx="0" cy="-2" r="50" stroke="#1E1B4B" stroke-width="6"/>
      <circle cx="0" cy="-2" r="50" stroke="url(#ringGrad)" stroke-width="6" stroke-dasharray="260 60" stroke-linecap="round">
        <animateTransform attributeName="transform" type="rotate" from="0 0 -2" to="360 0 -2" dur="14s" repeatCount="indefinite"/>
      </circle>
      <text x="0" y="7" text-anchor="middle" fill="#FFFFFF" font-family="system-ui, sans-serif" font-size="30" font-weight="800">{metrics["commits"]}</text>
      <text x="0" y="25" text-anchor="middle" fill="#C4B5FD" font-family="system-ui, sans-serif" font-size="11" font-weight="700">COMMITS</text>
    </g>

    <line x1="555" y1="74" x2="555" y2="178" stroke="#334155" stroke-opacity="0.55"/>

    <!-- Right Stat: Longest Streak & Releases -->
    <g transform="translate(690, 126)">
      <text x="0" y="-26" text-anchor="middle" fill="#38BDF8" font-family="system-ui, sans-serif" font-size="13" font-weight="700" letter-spacing="1.2">RELEASES &amp; CODE</text>
      <text x="0" y="14" text-anchor="middle" fill="#FFFFFF" font-family="system-ui, sans-serif" font-size="34" font-weight="800">{metrics["release_count"]} APK · {metrics["stars"]} ★</text>
      <text x="0" y="38" text-anchor="middle" fill="#CBD5E1" font-family="system-ui, sans-serif" font-size="12.5">Best streak {metrics["longest_streak"]}d · {metrics["loc"]:,} Kotlin LoC</text>
    </g>

    <!-- Animated Dual Water Ripple Waves (Streak-Card inspired) -->
    <g opacity="0.5">
      <path d="M0,214 Q140,194 280,214 T560,214 T840,214 T1120,214 T1400,214 T1680,214 L1680,255 L0,255 Z" fill="#6D28D9" opacity="0.48">
        <animateTransform attributeName="transform" type="translate" from="0 0" to="-560 0" dur="10s" repeatCount="indefinite"/>
      </path>
      <path d="M0,224 Q140,206 280,224 T560,224 T840,224 T1120,224 T1400,224 T1680,224 L1680,255 L0,255 Z" fill="#0284C7" opacity="0.42">
        <animateTransform attributeName="transform" type="translate" from="-560 0" to="0 0" dur="13s" repeatCount="indefinite"/>
      </path>
    </g>
  </g>
</svg>
"""
    with open(path, "w", encoding="utf-8") as f:
        f.write(svg)


def write_bonsai_svg(metrics):
    """Procedural living Git-Bonsai SVG grown from repo seed, commits & Kotlin files."""
    os.makedirs(ASSETS_DIR, exist_ok=True)
    path = os.path.join(ASSETS_DIR, "mozuku-bonsai.svg")
    seed_val = int(hashlib.sha256(f"{OWNER}/{REPO}".encode()).hexdigest()[:12], 16)
    rng = random.Random(seed_val)

    commits = metrics["commits"]
    kt_files = metrics["kt_files"]
    if commits >= 40:
        stage = "Stage V · Ancient Orchid"
    elif commits >= 25:
        stage = "Stage IV · Flowering Canopy"
    elif commits >= 12:
        stage = "Stage III · Forked Crown"
    elif commits >= 5:
        stage = "Stage II · Young Sapling"
    else:
        stage = "Stage I · Fresh Sprout"

    max_depth = min(5, 3 + (commits // 10))
    branches = []
    blossoms = []

    def grow(x, y, angle, length, width, depth):
        x2 = x + math.cos(angle) * length
        y2 = y + math.sin(angle) * length
        cx = (x + x2) / 2 + rng.uniform(-8, 8)
        cy = (y + y2) / 2 + rng.uniform(-6, 6)
        branches.append(
            f'<path d="M{x:.1f},{y:.1f} Q{cx:.1f},{cy:.1f} {x2:.1f},{y2:.1f}" '
            f'stroke="#6D4C41" stroke-width="{width:.1f}" stroke-linecap="round" fill="none"/>'
        )
        if depth <= 1:
            palette = ["#F472B6", "#E879F9", "#C084FC", "#34D399", "#38BDF8"]
            for _ in range(rng.randint(4, 7)):
                bx = x2 + rng.uniform(-22, 22)
                by = y2 + rng.uniform(-16, 12)
                br = rng.uniform(4.5, 9.5)
                col = rng.choice(palette)
                blossoms.append(
                    f'<circle cx="{bx:.1f}" cy="{by:.1f}" r="{br:.1f}" fill="{col}" opacity="0.86"/>'
                )
            return

        spread = rng.uniform(0.32, 0.56)
        grow(x2, y2, angle - spread + rng.uniform(-0.1, 0.1), length * rng.uniform(0.68, 0.78), max(1.6, width * 0.66), depth - 1)
        grow(x2, y2, angle + spread + rng.uniform(-0.1, 0.1), length * rng.uniform(0.68, 0.78), max(1.6, width * 0.66), depth - 1)
        if depth >= 3 and rng.random() > 0.35:
            grow(x2, y2, angle + rng.uniform(-0.18, 0.18), length * 0.66, max(1.6, width * 0.6), depth - 1)

    grow(230.0, 260.0, -math.pi / 2 + rng.uniform(-0.08, 0.08), 58.0, 12.5, max_depth)

    svg = f"""<svg xmlns="http://www.w3.org/2000/svg" width="840" height="340" viewBox="0 0 840 340" fill="none">
  <defs>
    <linearGradient id="bonsaiBg" x1="0" y1="0" x2="840" y2="340" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#111827"/>
      <stop offset="55%" stop-color="#1A152C"/>
      <stop offset="100%" stop-color="#0F172A"/>
    </linearGradient>
    <linearGradient id="potGrad" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0%" stop-color="#334155"/>
      <stop offset="100%" stop-color="#1E293B"/>
    </linearGradient>
    <clipPath id="bonsaiClip">
      <rect x="0" y="0" width="840" height="340" rx="26"/>
    </clipPath>
  </defs>

  <g clip-path="url(#bonsaiClip)">
    <rect width="840" height="340" fill="url(#bonsaiBg)"/>
    <rect x="0.75" y="0.75" width="838.5" height="338.5" rx="25.5" stroke="#475569" stroke-opacity="0.55" stroke-width="1.5"/>

    <!-- Subtle lantern glow behind canopy -->
    <circle cx="230" cy="145" r="118" fill="#A855F7" opacity="0.12"/>
    <circle cx="230" cy="145" r="82" fill="#2DD4BF" opacity="0.08"/>

    <!-- Living Bonsai Tree + Breeze Sway -->
    <g>
      <animateTransform attributeName="transform" type="rotate" values="-0.7 230 265;0.7 230 265;-0.7 230 265" dur="7s" repeatCount="indefinite"/>
      {"".join(branches)}
      {"".join(blossoms)}
    </g>

    <!-- Moss Mound & Ceramic Bonsai Pot -->
    <ellipse cx="230" cy="264" rx="58" ry="11" fill="#10B981" opacity="0.75"/>
    <path d="M155,264 L305,264 L290,304 L170,304 Z" fill="url(#potGrad)" stroke="#64748B" stroke-width="1.5"/>
    <rect x="148" y="258" width="164" height="10" rx="5" fill="#475569"/>
    <rect x="176" y="304" width="22" height="7" rx="3" fill="#0F172A"/>
    <rect x="262" y="304" width="22" height="7" rx="3" fill="#0F172A"/>

    <!-- Floating drifting petal -->
    <circle cx="318" cy="140" r="3" fill="#F472B6" opacity="0.7">
      <animate attributeName="cy" values="110;250;110" dur="8s" repeatCount="indefinite"/>
      <animate attributeName="opacity" values="0;0.85;0" dur="8s" repeatCount="indefinite"/>
    </circle>

    <!-- Right-hand Bonsai Telemetry Panel -->
    <g transform="translate(430, 48)">
      <text x="0" y="20" fill="#A7F3D0" font-family="ui-monospace, monospace" font-size="12.5" font-weight="700" letter-spacing="2">LIVING REPOSITORY BONSAI</text>
      <text x="0" y="54" fill="#F8FAFC" font-family="system-ui, -apple-system, sans-serif" font-size="28" font-weight="800">{esc(stage)}</text>
      <text x="0" y="80" fill="#CBD5E1" font-family="system-ui, sans-serif" font-size="14">Deterministic SVG canopy driven by Mozuku commits &amp; modules.</text>

      <rect x="0" y="104" width="175" height="62" rx="16" fill="#1E293B" stroke="#334155"/>
      <text x="18" y="128" fill="#94A3B8" font-family="system-ui, sans-serif" font-size="11.5" font-weight="700">COMMITS GROWN</text>
      <text x="18" y="152" fill="#F472B6" font-family="ui-monospace, monospace" font-size="20" font-weight="800">{commits} commits</text>

      <rect x="190" y="104" width="175" height="62" rx="16" fill="#1E293B" stroke="#334155"/>
      <text x="208" y="128" fill="#94A3B8" font-family="system-ui, sans-serif" font-size="11.5" font-weight="700">KOTLIN BRANCHES</text>
      <text x="208" y="152" fill="#34D399" font-family="ui-monospace, monospace" font-size="20" font-weight="800">{kt_files} files</text>

      <rect x="0" y="178" width="175" height="62" rx="16" fill="#1E293B" stroke="#334155"/>
      <text x="18" y="202" fill="#94A3B8" font-family="system-ui, sans-serif" font-size="11.5" font-weight="700">BLOSSOM RELEASES</text>
      <text x="18" y="226" fill="#C084FC" font-family="ui-monospace, monospace" font-size="20" font-weight="800">{metrics["release_count"]} releases</text>

      <rect x="190" y="178" width="175" height="62" rx="16" fill="#1E293B" stroke="#334155"/>
      <text x="208" y="202" fill="#94A3B8" font-family="system-ui, sans-serif" font-size="11.5" font-weight="700">REPO SEED</text>
      <text x="208" y="226" fill="#38BDF8" font-family="ui-monospace, monospace" font-size="16" font-weight="800">{esc(hex(seed_val)[:10])}</text>
    </g>
  </g>
</svg>
"""
    with open(path, "w", encoding="utf-8") as f:
        f.write(svg)


def write_architecture_svg():
    os.makedirs(ASSETS_DIR, exist_ok=True)
    path = os.path.join(ASSETS_DIR, "mozuku-architecture-tree.svg")
    svg = """<svg xmlns="http://www.w3.org/2000/svg" width="900" height="310" viewBox="0 0 900 310" fill="none">
  <rect width="900" height="310" rx="26" fill="#13111E" stroke="#3B0764" stroke-width="1.5"/>
  <text x="450" y="38" text-anchor="middle" fill="#F8FAFC" font-family="system-ui, sans-serif" font-size="18" font-weight="800">Mozuku System Architecture Map (Android 17 · MagicOS 11)</text>

  <!-- Connector Spine -->
  <line x1="150" y1="88" x2="750" y2="88" stroke="#6366F1" stroke-width="2" stroke-dasharray="5 5"/>
  <line x1="450" y1="88" x2="450" y2="180" stroke="#A855F7" stroke-width="2"/>
  <line x1="185" y1="180" x2="715" y2="180" stroke="#10B981" stroke-width="2" stroke-dasharray="5 5"/>

  <!-- Top Row Nodes -->
  <rect x="40" y="60" width="220" height="68" rx="18" fill="#1E1B4B" stroke="#818CF8"/>
  <text x="150" y="88" text-anchor="middle" fill="#E0E7FF" font-family="system-ui, sans-serif" font-size="14" font-weight="700">1. Intro &amp; Dev Auth Gate</text>
  <text x="150" y="109" text-anchor="middle" fill="#A5B4FC" font-family="system-ui, sans-serif" font-size="11.5">3-Try SHA-256 + Wipe Safeguard</text>

  <rect x="340" y="60" width="220" height="68" rx="18" fill="#3B0764" stroke="#E879F9"/>
  <text x="450" y="88" text-anchor="middle" fill="#FAE8FF" font-family="system-ui, sans-serif" font-size="14" font-weight="700">2. M3 Expressive UI</text>
  <text x="450" y="109" text-anchor="middle" fill="#F0ABFC" font-family="system-ui, sans-serif" font-size="11.5">14 Palettes · 4 Surfaces · Springs</text>

  <rect x="640" y="60" width="220" height="68" rx="18" fill="#0F4C5C" stroke="#38BDF8"/>
  <text x="750" y="88" text-anchor="middle" fill="#E0F2FE" font-family="system-ui, sans-serif" font-size="14" font-weight="700">3. Service Doctor &amp; Tile</text>
  <text x="750" y="109" text-anchor="middle" fill="#7DD3FC" font-family="system-ui, sans-serif" font-size="11.5">8 Probes · 15s Watchdog · QS Tile</text>

  <!-- Bottom Row Nodes -->
  <rect x="65" y="180" width="245" height="96" rx="18" fill="#064E3B" stroke="#34D399"/>
  <text x="187" y="210" text-anchor="middle" fill="#ECFDF5" font-family="system-ui, sans-serif" font-size="14" font-weight="700">4. Android 17 Binder Bridge</text>
  <text x="187" y="232" text-anchor="middle" fill="#A7F3D0" font-family="system-ui, sans-serif" font-size="11.5">IPackageManager Multi-Strategy Reflection</text>
  <text x="187" y="252" text-anchor="middle" fill="#6EE7B7" font-family="system-ui, sans-serif" font-size="11.5">Per-App Scopes (pm/am/appops/settings/shell)</text>

  <rect x="340" y="180" width="220" height="96" rx="18" fill="#4C1D95" stroke="#C084FC"/>
  <text x="450" y="210" text-anchor="middle" fill="#F5F3FF" font-family="system-ui, sans-serif" font-size="14" font-weight="700">5. Wireless ADB mDNS</text>
  <text x="450" y="232" text-anchor="middle" fill="#DDD6FE" font-family="system-ui, sans-serif" font-size="11.5">NsdManager ServiceInfoCallback (API 34+)</text>
  <text x="450" y="252" text-anchor="middle" fill="#C4B5FD" font-family="system-ui, sans-serif" font-size="11.5">Conscrypt TLSv1.3 + Paired Connect</text>

  <rect x="590" y="180" width="245" height="96" rx="18" fill="#451A03" stroke="#FB923C"/>
  <text x="712" y="210" text-anchor="middle" fill="#FFF7ED" font-family="system-ui, sans-serif" font-size="14" font-weight="700">6. Debug, Logcat &amp; SFX</text>
  <text x="712" y="232" text-anchor="middle" fill="#FED7AA" font-family="system-ui, sans-serif" font-size="11.5">Rolling 5MB Logs · CrashHandler</text>
  <text x="712" y="252" text-anchor="middle" fill="#FDBA74" font-family="system-ui, sans-serif" font-size="11.5">AudioTrack USAGE_MEDIA PCM Synth</text>
</svg>
"""
    with open(path, "w", encoding="utf-8") as f:
        f.write(svg)


def replace_section(content, name, new_body):
    start_tag = f"<!-- START_SECTION:{name} -->"
    end_tag = f"<!-- END_SECTION:{name} -->"
    pattern = re.compile(re.escape(start_tag) + r".*?" + re.escape(end_tag), re.DOTALL)
    replacement = f"{start_tag}\n{new_body.strip()}\n{end_tag}"
    if pattern.search(content):
        return pattern.sub(lambda _: replacement, content, count=1)
    return content


def update_readme_sections(socials, metrics):
    if not os.path.exists(README_PATH):
        return
    with open(README_PATH, "r", encoding="utf-8") as f:
        readme = f.read()

    if metrics.get("release_fetched"):
        safe_tag = str(metrics["latest_tag"]).replace("-", "--").replace("_", "__")
        tag_label = urllib.parse.quote(f"DOWNLOAD {safe_tag} APK", safe="")
        hero_buttons_md = f"""<p>
  <a href="{metrics['latest_apk_url']}">
    <img src="https://img.shields.io/badge/{tag_label}-6366F1?style=for-the-badge&logo=android&logoColor=white" alt="Download {esc(metrics['latest_tag'])} APK" />
  </a>
  <a href="https://{OWNER}.github.io/{REPO}/">
    <img src="https://img.shields.io/badge/CREATOR%20WEBSITE-A855F7?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Open Creator Website" />
  </a>
  <a href="https://{OWNER}.github.io/{REPO}/privacy.html">
    <img src="https://img.shields.io/badge/PRIVACY%20%26%20PLAY%20POLICY-0EA5E9?style=for-the-badge&logo=shield&logoColor=white" alt="Privacy Policy" />
  </a>
  <a href="https://github.com/{OWNER}/{REPO}/issues/new">
    <img src="https://img.shields.io/badge/REPORT%20ISSUE-EC4899?style=for-the-badge&logo=github&logoColor=white" alt="Report Issue" />
  </a>
</p>"""
        readme = replace_section(readme, "hero-download-buttons", hero_buttons_md)

        pulse_md = f"""| Live Telemetry Metric | Current Value | Source |
| :--- | :--- | :--- |
| **Latest Release APK** | [**`{metrics['latest_tag']}` ({metrics['latest_apk_size']})**]({metrics['latest_apk_url']}) | Auto-built signed Release APK (`:app:assembleRelease`) |
| **Commit Streak** | **{metrics['current_streak']} day(s)** *(Best: {metrics['longest_streak']}d · {metrics['active_days']} active days)* | Git history & GitHub Action scheduler |
| **Codebase Scale** | **{metrics['kt_files']} Kotlin files** · **{metrics['loc']:,} LoC** · **{metrics['test_files']} test suites** | `app/src/main/java` & `app/src/test` |
| **Repository Traction** | **{metrics['stars']} stars** · **{metrics['forks']} forks** · **{metrics['commits']} commits** | [`secretoplatatito-wq/Mozuku`](https://github.com/{OWNER}/{REPO}) |
| **Target Environment** | **Android 17 (API 36.1+)** · **Honor MagicOS 11** | `compileSdk` 36.1 · `minSdk` 24 |
| **Last Dynamic Sync** | `{metrics['now_utc']}` | Automated via `sync-socials.yml` |"""
        readme = replace_section(readme, "mozuku-pulse", pulse_md)

        rel_rows = ["| Release Tag | Direct Signed APK | Size | Published |", "| :--- | :--- | :--- | :--- |"]
        for r in metrics.get("recent_releases", []):
            rel_rows.append(
                f"| [**`{r['tag']}`**]({r['release_url']}) | [{r['apk_name']}]({r['apk_url']}) | {r['apk_size']} | `{r['date']}` |"
            )
        readme = replace_section(readme, "recent-releases", "\n".join(rel_rows))

    tk_main = socials.get("tiktokMain", {})
    tk_alt = socials.get("tiktokAlt", {})
    yt_main = socials.get("youtubeMain", {})
    dev = socials.get("developer", {})

    socials_md = f"""| Platform | Account / Handle | Live Role & Sync | Direct Link |
| :--- | :--- | :--- | :--- |
| **Developer Website** | **Yuan / Mozuku Hub** | Public M3 Expressive showcase (No password gate) | [secretoplatatito-wq.github.io/Mozuku](https://{OWNER}.github.io/{REPO}/) |
| **Main YouTube** | `{yt_main.get('handle', '@yuangames77epic')}` | {yt_main.get('displayName', 'Yuangames77')} · Main channel | [Open YouTube]({yt_main.get('url', 'https://youtube.com/@yuangames77epic')}) |
| **Main TikTok** | `{tk_main.get('handle', '@yuani.nani')}` | {tk_main.get('displayName', 'Yuan (Main)')} · Auto-synced | [Open Main TikTok]({tk_main.get('url', 'https://www.tiktok.com/@yuani.nani')}) |
| **Alt TikTok** | `{tk_alt.get('handle', '@retroplasm1')}` | {tk_alt.get('displayName', 'RetroPlasm (Alt)')} · Tracks handle & PFP changes | [Open Alt TikTok]({tk_alt.get('url', 'https://www.tiktok.com/@retroplasm1')}) |
| **GitHub** | `@{OWNER}` | Owner & Maintainer of Mozuku | [Open GitHub Profile](https://github.com/{OWNER}) |
| **Primary Email** | `{dev.get('primaryEmail', 'Yuangamesepic@gmail.com')}` | Support, Play Console & feedback | [Send Email](mailto:{dev.get('primaryEmail', 'Yuangamesepic@gmail.com')}) |
| **Secondary Email** | `{dev.get('secondaryEmail', 'Cyberrobotyuanx@gmail.com')}` | Dev collaborations & bug reports | [Send Email](mailto:{dev.get('secondaryEmail', 'Cyberrobotyuanx@gmail.com')}) |"""

    commit_rows = ["| Commit | Author | Date | Summary |", "| :--- | :--- | :--- | :--- |"]
    for c in metrics.get("recent_commits", []):
        msg = c["message"].replace("|", "\\|")
        commit_rows.append(f"| [`{c['sha']}`](https://github.com/{OWNER}/{REPO}/commit/{c['sha']}) | `{c['author']}` | `{c['date']}` | {msg} |")
    if len(commit_rows) == 2:
        commit_rows.append(f"| `HEAD` | `{OWNER}` | `{datetime.date.today().isoformat()}` | Mozuku dynamic documentation & CI release pipeline |")
    commits_md = "\n".join(commit_rows)

    readme = replace_section(readme, "creator-socials", socials_md)
    readme = replace_section(readme, "recent-commits", commits_md)

    with open(README_PATH, "w", encoding="utf-8") as f:
        f.write(readme)


def main():
    socials = sync_socials()
    metrics = collect_metrics(socials)
    socials = update_socials_latest_release(socials, metrics)
    write_banner_svg(metrics)
    write_typing_svg()
    write_streak_card_svg(metrics)
    write_bonsai_svg(metrics)
    write_architecture_svg()
    update_readme_sections(socials, metrics)
    print("Generated all dynamic SVG assets and synced README.md + docs/data/socials.json")


if __name__ == "__main__":
    main()
