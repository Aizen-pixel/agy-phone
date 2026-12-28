# Agy Mobile

**Agy Mobile** is a 100% native Android (Kotlin + Jetpack Compose) mobile assistant powered by Google Antigravity CLI (`agy`), an embedded `proot` runtime, offline `whisper.cpp` voice transcription, and **35 on-device Android MCP tools** — all inside a single standalone app with **zero Termux or PC required**.

---

## Features

- **Desktop Antigravity UI on Mobile:** Neutral carbon-charcoal palette, snow animation & composer drift, 2-row composer with `+` photo/camera/file attachments, grouped **Model + Effort** picker, **`Turbo` / `Auto` / `Accept Edits` / `Plan`** tool permission switcher, circular **Context Window** ring, and live **Account Usage & Quotas** sheet.
- **Single Self-Contained App:** Bundles `arm64-v8a` `proot` runtime and downloads a clean, logged-out built-in engine (`Node.js` + `agy` + `whisper-server`) once on first launch.
- **Your Own Account, 100% On-Device:** Built-in **Sign in with Google Antigravity** flow connects directly to *your own* Antigravity account — no middleman server, no shared quotas, and all screen reads/notifications/voice stay locally on your phone.
- **35 Native Phone MCP Tools:** Accessibility screen reading & gestures (`tap`, `swipe`, `type`), Notification Listener, SMS/Calls/Contacts/Calendar, Camera/Flashlight/Clipboard/Alarms, Floating Overlay orb, Hands-Free voice loop, and optional Shizuku shell integration.

---

## 3-Step Install (Any `arm64` Android 10+ Phone)

1. **Install the APK**
   - Download **`Agy-Mobile-v1.0.0-release.apk`** from [GitHub Releases](https://github.com/Aizen-pixel/agy-phone/releases/latest) and install it.
2. **Download the Built-in AI Engine (1 Tap)**
   - Open **Agy Mobile** and tap **Download & Install Engine**.
   - The app downloads `agy-engine-arm64.tar.gz` directly from GitHub Releases, extracts it into private app storage, and boots the local engine automatically.
3. **Sign In & Grant Permissions**
   - Tap **Sign in with Google**, complete sign-in in your browser, paste the authorization code back into **Agy Mobile**, and tap **Complete Sign-In**.
   - Open the **Setup** tab to grant Accessibility, Notification Listener, Floating Overlay, Microphone, and Battery Unrestricted access.

> **Android 13+ / Honor MagicOS / HyperOS Tip:**
> For sideloaded APKs, Android hides Accessibility & Notification Listener toggles until you open **Settings → Apps → Agy Mobile → ⋮ (top-right) → Allow restricted settings**.

---

## Building From Source

Requires **JDK 17**, **Android SDK (API 35)**, and **Gradle 8.10.2**:

```bash
cd android
gradle assembleDebug   # Debug APK
gradle assembleRelease # Signed Release APK (set KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD)
```

See [ARCHITECTURE.md](ARCHITECTURE.md) for the internal bridge, MCP server, and embedded `proot` architecture.
