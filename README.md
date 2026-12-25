<div align="center">

<svg width="84" height="84" viewBox="0 0 108 108" xmlns="http://www.w3.org/2000/svg">
  <rect width="108" height="108" rx="26" fill="#006fff"/>
  <path d="M28 50 A30 30 0 0 1 80 50" fill="none" stroke="rgba(255,255,255,.45)" stroke-width="6" stroke-linecap="round"/>
  <path d="M36 57 A20 20 0 0 1 72 57" fill="none" stroke="#fff" stroke-width="6.5" stroke-linecap="round"/>
  <rect x="32" y="66" width="44" height="16" rx="7" fill="#fff"/>
  <circle cx="43" cy="74" r="2.5" fill="#006fff"/>
  <circle cx="51" cy="74" r="2.5" fill="#10b981"/>
</svg>

# EasyWRT-Personal

**A modern, UniFi-inspired OpenWrt web interface + native Jetpack Compose Android companion app.**

[![Release](https://img.shields.io/github/v/release/vinaykrofficial/EasyWRT-Personal?label=OpenWrt%20Theme&color=006fff)](https://github.com/vinaykrofficial/EasyWRT-Personal/releases/latest)
[![Android](https://img.shields.io/badge/Android-Jetpack%20Compose-10b981)](https://github.com/vinaykrofficial/EasyWRT-Personal/releases/tag/android-v1.0.0)
[![License](https://img.shields.io/badge/License-Apache--2.0-blue)](LICENSE)

[**Landing Page & Demo**](https://vinaykrofficial.github.io/EasyWRT-Personal/) · [**Latest Releases**](https://github.com/vinaykrofficial/EasyWRT-Personal/releases) · [**Quick Install**](#install-on-openwrt) · [**Android App**](#android-companion-app)

</div>

---

## Highlights

| Feature | Web UI | Android App |
| :--- | :---: | :---: |
| Live `5m` + `1h / 1D / 1W / 1M` Internet & WiFi graphs (Avg & Peak) | Yes | Yes |
| Speed-scaled animated **Topology** tree | Yes | Yes |
| **Client Devices** with brand logos & continuous live speeds | Yes | Yes |
| **adblock-lean-plus** 24h stats, sparklines & controls | Yes | Yes |
| **Flux Traffic & SQM** live monitor & usage history | Yes | Yes |
| **AirView** spectrum & channel scan | — | Yes |
| **MultiWAN (`mwan3`)** automatic status widget | — | Yes |
| **WireGuard & Tailscale** structured VPN cards | Yes | Yes |
| **Software & Packages** (`Installed` / `Available` / `Updates`) | Yes | Yes |
| **Light / Dark / AMOLED** themes & **90/120 Hz** support | Light / Dark | Light / Dark / AMOLED |
| **In-app GitHub APK Updater** with styled release notes & cleanup | — | Yes |

---

## Web Interface Screenshots

| Animated Topology | Client Devices |
| :---: | :---: |
| ![Topology](docs/screenshots/web-topology.jpg) | ![Clients](docs/screenshots/web-clients.jpg) |

| Flux Live Monitor | Usage History |
| :---: | :---: |
| ![Flux Live](docs/screenshots/web-flux-live.png) | ![Flux History](docs/screenshots/web-flux-history.jpg) |

---

## Android Companion App Screenshots

| Dashboard | Topology | Client Devices |
| :---: | :---: | :---: |
| ![Dashboard](docs/screenshots/app-dashboard.jpg) | ![Topology](docs/screenshots/app-topology.jpg) | ![Clients](docs/screenshots/app-clients.jpg) |

| VPN Status | Bandwidth Monitor | Software & Packages |
| :---: | :---: | :---: |
| ![VPN](docs/screenshots/app-vpn.jpg) | ![Bandwidth](docs/screenshots/app-bandwidth.jpg) | ![Software](docs/screenshots/app-software.jpg) |

---

## Install on OpenWrt

Works on both **APK** (OpenWrt snapshot / 25+) and **OPKG** (stable) builds over SSH:

```sh
wget -O /tmp/easywrt-install.sh https://raw.githubusercontent.com/vinaykrofficial/EasyWRT-Personal/main/install.sh && sh /tmp/easywrt-install.sh
```

After upgrading, run `easywrt-services start` so `collectd` starts archiving WiFi throughput:

```sh
/usr/libexec/easywrt-services start
```

### Remove from OpenWrt

```sh
# On APK-based OpenWrt:
apk del luci-theme-easywrt

# On OPKG-based OpenWrt:
opkg remove luci-theme-easywrt
```

---

## Android Companion App

1. Download **`EasyWRT-Android-v1.0.0.apk`** from [**Releases**](https://github.com/vinaykrofficial/EasyWRT-Personal/releases/tag/android-v1.0.0).
2. Install on your phone and sign in with your router IP, username, and password (direct OpenWrt `ubus` JSON-RPC — no extra backend required).
3. Future updates can be checked, downloaded, installed, and cleaned up right from **Settings → App Updates**.

---

## Credits

Built on [wpfyorg/EasyWRT](https://github.com/wpfyorg/EasyWRT), [d1-m4ss/adblock-lean-plus](https://github.com/d1-m4ss/adblock-lean-plus), and [ipankajkumar93/flux](https://github.com/ipankajkumar93/flux).

> Crafted with care for clean, fast, effortless OpenWrt control. Huge kudos to the developer for building something this sharp and dependable.
