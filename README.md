<div align="center">

<img src="docs/assets/agy-mobile-logo.png" alt="Agy Mobile Logo" width="128" />

# Agy Mobile

**Full Desktop Google Antigravity Workspace — 100% Native on Android.**  
*Embedded `proot` runtime · Native ARM64 KleidiAI Live Whisper · Resizable Mini Overlay · 46 On-Device MCP Tools · 1-Tap OTA & Marketplace*  
**Zero Termux · Zero PC · Zero Server Required**

<br/>

<a href="https://github.com/Aizen-pixel/agy-phone/releases/latest">
  <img src="https://img.shields.io/github/v/release/Aizen-pixel/agy-phone?style=for-the-badge&logo=github&label=Release&color=3B82F6&labelColor=18181B" alt="Latest Release"/>
</a>
<a href="https://github.com/Aizen-pixel/agy-phone/releases/latest">
  <img src="https://img.shields.io/github/downloads/Aizen-pixel/agy-phone/total?style=for-the-badge&logo=android&label=Downloads&color=10B981&labelColor=18181B" alt="Downloads"/>
</a>
<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.agyphone.assistant%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FAizen-pixel%2Fagy-phone%22%2C%22author%22%3A%22Aizen-pixel%22%2C%22name%22%3A%22Agy%20Mobile%22%2C%22additionalSettings%22%3A%22%7B%5C%22apkFilterRegEx%5C%22%3A%5C%22%5EAgy-Mobile-v%5B0-9.%5D%2B-release%5C%5C.apk%24%5C%22%7D%22%7D">
  <img src="https://img.shields.io/badge/Obtainium-1--Tap%20Track-8B5CF6?style=for-the-badge&logo=android&logoColor=white&labelColor=18181B" alt="Track with Obtainium"/>
</a>
<img src="https://img.shields.io/badge/Android-10%2B%20(arm64--v8a)-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=18181B" alt="Android 10+ arm64"/>
<img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=18181B" alt="Kotlin Jetpack Compose"/>
<img src="https://img.shields.io/badge/MCP%20Tools-46%20On--Device-F59E0B?style=for-the-badge&logo=probot&logoColor=white&labelColor=18181B" alt="46 On-Device MCP Tools"/>
<img src="https://img.shields.io/badge/Voice-KleidiAI%20Whisper%20Offline-06B6D4?style=for-the-badge&logo=audiomack&logoColor=white&labelColor=18181B" alt="Offline KleidiAI Whisper"/>

<br/><br/>

[**⬇️ Download Latest APK (`v1.3.0`)**](https://github.com/Aizen-pixel/agy-phone/releases/latest) ·
[**ℹ️ About**](#-about-agy-mobile) ·
[**✨ Features**](#-features) ·
[**🎙️ Live Voice**](#%EF%B8%8F-dual-model-native-kleidiai-voice) ·
[**🚀 Quick Install**](#-quick-install-5-steps) ·
[**🏗️ Architecture**](#%EF%B8%8F-architecture) ·
[**❓ FAQ**](#-faq--troubleshooting)

</div>

---

## ℹ️ About Agy Mobile

**Agy Mobile** brings the complete **Google Antigravity** agentic coding & personal assistant experience directly onto your Android phone inside a single standalone app.

Unlike thin chat wrappers or SSH clients, Agy Mobile embeds the **entire execution stack** inside private Android app storage — `proot` Linux environment, Node.js bridge, Google Antigravity CLI (`agy`), hardware-accelerated **ARM64 KleidiAI `whisper.cpp`**, an embedded **Chromium Browser**, and a **46-tool local Android MCP server**.

| Specification | Details |
|---|---|
| 📱 **Platform** | Android 10+ (`API 29+`), 64-bit `arm64-v8a` |
| 🧠 **AI Runtime** | Official Google Antigravity CLI (`agy`) + all Antigravity models & efforts |
| 🔐 **Account & Privacy** | **100% on-device** — every user signs into *their own* Google Antigravity account; no third-party backend or shared quotas |
| 🌐 **Connectivity** | Works anywhere over **Wi-Fi, 4G, or 5G** — no laptop or local network required |
| 💾 **Storage** | ~54 MB APK + ~421 MB one-time engine install *(+ optional 452 MB Whisper Large-v3-Turbo)* |
| 🔋 **RAM** | 6 GB minimum · 8–12 GB recommended for Dual-Model Whisper Large-v3-Turbo |

---

## ✨ Features

### 🖥️ Desktop Antigravity UI & Live Task Experience
- **True Carbon-Charcoal Aesthetic:** Matches Desktop Antigravity with live `/theme` presets (`Carbon`, `AMOLED`, `Midnight`, `Tokyo Night`) and optional drifting snow + composer snowdrift animation.
- **Exact Animated Task Cards:** Live 2×2 pulsing-dot `Working for Xs` step checklist and collapsible tool activity timeline.
- **Interactive Diff & Image Inspection:** Tap any **`Edited [EXT] file +add -del`** pill to open the native syntax-colored code/diff sheet, or tap any generated/captured image for a full-screen lightbox with 1-tap Save.
- **Bottom-Pinned Composer:** Chat stays cleanly anchored right above the 2-row composer + keyboard with zero gap, `+` photo/camera/file attachments, grouped **Model + Effort** picker, **`Turbo` / `Auto` / `Accept Edits` / `Plan`** permission switcher, circular **Context Window** ring, and live **Account Usage & Quotas**.

### 🪟 Resizable Agy Mobile Mini Overlay
- Summon **Agy Mobile Mini** floating over *any* Android app.
- **Drag to move** by the header and **drag the bottom-right corner** to resize freely (dimensions persist across sessions).
- **3 Adaptive Responsive Tiers (`Compact` / `Medium` / `Large`)** with 1-tap preset cycling, floating `/` & `@` popups, Markdown, inline images, live voice, and animated task cards.

### 🎙️ Dual-Model Native KleidiAI Voice
- **Native ARM64 `libwhisper_server.so`:** Compiled natively for Android with **ARMv8.2 `FP16 + DOTPROD + I8MM + KleidiAI`** hardware acceleration (runs directly outside `proot` — **3.5× to 11× faster** than `proot` CPU) plus a custom `whisper.cpp` fix eliminating redundant double-encoding on `-l auto`.
- **Instant Live Word Streaming:**
  - Ships ready out of the box with **`ggml-base-q4_0.bin`** (~440 ms live partial chunks as you speak).
  - **1-Tap Upgrade in Settings → Voice & audio** downloads **`ggml-large-v3-turbo-q4_0.bin`** (452 MB) for seamless **Dual-Model Streaming** (~440 ms live preview while talking → **Large-v3-Turbo** multilingual finalization for English, Uzbek, Russian, Turkish, and 95+ languages).
- **Engine Switcher & Hands-Free Mode:** Switch anytime between **Whisper Large-v3-Turbo (Multilingual)** and **Google Speech Live**, with optional hands-free TTS conversation loop.

### 🔌 MCP Marketplace, Multi-Agent Backends, Home Widget, Safety Guardrails & OTA
- **Android Home-Screen Widget:** Resizable dark-carbon widget showing live **Gemini 5h & Weekly quota progress bars**, active backend badge, and 1-tap **Chat / Mini / Voice** launchers + manual refresh.
- **Action Safety Guardrails:** Enabled by default in **Settings → Appearance & permissions** — automatically pauses and prompts you with a 60-second **Allow Once / Deny** dialog before sending SMS/notification replies, placing calls, changing system settings, running destructive Shizuku commands, or tapping sensitive **Buy / Pay / Send / Delete** UI buttons.
- **Multi-Agent Backend Switcher:** Run **Google Antigravity (`agy`)** by default or switch on-device to **Claude Code (`claude`)**, **OpenAI Codex (`codex`)**, or **OpenCode (`opencode`)** with 1-tap in-app `npm` install inside the embedded Linux runtime.
- **MCP & Plugin Marketplace (`/marketplace` or Settings):** 1-tap install & toggle curated ARM64-ready MCP servers across *Built for Android*, *Docs & Dev*, and *Reasoning & Memory* — including bundled zero-API-key **Local Web Search & Fetch** (DuckDuckGo + Bing RSS), **Context7 Docs**, **DeepWiki**, **GitHub Official MCP**, **Hugging Face**, **Memory Knowledge Graph**, **Sequential Thinking**, **Scoped Android Folder Access**, plus **Custom HTTP / Stdio MCP** servers.
- **1-Tap GitHub Releases OTA Updater + Obtainium Support:** Check for new releases right inside **Settings → Updates & backup** with live progress + automatic **SHA-256 checksum verification**, or track releases automatically via Obtainium.
- **Safe Backup & Restore (`.zip`):** Export or restore app settings, sanitized CLI settings, custom rules, skills, agents, and SSH host metadata via Android Storage Access Framework — **OAuth logins, Bearer tokens, API keys, and private keys are strictly excluded** by design.

### ⚡ Full Antigravity Slash Commands & Workspace Sidebar
| Category | Included Capabilities |
|---|---|
| 💬 **45+ Slash Commands (`/`)** | `/plan`, `/grill-me`, `/goal`, `/swarm`, `/teamwork`, `/boost`, `/run-workflow`, `/browser`, `/generative_ui`, `/schedule`, `/automation`, `/btw`, `/diff`, `/artifact`, `/projects`, `/add-dir`, `/plugin`, `/mcp`, `/agents`, `/terminal`, `/fork`, `/rewind`, `/compact`, `/rename`, `/copy`, `/theme`, `/remote-control`, `/changelog`, `/update`, plus dynamic `/<skill>` discovery |
| 🏷️ **`@` Mentions** | Autocomplete `@file`, `@rule`, `@skill`, and `@mcp` directly in Chat and Mini |
| 📂 **All Files Access (`/sdcard`)** | Native `/sdcard` and `/storage/emulated/0` mounts inside the embedded Linux environment + Projects Explorer (`/root/projects` & `/sdcard/AgyProjects`) |
| 🗂️ **Sidebar Workspace** | Git Diff & Artifacts review, Plugins / Skills / Rules / MCP / Custom Agents manager, Swarm Board, Background Automations, Built-in Chromium Browser (`localhost` + **Take Control / Hand Back**), Integrated Terminal, and SSH |
| 🧩 **Interactive Inline Cards** | Native clickable `/grill-me` option pickers, Plan **Proceed** approval cards, interactive HTML/JS generative UI widgets, dismissible `/btw` replies, and message quoting |

### 🛠️ 46 On-Device Android MCP Tools
| Group | What Agy Can Do on Your Phone |
|---|---|
| 👆 **Screen & Accessibility** | Read full live UI tree, capture screenshots, `tap`, `long_press`, `swipe`, `scroll`, `type_text`, `press_back` / `home` / `recents`, launch any installed app |
| 🔔 **Notifications & Comms** | Read active notifications, reply inline, send/read SMS, search contacts, place calls, view calendar events |
| 📁 **Files & Media** | Read/write/list `/sdcard` files, capture photos, toggle flashlight, read/write clipboard, set alarms & timers, adjust volume/brightness |
| 🌐 **Built-in Browser** | Open URLs or local `localhost` dev servers inside the built-in Chromium browser, click/type/snapshot DOM, or hand control to the user |
| ⚙️ **System & Shell** | Battery/network/device status, persistent background automations, embedded Linux shell, and optional Shizuku elevated shell integration |

---

## 🚀 Quick Install (5 Steps)

> Works on any **64-bit (`arm64-v8a`) Android 10+ phone**. Existing `v1.x` users can install `v1.3.0` directly on top (or update in 1 tap via **Settings → Updates & backup** / **Obtainium**).

1. **⬇️ Install the APK**
   - Download **`Agy-Mobile-v1.3.0-release.apk`** from [**GitHub Releases**](https://github.com/Aizen-pixel/agy-phone/releases/latest) and install it *(enable "Install unknown apps" once when Android prompts)*.
2. **📦 Install the Built-in Engine (1 Tap)**
   - Open **Agy Mobile** → **Setup** tab → tap **Download & Install Engine**.
   - Automatically downloads the sanitized `agy-engine-arm64.tar.gz` (~421 MB) from GitHub Releases and unpacks it inside private app storage.
3. **🔑 Sign In with Your Own Google Account**
   - In **Setup**, tap **Sign in with Google**, finish login in your browser, paste the authorization code back into **Agy Mobile**, and tap **Complete Sign-In**.
4. **🛡️ Grant Permissions (Guided in Setup)**
   - **Microphone** — live voice dictation & hands-free loop
   - **Display over other apps** — resizable floating **Agy Mobile Mini**
   - **Accessibility & Notification Listener** — screen reading, gestures & notification control
   - **All Files Access** — read/write `/sdcard` files anywhere on your phone
   - **Unrestricted Battery** — keeps background tasks & voice servers responsive
5. **🎙️ *(Optional)* Upgrade to Multilingual Whisper Large-v3-Turbo**
   - Open **Settings → Voice & audio** → tap **Download** next to **`Large-v3-Turbo Q4_0`** (452 MB) for high-accuracy multilingual speech-to-text (English, Uzbek, Russian, Turkish, etc.).

<details>
<summary><b>📱 Android 13+ / Honor MagicOS / HyperOS / OneUI Restricted Settings Tip</b></summary>

For sideloaded APKs, Android hides the **Accessibility** and **Notification Listener** switches until you allow restricted settings once:
1. Open Android **Settings → Apps → Agy Mobile**.
2. Tap **⋮** (top-right corner) → **Allow restricted settings** (confirm with fingerprint/PIN).
3. Return to **Agy Mobile → Setup** and enable Accessibility & Notification Listener.

</details>

---

## 🏗️ Architecture

```mermaid
flowchart LR
    UI["📱 Agy Mobile UI & Resizable Mini<br/>(Kotlin + Jetpack Compose)"]
    WK["🎙️ Native KleidiAI Whisper<br/>libwhisper_server.so<br/>:8768 Base Q4_0 (440ms live)<br/>:8767 Large-v3-Turbo Q4_0"]
    BR["🐧 Embedded Proot Runtime<br/>Node.js Bridge (:8765)<br/>+ Google Antigravity CLI (agy)"]
    MCP["🛠️ On-Device Ktor MCP Server<br/>(:8766 · 46 Android + Browser Tools)"]
    FS["📂 /sdcard & /root/projects"]

    UI <-->|"REST + WebSocket"| BR
    UI -->|"Audio Chunks"| BR
    BR <-->|"POST /inference"| WK
    BR <-->|"HTTP MCP (Bearer)"| MCP
    BR <--> FS
    MCP -->|"Accessibility / Browser / OS"| UI
```

See [ARCHITECTURE.md](ARCHITECTURE.md) for full protocol, bridge, and `proot` implementation details.

---

## ❓ FAQ & Troubleshooting

<details>
<summary><b>Does this use someone else's server or share my Google account?</b></summary>

**No.** There is no central server. GitHub Releases only hosts the static APK, the clean zero-credential engine archive, and the optional Whisper model. Once installed, everything runs locally on your phone using your own Google Antigravity sign-in.

</details>

<details>
<summary><b>Do I need Termux or a PC?</b></summary>

**No.** Agy Mobile bundles `proot` and manages its own embedded Linux runtime inside private app storage. It works completely standalone on Wi-Fi or mobile data.

</details>

<details>
<summary><b>Which voice engine should I choose?</b></summary>

- **Whisper Large-v3-Turbo (Default):** Best if you mix languages (e.g., English + Uzbek + Russian) or want 100% offline speech recognition. Tap **Download** in **Settings → Voice & audio** to enable Dual-Model streaming (`base-q4_0` live + `large-v3-turbo-q4_0` final).
- **Google Speech Live:** Best if you speak a single language and want ultra-lightweight ~150 ms streaming with minimal battery/RAM usage.

</details>

<details>
<summary><b>Is iOS (iPhone / iPad) supported?</b></summary>

**Not currently — Agy Mobile is Android-only (`arm64-v8a`).** Apple's iOS sandbox prohibits running embedded Linux `proot` runtimes, spawning local `Node.js` / `agy` CLI / `whisper-server` binaries, drawing floating overlays over other apps, or using Accessibility services to control third-party apps. Supporting iOS in the future would require a companion web/PWA or thin-client app connected to the user's own PC, Mac, or remote server running the `agy` bridge.

</details>

---

## 🧑‍💻 Building From Source

Requires **JDK 17**, **Android SDK (API 35)**, and **Gradle 8.10.2**:

```bash
cd android
gradle assembleDebug   # Debug APK
gradle assembleRelease # Signed Release APK (set KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD)
```

---

<div align="center">
  <sub>Built with Kotlin, Jetpack Compose, Google Antigravity CLI, Ktor, proot, and whisper.cpp KleidiAI.</sub>
</div>
