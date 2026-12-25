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
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases/download/android-v1.1.1/EasyWRT-Android-v1.1.1.apk">
    <img src="https://img.shields.io/badge/Download_APK-v1.1.1-10b981?style=for-the-badge&logo=android&logoColor=white" alt="Download Android APK v1.1.1" />
  </a>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases">
    <img src="https://img.shields.io/badge/Releases-Browse-4b5563?style=for-the-badge&logo=github&logoColor=white" alt="All Releases" />
  </a>
</p>

<p>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases">
    <img src="https://img.shields.io/github/downloads/vinaykrofficial/EasyWRT-Personal/total?style=flat-square&color=10b981&label=Total%20Downloads" alt="Total Downloads" />
  </a>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases/tag/android-v1.1.1">
    <img src="https://img.shields.io/github/downloads/vinaykrofficial/EasyWRT-Personal/android-v1.1.1/total?style=flat-square&color=006fff&label=APK%20Downloads" alt="Android APK Downloads" />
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
| Live `5m` + `1h / 1D / 1W / 1M` Internet & WiFi graphs (Avg & Peak) | Yes | Yes |
| Speed-scaled animated **Topology** tree | Yes | Yes |
| **Client Devices** with brand icons & continuous live speeds | Yes | Yes |
| **adblock-lean-plus** 24h stats, sparklines & controls | Yes | Yes |
| **Flux Traffic & SQM** live monitor & usage history | Yes | Yes |
| **WireGuard & Tailscale** structured VPN cards | Yes | Yes |
| **Software & Packages** (`Installed` / `Available` / `Updates`) | Yes | Yes |
| **AirView** spectrum & channel scan | — | Yes |
| **MultiWAN (`mwan3`)** automatic status widget | — | Yes |
| **Themes & display** (`Light / Dark / AMOLED`, 90/120 Hz) | Light / Dark | Light / Dark / AMOLED |
| **In-app APK updater** with release notes & cleanup | — | Yes |

---

## Web Interface

> Try it without a router in the [**interactive read-only web demo**](https://vinaykrofficial.github.io/EasyWRT-Personal/demo/).

| Animated Topology | Client Devices |
| :---: | :---: |
| ![Topology](docs/screenshots/web-topology.jpg) | ![Clients](docs/screenshots/web-clients.jpg) |

| Flux Live Monitor | Usage History |
| :---: | :---: |
| ![Flux Live](docs/screenshots/web-flux-live.png) | ![Flux History](docs/screenshots/web-flux-history.jpg) |

---

## Android Companion App

| Dashboard | Topology | Client Devices |
| :---: | :---: | :---: |
| ![Dashboard](docs/screenshots/app-dashboard.jpg) | ![Topology](docs/screenshots/app-topology.jpg) | ![Clients](docs/screenshots/app-clients.jpg) |

| VPN Status | Bandwidth Monitor | Software & Packages |
| :---: | :---: | :---: |
| ![VPN](docs/screenshots/app-vpn.jpg) | ![Bandwidth](docs/screenshots/app-bandwidth.jpg) | ![Software](docs/screenshots/app-software.jpg) |

### Install Android App (Android 8.0+)

<p>
  <a href="https://github.com/vinaykrofficial/EasyWRT-Personal/releases/download/android-v1.1.1/EasyWRT-Android-v1.1.1.apk">
    <img src="https://img.shields.io/badge/Download-EasyWRT--Android--v1.1.1.apk-10b981?style=for-the-badge&logo=android&logoColor=white" alt="Download EasyWRT-Android-v1.1.1.apk" />
  </a>
</p>

1. Download and install **`EasyWRT-Android-v1.1.1.apk`** from the button above (or [Releases](https://github.com/vinaykrofficial/EasyWRT-Personal/releases/tag/android-v1.1.1)).
2. Sign in with your router IP, username, and password — connects directly over OpenWrt `ubus` JSON-RPC with no extra backend.
3. Update anytime from **Settings → App Updates**.

---

## Install on OpenWrt

Supports both **APK** (OpenWrt snapshot / 25+) and **OPKG** (stable) builds over SSH:

```sh
wget -O /tmp/easywrt-install.sh https://raw.githubusercontent.com/vinaykrofficial/EasyWRT-Personal/main/install.sh && sh /tmp/easywrt-install.sh
```

After upgrading, start `collectd` so WiFi throughput history is archived:

```sh
/usr/libexec/easywrt-services start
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

Built on [wpfyorg/EasyWRT](https://github.com/wpfyorg/EasyWRT), [d1-m4ss/adblock-lean-plus](https://github.com/d1-m4ss/adblock-lean-plus), and [ipankajkumar93/flux](https://github.com/ipankajkumar93/flux).

Licensed under the [Apache-2.0 License](LICENSE.md).
