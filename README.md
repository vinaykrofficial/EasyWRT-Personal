<div align="center">

<img src="docs/logo.svg" width="84" height="84" alt="EasyWRT-Personal logo" />

# EasyWRT-Personal

**UniFi-inspired OpenWrt web interface and native Jetpack Compose Android companion app.**

<p>
  <a href="https://vinaykrofficial.github.io/EasyWRT-Personal/demo/">
    <img src="https://img.shields.io/badge/Live_Demo-Launch-006fff?style=for-the-badge" alt="Launch Live Demo" />
  </a>
  <a href="https://vinaykrofficial.github.io/EasyWRT-Personal/">
    <img src="https://img.shields.io/badge/Landing_Page-Visit-1f2937?style=for-the-badge" alt="Visit Landing Page" />
  </a>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases/download/android-v1.2.13/EasyWRT-Android-v1.2.13.apk">
    <img src="https://img.shields.io/badge/Download_APK-v1.2.13-10b981?style=for-the-badge&logo=android&logoColor=white" alt="Download Android APK v1.2.13" />
  </a>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases/tag/v1.1.0-r41">
    <img src="https://img.shields.io/badge/Web_UI-v1.1.0--r41-006fff?style=for-the-badge&logo=github&logoColor=white" alt="Web UI v1.1.0-r41" />
  </a>
</p>

<p>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases">
    <img src="https://img.shields.io/github/downloads/vinaykrofficial/EasyWRT-Personal/total?style=flat-square&color=10b981&label=Total%20Downloads" alt="Total Downloads" />
  </a>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases/tag/android-v1.2.13">
    <img src="https://img.shields.io/github/downloads/vinaykrofficial/EasyWRT-Personal/android-v1.2.13/total?style=flat-square&color=006fff&label=APK%20Downloads" alt="Android APK Downloads" />
  </a>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases/latest">
    <img src="https://img.shields.io/github/v/release/vinaykrofficial/EasyWRT-Personal?style=flat-square&color=006fff&label=Latest" alt="Latest Release" />
  </a>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/stargazers">
    <img src="https://img.shields.io/github/stars/vinaykrofficial/EasyWRT-Personal?style=flat-square&color=f59e0b" alt="GitHub Stars" />
  </a>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/commits/main">
    <img src="https://img.shields.io/github/last-commit/vinaykrofficial/EasyWRT-Personal?style=flat-square&color=6366f1" alt="Last Commit" />
  </a>
  <a href="LICENSE.md">
    <img src="https://img.shields.io/github/license/vinaykrofficial/EasyWRT-Personal?style=flat-square&color=475569" alt="License" />
  </a>
</p>

<p>
  <a href="#features">Features</a> ·
  <a href="#whats-new">What's New</a> ·
  <a href="#web-interface">Web UI</a> ·
  <a href="#android-companion-app">Android App</a> ·
  <a href="#install-on-openwrt">Install</a> ·
  <a href="#credits">Credits</a>
</p>

</div>

---

## Features

| Feature | Web UI | Android App |
| :--- | :---: | :---: |
| Live `5m` + `1h / 1D / 1W / 1M` Internet & WiFi graphs (Avg & Peak, right-aligned) | Yes | Yes |
| **Data Map ("Where Your Data Goes")** interactive HiDPI 3D globe + Dashboard widget | Yes | Yes |
| **adblock-lean-plus** full-page tabs (`Overview`, `Statistics`, `Lists`, `Log`) + controls | Yes | Yes |
| Speed-scaled animated **Topology** tree | Yes | Yes |
| **Client Devices** with brand icons & continuous live speeds | Yes | Yes |
| **RJ45 jack port icons** with solid link LED & flashing activity LED | Yes | Yes |
| **Flux Traffic & SQM** live monitor & usage history | Yes | Yes |
| **WireGuard & Tailscale** structured VPN cards | Yes | Yes |
| **Software & Packages** (`Installed` / `Available` / `Updates`) | Yes | Yes |
| **AirView** spectrum & channel scan | — | Yes |
| **MultiWAN (`mwan3`)** automatic status widget | — | Yes |
| **Floating translucent top & bottom bars** with swipe scrubbing & haptics | — | Yes |
| **System-wide Font Picker** (`System`, **Google Sans Flex**, 24+ Google Fonts) | — | Yes |
| **Themes & display** (`Light / Dark / AMOLED`, 90/120 Hz) | Light / Dark | Light / Dark / AMOLED |
| **In-app APK updater** (dynamic version, semver check, release notes & cleanup) | — | Yes |

---

## What's New

### Web UI (`v1.1.0-r41`)
- **Data Map ("Where Your Data Goes")**: Full-page interactive HiDPI 3D dotted globe (`admin/map`) with arcs from home, country breakdown, carrier 100-dot waffle chart, server operators, and placement table — plus a mini draggable **Data Map Dashboard widget** (`datamap`).
- **Adblock-lean-plus left rail tab**: Dedicated UniFi-style shield-block tab between **Data Map** and **Admins** opening the full-page `Overview`, `Statistics`, `Lists`, and `Log` interface.
- **Historical RRD graph alignment**: Trims trailing `NaN` rows from `rrdtool fetch` so `1h`, `1D`, `1W`, and `1M` align flush to the right edge just like `Live · 5 min`.
- **Auto interface collection**: `setup_rrd()` now automatically collects `pppoe-*`, `phy80211`, and active WAN/LAN/VPN interfaces (`wan*`, `wwan*`, `br-lan`, `lan*`, `eth*`, `WG_*`, `wg*`, `tailscale*`, `tun*`).
- **Packaging fix**: `build.py` normalizes all packaged executable scripts to LF line endings so `/usr/libexec/easywrt-services` and init scripts run reliably on OpenWrt.

### Android App (`v1.2.13`)
- **Interactive Data Map**: Native 3D dotted globe (`WorldMapData.kt` + `DataMapScreen.kt`) with touch-drag rotation, arcs, period selector, country tap-to-turn, operators, placements, and a **Dashboard Data Map card**.
- **Full `adblock-lean-plus` tabs**: `Overview`, `Statistics`, `Lists`, and `Log` with **Update / Restart / Pause / Resume / Stop / Enable at boot**, domain block checker, and blocklist breakdown.
- **Floating translucent top & bottom bars**: True iPhone-style edge-to-edge scrolling underneath both pill bars, spring sliding pill indicator, icon scale bounce, and **press-and-swipe scrubbing** across tabs with haptics.
- **System-wide Font Adaptation & Picker**: Defaults to the active Android system font, adds **Google Sans Flex** + 24 curated fonts from `fonts.google.com` + custom Google Font loader, with live typeface previews on every chip.
- **RJ45 jack port tiles**: Vector RJ45 connectors with 8 gold contact pins, solid link/status LED (green 1G+, amber 10/100M), and staggered flashing activity LED driven by port traffic.
- **Fixes**: Dynamic `PackageManager` version display, crisp white status/nav bar icons in Dark & AMOLED modes, and upgraded in-app updater (`?per_page=100` + numeric semver comparison).

---

## Web Interface

> Try it without a router in the [**interactive read-only web demo**](https://vinaykrofficial.github.io/EasyWRT-Personal/demo/).

| Data Map ("Where Your Data Goes") | Adblock-lean-plus |
| :---: | :---: |
| ![Data Map](docs/screenshots/web-data-map.jpg) | ![Adblock-lean-plus](docs/screenshots/web-adblock-lean.jpg) |

| Animated Topology | Client Devices |
| :---: | :---: |
| ![Topology](docs/screenshots/web-topology.jpg) | ![Clients](docs/screenshots/web-clients.jpg) |

| Flux Live Monitor | Usage History |
| :---: | :---: |
| ![Flux Live](docs/screenshots/web-flux-live.png) | ![Flux History](docs/screenshots/web-flux-history.jpg) |

---

## Android Companion App

| Dashboard (RJ45 LEDs + Floating Bar) | Light Mode | Dark Mode | AMOLED Mode |
| :---: | :---: | :---: | :---: |
| ![Dashboard RJ45](docs/screenshots/android-dashboard-rj45.jpg) | ![Light](docs/screenshots/android-settings-light.jpg) | ![Dark](docs/screenshots/android-settings-dark.jpg) | ![AMOLED](docs/screenshots/android-settings-amoled.jpg) |

| Topology | Client Devices | VPN Status | Bandwidth Monitor | Software & Packages |
| :---: | :---: | :---: | :---: | :---: |
| ![Topology](docs/screenshots/app-topology.jpg) | ![Clients](docs/screenshots/app-clients.jpg) | ![VPN](docs/screenshots/app-vpn.jpg) | ![Bandwidth](docs/screenshots/app-bandwidth.jpg) | ![Software](docs/screenshots/app-software.jpg) |

### Install Android App (Android 8.0+)

<p>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases/download/android-v1.2.13/EasyWRT-Android-v1.2.13.apk">
    <img src="https://img.shields.io/badge/Download-EasyWRT--Android--v1.2.13.apk-10b981?style=for-the-badge&logo=android&logoColor=white" alt="Download EasyWRT-Android-v1.2.13.apk" />
  </a>
</p>

1. Download and install **`EasyWRT-Android-v1.2.13.apk`** from the button above (or [Releases](https://github.com/vinaykrofficial/EasyWRT-Personal/releases/tag/android-v1.2.13)).
2. Sign in with your router IP, username, and password — connects directly over OpenWrt `ubus` JSON-RPC (works even on stock OpenWrt without EasyWRT Personal for core features).
3. Update anytime from **Settings → App Updates**.

---

## Install on OpenWrt

Supports both **APK** (OpenWrt snapshot / 25+) and **OPKG** (stable) builds over SSH:

```sh
wget -O /tmp/easywrt-install.sh https://raw.githubusercontent.com/vinaykrofficial/EasyWRT-Personal/main/install.sh && sh /tmp/easywrt-install.sh && /usr/libexec/easywrt-services start
```

Direct upgrade to **`v1.1.0-r41`** (bypasses raw CDN cache):

```sh
wget -O /tmp/luci-theme-easywrt-1.1.0-r41.apk https://github.com/vinaykrofficial/EasyWRT-Personal/releases/download/v1.1.0-r41/luci-theme-easywrt-1.1.0-r41.apk && apk --no-network add --allow-untrusted /tmp/luci-theme-easywrt-1.1.0-r41.apk && rm -f /tmp/luci-theme-easywrt-1.1.0-r41.apk && /etc/init.d/rpcd reload && /usr/libexec/easywrt-services start
```

<details>
<summary><strong>Uninstall from OpenWrt</strong></summary>

```sh
# APK-based OpenWrt:
apk del luci-theme-easywrt

# OPKG-based OpenWrt:
opkg remove luci-theme-easywrt
```

</details>

---

## Credits

Built on [wpfyorg/EasyWRT](https://github.com/wpfyorg/EasyWRT), [d1-m4ss/adblock-lean-plus](https://github.com/d1-m4ss/adblock-lean-plus), [ipankajkumar93/flux](https://github.com/ipankajkumar93/flux), and `LOOKOUT-JIDU` (Data Map globe & Natural Earth 110m dot map).

Licensed under the [Apache-2.0 License](LICENSE.md).
