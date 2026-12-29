# Agy Mobile

**Agy Mobile** is a 100% native Android (Kotlin + Jetpack Compose) mobile workspace powered by Google Antigravity CLI (`agy`), an embedded `proot` runtime, native ARM64 KleidiAI `whisper.cpp` live voice transcription, and **46 on-device Android + Browser + Interactive UI MCP tools** — all inside a single standalone app with **zero Termux, zero server, and zero PC required**.

---

## What's New in `v1.1.0`

- **Exact Desktop Antigravity Task & Diff UI:** Animated 2×2 pulsing-dot `Working for Xs` step progress cards, collapsible activity timeline, clickable **`Edited [EXT] file +add -del`** native code/diff inspector sheet, and clickable full-screen image lightbox with Save.
- **Native ARM64 KleidiAI Dual-Model Streaming Whisper (`libwhisper_server.so`):**
  - Runs natively outside `proot` with hardware ARMv8.2 `FP16 + DOTPROD + I8MM + KleidiAI` acceleration (3.5×–11× faster than `proot` CPU).
  - Ships ready with **`ggml-base-q4_0.bin`** (~440 ms live word-by-word streaming as you speak) + **1-tap download in Settings → Voice & audio** for **`ggml-large-v3-turbo-q4_0.bin`** (452 MB) for multilingual code-switching (English, Uzbek, Russian, Turkish, and 95+ languages).
  - Switch anytime between **Whisper Large-v3-Turbo (Multilingual)** and **Google Speech Live** in Settings.
- **Resizable Responsive Agy Mobile Mini Overlay:** Floating draggable & corner-resizable overlay (`Compact` / `Medium` / `Large` adaptive tiers) with full Markdown, inline images, slash commands (`/`), `@` mentions, and animated task cards over any app.
- **All Files Access (`/sdcard`):** Built-in permission card in Setup + `/sdcard` and `/storage/emulated/0` mounted directly inside the embedded Linux environment so Agy can read/write files anywhere on your phone.

---

## Core Features

- **Desktop Antigravity UI on Mobile:** Neutral carbon-charcoal palette (plus `/theme` live recoloring), drifting snow + snowdrift, 2-row composer pinned directly above the keyboard, `+` photo/camera/file attachments, grouped **Model + Effort** picker, **`Turbo` / `Auto` / `Accept Edits` / `Plan`** permission switcher, circular **Context Window** ring, and live **Account Usage & Quotas**.
- **Every Slash Command (`/`) & `@` Mentions:** Live autocomplete for 45+ Antigravity commands (`/plan`, `/grill-me`, `/goal`, `/swarm`, `/teamwork`, `/boost`, `/run-workflow`, `/browser`, `/generative_ui`, `/schedule`, `/automation`, `/btw`, `/diff`, `/artifact`, `/projects`, `/plugin`, `/mcp`, `/agents`, `/terminal`, `/fork`, `/rewind`, `/compact`, `/rename`, `/copy`, `/theme`, `/remote-control`, and dynamic `/<skill>` discovery).
- **Full Native Sidebar Workspace:** Projects & File Explorer (`/root/projects` + `/sdcard/AgyProjects`), Git Diff & Artifacts Review, Plugins / Skills / Rules / MCP / Custom Agents manager, Swarm Board, Background Automations, Built-in Chromium Browser (`localhost` + Take Control / Hand Back), Integrated Terminal, and SSH.
- **100% Private & Your Own Account:** No middleman server and no shared quotas — every user signs into **their own Google Antigravity account** on-device, and all voice/files/screen tools stay locally on their phone.

---

## Quick Install (Any `arm64` Android 10+ Phone)

1. **Install the APK**
   - Download **`Agy-Mobile-v1.1.0-release.apk`** from [GitHub Releases](https://github.com/Aizen-pixel/agy-phone/releases/latest) and install it *(allow "Install unknown apps" when prompted)*.
2. **Download the Built-in AI Engine (1 Tap)**
   - Open **Agy Mobile** → **Setup** tab → tap **Download & Install Engine**.
   - The app automatically downloads `agy-engine-arm64.tar.gz` from GitHub Releases and unpacks Node.js + `agy` CLI + Whisper inside private app storage.
3. **Sign In with Your Own Google Account**
   - In **Setup**, tap **Sign in with Google**, complete sign-in in your browser, paste the authorization code back into **Agy Mobile**, and tap **Complete Sign-In**.
4. **Grant Android Permissions (Guided in Setup)**
   - **Microphone** (live streaming voice dictation & hands-free)
   - **Display over other apps** (floating resizable **Agy Mobile Mini**)
   - **Accessibility** & **Notification Listener** (screen control & notifications)
   - **All Files Access** (read/write `/sdcard` files)
5. *(Optional)* **Upgrade Voice to Multilingual Large-v3-Turbo:**
   - Open **Settings → Voice & audio** and tap **Download Large-v3-Turbo (452 MB)** for maximum multilingual accuracy (English, Uzbek, Russian, Turkish, etc.) alongside instant ~440 ms live preview.

> **Android 13+ / Honor MagicOS / HyperOS / OneUI Tip:**
> For sideloaded APKs, Android hides Accessibility & Notification Listener toggles until you open **Settings → Apps → Agy Mobile → ⋮ (top-right) → Allow restricted settings**.

---

## Building From Source

Requires **JDK 17**, **Android SDK (API 35)**, and **Gradle 8.10.2**:

```bash
cd android
gradle assembleDebug   # Debug APK
gradle assembleRelease # Signed Release APK (set KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD)
```

See [ARCHITECTURE.md](ARCHITECTURE.md) for the internal bridge, MCP server, native KleidiAI Whisper, and embedded `proot` architecture.
