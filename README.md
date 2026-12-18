<!-- HAOKE-EDITION-BANNER -->
# 终极文件管理器专业版 · 浩科优化版（UFM FOSS Haoke Edition）

- **当前正式版本 / Version**：`2.3.3-haoke.3`（`mobileFossRelease`，`versionName = 2.3.3-haoke.3-FOSS`，`versionCode = 334`）
- **公开下载与详情页 / Download Page**：https://www.haoke.org/software/800bcfae35c35d48
- **上游原版 / Upstream**：[Kilowatch/ultimate-file-manager-pro](https://github.com/Kilowatch/ultimate-file-manager-pro) `v2.3.3`（`4349b013ba15d5a350e1236b4981664c419e3fa4`）
- **开源协议 / License**：GNU General Public License v3.0（[`LICENSE`](LICENSE)）
- **应用包名 / Application ID**：`za.kilowatch.ultimatefilemanager.foss`
- **架构与系统 / ABI & SDK**：`arm64-v8a`，`minSdk 26` / `targetSdk 37`
- **APK 体积 / Size**：`70,210,694` bytes（约 `66.96 MB`）
- **APK SHA-256**：`c1fce859776b9731878513b2141b3fe83d959b657bcd2c9dee1b003b79455d2a`
- **独立正式签名证书 SHA-256（RSA-4096, v2+v3）**：`0f35937855c1fd26e5b6955692d4e449dac548923d6aec894cdde7bca7a94c14`
  *(因使用独立签名密钥，不可与上游原版或 QA 包直接覆盖安装；请先备份数据后再切换。)*
- **二进制对应提交与标签 / Binary Commit & Tag**：`60aa1de5b1ff3850093ea6915005f0275c6a1389`（Tag `v2.3.3-haoke.3`）

> 本仓库为本版 GPL-3.0 对应源码。安装包请前往 [浩科工具站详情页](https://www.haoke.org/software/800bcfae35c35d48) 获取；本页下方完整保留上游原版 README 与署名。

## 主要改动 / Key Changes (`2.3.3-haoke.1` ~ `2.3.3-haoke.3`)

- **视觉与主题（`haoke.3`）**：
  - 全新「冰川磨砂浅色（Glacier Editorial Light）」默认主题与配套「石板钴蓝（Slate-Cobalt Dark）」深色主题，完整覆写 Material 3 五级 `colorSurfaceContainer*` 与 `UFM.Dialog` / `UFM.PopupOverlay`，消除弹窗淡紫底色与嵌套双边框。
  - 新增配套自适应应用图标（`ic_launcher*` 与 Android 13+ `ic_launcher_monochrome`）及顶栏双面板矢量徽标。
  - 重构手机端首页：采用 `CoordinatorLayout` + `AppBarLayout` 协调滚动，集成搜索胶囊、真实 `StatFs` / `MediaStore` 内部存储与可移动存储英雄卡、6 列柔和矿物色分类入口（含拉链文件夹压缩包图标）、微信/QQ/下载/Telegram 快捷接收目录胶囊、2×3 常用工具卡与 3 行网络与云端分组卡。
  - 统一修复 `LocaleHelper` `uiMode` 冻结、引导跳过默认启用边缘菜单隐藏顶栏、3 个桌面小组件（及预览）配色与 Provider 着色、`SwitchMaterial` 全局深浅滑块对比度、8 处 `bg_icon_circle_accent` 低对比度/同色图标、FOSS 赞助页白底白字按钮及 Coil 破损图片占位图可见性。
- **签名更新通知（`haoke.3`）**：
  - 接入浩科 Android v1 Ed25519 签名更新校验模块（`za.kilowatch.ultimatefilemanager.updates`，复用项目内置 BouncyCastle，绑定 `softwareId = 800bcfae35c35d48`、包名、通道与正式证书指纹，零新权限、零后台常驻服务、零遥测），在关于页与设置页提供「检查浩科版更新」与「浩科工具站」入口，仅在用户点击后由外部浏览器打开已验签的版本页。
  - *注*：已禁用上游自动更新弹窗，避免向用户推送签名不兼容的原版 APK。
- **功能增强（`haoke.1` ~ `haoke.2`）**：
  - TXT 与 ZIP 中文编码自动识别与手动切换（UTF-8 / GB18030 / GBK / Big5 / Shift_JIS / UTF-16）。
  - 首页分类媒体库升级（优先 Room 索引 + 时间线/文件夹分组切换）与微信/QQ/下载/Telegram 接收目录快捷入口。
  - WebDAV 配置页新增 8 个国内常用服务/NAS 一键预设（OpenList/AList、坚果云、123云盘、夸克/百度、飞牛 fnOS、群晖 DSM、极空间、绿联 NAS）。
  - 双面板当前层级本地文件夹差异对比与勾选同步；APKS/XAPK/APKM 拆分包安装与 `.apks`/`.xapk` 导出补齐；列表项 4 项元数据独立显示开关；重复文件批量删除撤销恢复；开启 `jniLibs.useLegacyPackaging = true` 将 `arm64-v8a` 安装包由 118.22 MB 精简至约 66.96 MB。
  - 系统首选语言严格跟随第 0 项，累计精修 **380+** 处残余中文机翻与错误占位符（含修复 `support@kilowatch.co.za`、`剩余 %1$s / 共 %2$s`、`第 %1$d / %2$d 步`、`已授予`、`Material You`、`外观`、`手机版`、`Root 状态` 等）。

## 构建方式 / Build Instructions

```bash
git clone --recurse-submodules https://github.com/zh1414319052-lgtm/ultimate-file-manager-pro-haoke.git
cd ultimate-file-manager-pro-haoke
# 配置 Android SDK (compileSdk 37, NDK 28.2.13676358, CMake 3.31.6) 与 JDK 21
./gradlew :app:assembleMobileFossRelease -PdevAbi=arm64-v8a
```

- 依赖子模块：`app/src/main/cpp/libnfs`（`sahlberg/libnfs@589e23304a30ffe9624f24a8a8955240a66ec98e`，见 `.gitmodules`）；`app/libs/rclone.aar` 已随仓库提供。
- 构建产物为未签名 Release APK，请使用 `zipalign` 与自有签名证书通过 `apksigner` 签名。

## 验证记录 / Verification (`2.3.3-haoke.3`)

- **单元测试**：`HaokeUpdateValidatorTest` **7/7 通过**（`0.291s`，覆盖签名篡改、未知公钥、跨产品/跨通道/错证书隔离、过期/回滚/同修订摘要篡改、SDK/ABI 兼容、防抖/稍后/忽略/持久化失败回滚）。
- **静态检查**：`:app:lintVitalAnalyzeMobileFossRelease` & `:app:lintVitalReportMobileFossRelease` 独立运行通过（`Exit=0`）；权限保持 33 项（0 新增）；`inspect_apk.py` 为 `unmodified`。
- **真机实测与流畅度**（OnePlus `PKG110`，Android 17 / API 37，`1080×2376 @ 480 dpi`，`120 Hz`，Release 正式包）：
  - 引导完成后冷启动 `TotalTime = 493 ms`（`WaitTime = 500 ms`）。
  - `dumpsys gfxinfo`（631 帧）：`Janky frames = 14 (2.22%)`，`P50 = 5 ms`，`P95 = 11 ms`，`P99 = 27 ms`；`Skipped frames = 0`、`Davey! = 0`、`FATAL/ANR = 0`。
  - 已实拍验证启动引导、浅/深色首页与切换、快捷目录弹窗、分类媒体库、设置/外观、关于页、手动检查更新安全提示及桌面自适应图标裁切。

## 已知限制 / Known Limitations

- 仅打包 `arm64-v8a`（不包含 32 位 `armeabi-v7a` 或 `x86/x86_64`）。
- 启用 `useLegacyPackaging = true`（`extractNativeLibs="true"`）压缩 32 个 `.so` 以缩小下载体积；安装后系统会解压 `.so`，本机占用略增。
- 上游全库 6,900+ 字符串中仍可能存在个别未触及子页的轻微机翻（如展开“设置及更多”中的 `合法的` 对应 `Legal`）。
- 桌面小组件已在浅/深色布局与 Provider 代码层完成适配，但尚未在系统桌面启动器添加真实小组件实例逐一点击验证。

---

<div align="center">
  <img src="app/src/main/assets/remote/logo.png" width="128" height="128" alt="Ultimate File Manager Pro Logo" />

  <h1>Ultimate File Manager Pro</h1>

  <p><b>The Ultimate Dual-Pane File Manager for Android Mobile, Android TV, Windows PC, and Linux.</b></p>

  <p>
    <a href="https://www.kilowatch.co.za"><img src="https://img.shields.io/badge/Website-kilowatch.co.za-0066CC?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Website" /></a>
    <a href="https://github.com/Kilowatch/ultimate-file-manager-pro/releases"><img src="https://img.shields.io/github/v/release/Kilowatch/ultimate-file-manager-pro?style=for-the-badge&logo=github&color=2ea44f" alt="Latest Release" /></a>
    <a href="https://play.google.com/store/apps/details?id=za.kilowatch.ultimatefilemanager"><img src="https://img.shields.io/badge/Google%20Play-Ultimate%20File%20Manager%20Pro-00875A?style=for-the-badge&logo=google-play&logoColor=white" alt="Google Play" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL_v3-blue?style=for-the-badge&logo=gnu" alt="GPL v3 License" /></a>
    <a href="https://github.com/sponsors/Kilowatch"><img src="https://img.shields.io/badge/Sponsor-Kilowatch-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white" alt="Sponsor" /></a>
    <a href="https://xdaforums.com/t/app-free-ultimate-file-manager-pro-dual-pane-android-mobile-android-tv-foss-edition-available.4791958/"><img src="https://img.shields.io/badge/XDA-Forum-F6821F?style=for-the-badge&logo=xda-developers&logoColor=white" alt="XDA Forum" /></a>
    <a href="https://www.reddit.com/r/UFManagerPro/"><img src="https://img.shields.io/badge/Reddit-r%2FUFManagerPro-FF4500?style=for-the-badge&logo=reddit&logoColor=white" alt="Subreddit" /></a>
  </p>
</div>

---

## 📋 Table of Contents

- [Overview](#-overview)
- [Screenshots](#-screenshots)
- [Download Releases](#-download-releases)
- [Features](#-features)
- [FOSS Edition vs. Store Edition](#-foss-edition-vs-store-edition)
- [App Size & Storage Footprint](#-app-size--storage-footprint)
- [Windows Companion App](#-windows-companion-app)
- [Linux Companion App](#-linux-companion-app)
- [Building the Android App](#-building-the-android-app)
- [AI Usage & Quality Assurance](#-ai-usage--quality-assurance)
- [Community & Support](#-community--support)
- [License](#-license)

---

## 🌟 Overview

**Ultimate File Manager Pro (UFM)** is a high-performance, feature-packed dual-pane file manager designed for power users across **Android Mobile**, **Android TV / Fire TV**, **Windows PC**, and **Linux**. Built with privacy, efficiency, and speed in mind, UFM allows seamless side-by-side file operations, LAN auto-discovery, remote PC pairing, and multi-protocol network storage access.

This repository contains the official **Free and Open Source Software (FOSS)** edition of UFM.

> [!NOTE]
> **Development & Quality Assurance:** AI assistance is utilized during development—primarily for UX/UI design—accounting for only about 20% of the application. All code is thoroughly inspected and must pass strict QA, UAT, and security reviews before being committed. [Learn more about our verification steps below](#-ai-usage--quality-assurance).

---

## 📦 Download Releases

Pre-compiled production binaries for all supported platforms are published on every [GitHub Release](https://github.com/Kilowatch/ultimate-file-manager-pro/releases/latest).

| Target Platform | Asset File Name | Description | Type |
|---|---|---|---|
| 📱 **Android Mobile** | [`mobile-foss-release.apk`](https://github.com/Kilowatch/ultimate-file-manager-pro/releases/latest/download/mobile-foss-release.apk) | Phones & Tablets build | APK Package |
| 📺 **Android TV / Fire TV** | [`tv-foss-release.apk`](https://github.com/Kilowatch/ultimate-file-manager-pro/releases/latest/download/tv-foss-release.apk) | D-pad remote optimized TV build | APK Package |
| 💻 **Windows Desktop** | [`ufm-windows-portable.exe`](https://github.com/Kilowatch/ultimate-file-manager-pro/releases/latest/download/ufm-windows-portable.exe) | Single-file portable companion (No installation required) | Standalone EXE |
| 💻 **Windows Desktop** | [`UltimateFileManagerProCompanion_x64-setup.exe`](https://github.com/Kilowatch/ultimate-file-manager-pro/releases/latest/download/UltimateFileManagerProCompanion_x64-setup.exe) | 64-bit Windows Setup Installer | Setup EXE |
| 💻 **Windows Desktop** | [`UltimateFileManagerProCompanion_x64_en-US.msi`](https://github.com/Kilowatch/ultimate-file-manager-pro/releases/latest/download/UltimateFileManagerProCompanion_x64_en-US.msi) | 64-bit Windows MSI Package Installer | MSI Installer |
| 🐧 **Linux Desktop** | [`ufm-companion-x86_64.AppImage`](https://github.com/Kilowatch/ultimate-file-manager-pro/releases/latest/download/ufm-companion-x86_64.AppImage) | Universal Wayland-first Linux AppImage (No installation required) | AppImage |
| 🐧 **Linux Desktop** | [`ufm-companion_amd64.deb`](https://github.com/Kilowatch/ultimate-file-manager-pro/releases/latest/download/ufm-companion_amd64.deb) | Debian / Ubuntu 64-bit package installer | DEB Package |
| 🐧 **Linux Desktop** | [`ufm-companion-x86_64.rpm`](https://github.com/Kilowatch/ultimate-file-manager-pro/releases/latest/download/ufm-companion-x86_64.rpm) | Fedora / RHEL / openSUSE 64-bit package installer | RPM Package |
| 🐧 **Linux Desktop** | [`ufm-companion-bin (AUR)`](https://aur.archlinux.org/packages/ufm-companion-bin) | Arch Linux AUR package (wraps the official AppImage) | AUR |
| 📦 **Source Code** | [GitHub Releases](https://github.com/Kilowatch/ultimate-file-manager-pro/releases/latest) | Complete source code archives | Zip / Tarball |

> [!TIP]
> **Quick Installation on Android TV / Fire TV:**
> You can quickly install the TV edition on TV devices using the popular **Downloader** app by AFTVnews (available on Amazon Appstore & Google Play Store):
> 1. Open the **Downloader** app on your TV device.
> 2. Enter Quick Code **`1581139`** in the URL / Search bar.
> 3. The TV APK will automatically download and start installation.

---

## ✨ Features

- ⚡ **Dual-Pane Efficiency**: Side-by-side file viewing and management for effortless drag, drop, copy, and move operations.
- 🖥️ **Native Desktop Companions (Windows & Linux)**: Connect your Windows or Linux PC (Wayland-first, Sway/Hyprland compatible) and Android device over local Wi-Fi with PIN authentication and TLS certificate pinning—no cloud required.
- 🚀 **1-Click APK Sideloading**: Drag-and-drop `.apk` or `.xapk` files onto the PC Companion zone to install them remotely on your TV or phone.
- ☁️ **Self-Hosted Network Storage**: Full integration with **SMB**, **SFTP**, **FTP**, **WebDAV**, and **AWS S3**.
- 🛡️ **100% Privacy & FOSS**: Free of closed-source SDKs, Google tracking services, and invasive analytics.
- 📺 **Android TV Native Interface**: Full D-pad navigation, Leanback UI design, and quick action bars tailored for big-screen remotes.

---

## 📸 Screenshots

<!-- 📸 Screenshots — drop-in files → docs/screenshots/: mobile-main.jpeg, mobile-cloud.jpeg, mobile-storage-access.jpeg (portrait ~1080×2340), tv-browser.jpeg (16:9). See docs/screenshots/README.md. Remove this comment once all images are added. -->

### 📱 Mobile

<table align="center">
  <tr>
    <td align="center"><img src="docs/screenshots/mobile-main.jpeg" alt="Main file manager screen" width="280"></td>
    <td align="center"><img src="docs/screenshots/mobile-cloud.jpeg" alt="Network and cloud storage - SMB, SFTP, WebDAV, and more" width="280"></td>
    <td align="center"><img src="docs/screenshots/mobile-storage-access.jpeg" alt="Storage access" width="280"></td>
  </tr>
  <tr>
    <td align="center"><b>Main screen</b></td>
    <td align="center"><b>Network &amp; cloud</b></td>
    <td align="center"><b>Storage access</b></td>
  </tr>
</table>

> 🔐 When you first set up UFM you choose how much storage it can reach: grant access to the **specific folders** you select, or allow **full access** to all files on your device. No root required.

### 📺 Android TV / Fire TV

**Big-screen browser**

![Android TV and Fire TV big-screen browser](docs/screenshots/tv-browser.jpeg)

---

## ⚖️ FOSS Edition vs. Store Edition

To comply with open-source software guidelines and maximize privacy, the **FOSS build** removes all proprietary analytics and store dependencies:

| Feature / Component | FOSS Build (GitHub) | Store Build (Google Play / Amazon) |
|---|---|---|
| **Privacy & Analytics** | 🚫 Zero Trackers / Zero Telemetry | Google Firebase / Crashlytics |
| **Proprietary Cloud (Google Drive, OneDrive, Dropbox)** | 🚫 Omitted (Requires closed SDKs) | ✅ Included |
| **Open Cloud (WebDAV, SFTP, SMB, FTP, S3)** | ✅ Full Access | ✅ Full Access |
| **In-App Billing** | 🚫 Direct GitHub Sponsor links | Google Play Store Billing |
| **Source Code License** | GPL v3.0 | Proprietary Build Variants |

---

## 📦 App Size & Storage Footprint

The standalone FOSS release is packaged as a universal, all-in-one APK (**~300 MB**) that includes native support for all 4 major Android CPU architectures (**ARM64**, **ARMv7**, **x86_64**, and **x86**). When installed on a device, only the device's specific architecture is used, resulting in an installed device footprint of **~120–210 MB**.

Instead of a barebones file explorer that offloads file operations to external cloud servers or requires 3rd-party companion apps, UFM is a **complete, 100% offline, privacy-first standalone workstation**:

| Component / Layer | Download Size | Installed Footprint | What It Does |
| :--- | :---: | :---: | :--- |
| ☁️ **Native Go Cloud & SMB Engine** | **~97 MB** *(All 4 ABIs)* | **~24 MB** | High-performance Go runtime, Rclone cloud sync & pure Go SMB2/3 |
| 📥 **Native BitTorrent Engine** | **~59 MB** *(All 4 ABIs)* | **~13–15 MB** | High-performance C++ `libtorrent` engine with zero-seeding compliance |
| 🎬 **FFmpeg Video Thumbnailer** | **~42 MB** *(ARM ABIs)* | **~22 MB** | Built-in offline MKV, MP4, AVI, FLV thumbnail generator |
| 🖼️ **Modern Image Decoders (JXL & AVIF)** | **~75 MB** *(All 4 ABIs)* | **~17 MB** | Native JPEG XL and AVIF image decoding engines |
| 🗜️ **Archives, NFS & Network Engine** | **~4 MB** *(All 4 ABIs)* | **~1 MB** | High-speed ZSTD compression, native NFS v2/v3/v4 mounts |
| ⚡ **App Core, UI & Translations** | **~25 MB** | **~35–80 MB** *(with ART cache)* | 18 full language translations, PDF/Office viewers, Wi-Fi PC server |
| **TOTAL FOOTPRINT** | **~300 MB** *(Universal APK)* | **~120–210 MB** *(Device)* | **Saves 350 MB+ compared to installing 6+ separate apps** |

> 📖 *For a detailed non-technical and technical cross-architecture breakdown, see [`size.md`](size.md).*

---

## 🖥️ Windows Companion App

UFM includes a native Windows desktop companion built with Rust and Tauri for ultra-low resource usage and instant performance.

| Feature | Details |
|---|---|
| 📁 **Dual-Pane File Browser** | Browse local Windows drives alongside connected Android filesystems |
| ⬆️⬇️ **Wi-Fi Transfer** | Fast folder tree sync and byte-accurate transfer progress |
| 📦 **Remote Sideloading** | Instantly sideload applications onto TV or Mobile from your desktop |
| 🔐 **Local Security** | High-security TLS handshake with dynamic PIN verification |
| 🔍 **Zero-Conf Discovery** | Automatic LAN discovery (mDNS / local broadcast) |

### Building the Windows Companion
```bash
cd UFM-Windows
npm install
npm run tauri dev      # Development mode
npm run tauri build    # Production build (.exe & .msi)
```
*Detailed Windows documentation can be found at [UFM-Windows/README.md](UFM-Windows/README.md).*

---

## 🐧 Linux Companion App

UFM includes a native, Wayland-first Linux desktop companion built with Rust, GTK3, WebKitGTK, and Tauri 2. Designed for power users, it seamlessly integrates with standard desktop environments (GNOME, KDE Plasma) as well as modern Wayland tiling window managers (Hyprland, Sway, Niri).

| Feature | Details |
|---|---|
| 🪟 **Wayland-First Architecture** | Native Wayland protocol support, compositor server-side decorations (SSD), and proper `app_id` (`za.kilowatch.ufm-companion`) for window manager rules |
| 📁 **Dual-Pane File Browser** | Browse local POSIX storage (`/`, `$HOME`, `/media`, `/mnt`) side-by-side with connected Android devices |
| ⬆️⬇️ **Wi-Fi Streaming Transfer** | High-throughput chunked streaming transfer with real-time byte progress callbacks |
| 📦 **Remote Sideloading** | Drag-and-drop `.apk` or `.xapk` files onto the sideload zone to install applications remotely on your TV or phone |
| 🔐 **TOFU TLS Pinning** | Trust-On-First-Use SHA-256 certificate fingerprint verification and dynamic PIN authentication |
| 🔍 **Zero-Conf Discovery** | Subnet-targeted UDP broadcast auto-discovery on local Wi-Fi |

### Building & Running the Linux Companion

#### Install (pick one)

```bash
# ⚡ One-line install (Linux: auto-picks .deb / .rpm / AUR / AppImage)
curl -fsSL https://raw.githubusercontent.com/Kilowatch/ultimate-file-manager-pro/main/UFM-Linux/scripts/install.sh | sh

# Pinned release, non-interactive:
curl -fsSL https://raw.githubusercontent.com/Kilowatch/ultimate-file-manager-pro/main/UFM-Linux/scripts/install.sh | sh -s -- --tag v2.1.8 --yes
```

```bash
# AppImage (universal, no install)
chmod +x ufm-companion-x86_64.AppImage
./ufm-companion-x86_64.AppImage

# Debian / Ubuntu
sudo apt install ./ufm-companion_amd64.deb

# Fedora / RHEL / openSUSE
sudo dnf install ./ufm-companion-x86_64.rpm
# openSUSE: sudo zypper install ./ufm-companion-x86_64.rpm

# Arch Linux (AUR wraps the official AppImage → /opt/ufm-companion)
yay -S ufm-companion-bin
# or: paru -S ufm-companion-bin
```

> AUR sources live in [`UFM-Linux/packaging/aur/`](UFM-Linux/packaging/aur/) and the
> published package is at https://aur.archlinux.org/packages/ufm-companion-bin.

#### Prerequisites (Debian / Ubuntu / Pop!_OS)
```bash
sudo apt update && sudo apt install -y \
  libwebkit2gtk-4.1-dev \
  build-essential \
  curl \
  wget \
  file \
  libssl-dev \
  libayatana-appindicator3-dev \
  librsvg2-dev
```

#### Development & Packaging
```bash
cd UFM-Linux
npm install

# Run in development mode
npm run tauri dev

# Build universal AppImage, Debian and RPM packages
npm run tauri build -- --bundles appimage,deb,rpm
```
*Detailed Linux companion documentation can be found at [UFM-Linux/README.md](UFM-Linux/README.md).*
*AUR packaging sources: [UFM-Linux/packaging/aur/](UFM-Linux/packaging/aur/).*

---

## 🛠️ Building the Android App

To compile UFM from source using Gradle:

### Debug Builds (For local development)
```bash
# Android Mobile
./gradlew assembleMobileFossDebug

# Android TV
./gradlew assembleTvFossDebug
```

### Production Release Builds
```bash
# Android Mobile Release
./gradlew assembleMobileFossRelease

# Android TV Release
./gradlew assembleTvFossRelease
```
*Note: Signed release packages require configured signing keys in `app/build.gradle.kts` or `apksigner`.*

---

## 🛡️ AI Usage & Quality Assurance

Ultimate File Manager Pro maintains a transparent and disciplined approach to software development. While artificial intelligence is leveraged to accelerate development workflows, human oversight, rigorous engineering, and uncompromising security standards govern every single commit.

### 🤖 Role and Scope of AI (~20% of the Application)

AI tooling accounts for **approximately 20%** of the project's overall codebase, focused primarily on:
- **UX/UI Design & Ergonomics**: Designing modern layout structures, theme palettes (including high-contrast and colorblind modes), responsive dual-pane split views, and TV Leanback UI cards.
- **UI Prototyping & Styling**: Refining CSS/Tauri styles for the Windows companion and XML layouts for Android mobile and TV.
- **Micro-Interactions & Polish**: Scaffolding visual transitions, focus states, and user feedback cues.

> [!IMPORTANT]
> **Critical Systems Are 100% Human-Architected**: AI is never used autonomously for security-critical logic, low-level I/O primitives, cryptographic handshakes (TLS pinning / PIN pairing), background transfer engines, or protocol implementations (Go SMB/Rclone, SFTP, NFS, WebDAV, AWS S3).

### 🔍 How We Do It: The 4-Step Verification Gate

Every contribution—whether AI-assisted or human-written—must advance through four mandatory validation stages before it can be merged or committed to the repository:

```
┌────────────────────────┐
│  AI / Developer Draft  │
└───────────┬────────────┘
            │
            ▼
┌────────────────────────┐
│ 1. Code Inspection     │ ──► Manual review, static analysis & architectural validation
└───────────┬────────────┘
            │
            ▼
┌────────────────────────┐
│ 2. Quality Assurance   │ ──► Automated unit tests, syntax linters & layout regression
└───────────┬────────────┘
            │
            ▼
┌────────────────────────┐
│ 3. User Acceptance     │ ──► Real-device testing (Phone, Tablet, TV remote, PC)
└───────────┬────────────┘
            │
            ▼
┌────────────────────────┐
│ 4. Security Audit      │ ──► Zero-telemetry audit, scoped storage, R8 rules & pre-commit gate
└───────────┬────────────┘
            │
            ▼
┌────────────────────────┐
│   Committed to Repo    │
└────────────────────────┘
```

#### 1. 👁️ Step 1: Code Inspection & Human Peer Review
- **Full Source Inspection**: Every generated line or suggestion is critically audited line-by-line by human maintainers before entering the codebase.
- **Architectural Conformance**: Code must adhere strictly to repository patterns, including dual-pane coordination, clean separation of concerns, and Kotlin/Rust best practices.
- **Anti-Bloat & Dependency Minimization**: Generated code is stripped of unnecessary abstractions, unused dependencies, or boilerplate that could inflate APK/binary size or degrade runtime performance.

#### 2. 🧪 Step 2: Quality Assurance (QA)
- **Automated Test Execution**: All existing unit and integration tests (such as transfer preflight checks, conflict resolution, and state engines) are run to verify zero regressions.
- **Cross-Form-Factor Consistency**: Layouts are validated across dynamic aspect ratios, split-screen multi-window modes, and orientations (portrait and landscape).
- **TV D-Pad Focus Validation**: Android TV interfaces undergo specialized focus-engine verification to ensure smooth 5-way D-pad navigation without dead zones or focus traps.

#### 3. 📱 Step 3: User Acceptance Testing (UAT)
- **Physical Hardware Testing**: Builds are deployed and tested on physical hardware—including Android smartphones, tablets, Android TV / Fire TV streaming sticks/boxes, and Windows 10/11 desktops.
- **Real-World File Workflows**: Core file operations are tested under actual operating conditions: handling thousands of files, large multi-gigabyte transfers over local Wi-Fi, background task persistence, and network disconnect/resume scenarios.
- **Touch & Remote Ergonomics**: Real-world usability checks ensure touch targets meet accessibility standards on mobile, while remote navigation feels natural and fast on TV screens.

#### 4. 🔒 Step 4: Security & Privacy Audits (Pre-Commit Gate)
- **Zero-Telemetry & Privacy Enforcement**: The FOSS build is verified to ensure zero analytics SDKs, trackers, third-party network pings, or background data collection are present.
- **Least-Privilege Scoped Storage**: Permissions are audited to guarantee UFM only requests the exact Android permissions required for user-selected storage access.
- **Cryptographic & Network Safety**: TLS certificate pinning and PIN authentication logic for the Windows companion app are audited for tamper resistance.
- **R8 / ProGuard Optimization Audits**: Custom keep rules are reviewed to prevent reflection vulnerabilities and maintain >80% optimization, obfuscation, and shrinking scores without leaking symbols.
- **Commit Gate Sign-Off**: Only after passing all four verification levels is code authorized to be committed to the repository.

---

## 💖 Community & Support

Support project development, ask questions, or connect with the community:

- 🌐 **Website**: [www.kilowatch.co.za](https://www.kilowatch.co.za)
- 💖 **GitHub Sponsors**: [Sponsor @Kilowatch](https://github.com/sponsors/Kilowatch)
- 💬 **XDA Developers Forum**: [Ultimate File Manager Pro on XDA](https://xdaforums.com/t/app-free-ultimate-file-manager-pro-dual-pane-android-mobile-android-tv-foss-edition-available.4791958/)
- Reddit Community: [r/UFManagerPro](https://www.reddit.com/r/UFManagerPro/)

---

## 📄 License

Ultimate File Manager Pro is licensed under the **GNU General Public License v3.0**. See the [LICENSE](LICENSE) file for complete details.
