# Agy Phone

**Agy Phone** (`com.agyphone.assistant`) turns your Android phone (optimized for **HONOR Win / MagicOS** + **Termux `proot-distro`**) into a fully autonomous, voice-driven personal AI assistant powered by your local `agy` CLI, local `whisper.cpp` speech-to-text, an embedded Android MCP server with 35 phone-control tools, and an AMOLED floating overlay.

Everything runs over loopback (`127.0.0.1`) with Bearer token authentication—no third-party relay servers required.

---

## Architecture Overview

```text
┌────────────────────────────────────────────────────────────────────────┐
│                          Android Device                                │
│                                                                        │
│  ┌────────────────────────────────────┐    ws://127.0.0.1:8765/ws     │
│  │       Agy Phone Android App        │◄─────────────────────────────►│
│  │  • AMOLED Chat UI & Model Picker   │    http://127.0.0.1:8765      │
│  │  • Floating Overlay + Assist Tile  │                                │
│  │  • Audio VAD Recorder + TTS Loop   │                                │
│  │  • Accessibility / Notifications   │   ┌────────────────────────┐   │
│  │  • Shizuku Privileged Shell        │   │  Termux + proot-distro │   │
│  │                                    │   │                        │   │
│  │  Embedded Phone MCP Server         │   │  bridge/server.mjs     │   │
│  │  http://127.0.0.1:8766/mcp   ◄─────┼───┼──► agy CLI (MCP)       │   │
│  └────────────────────────────────────┘   │  whisper.cpp server    │   │
│                                           │  http://127.0.0.1:8767 │   │
│                                           └────────────────────────┘   │
└────────────────────────────────────────────────────────────────────────┘
```

| Component | Endpoint | Auth |
| --- | --- | --- |
| Termux Agy Bridge (`bridge/server.mjs`) | `127.0.0.1:8765` (REST + `/ws`) | `Authorization: Bearer <TOKEN>` / `?token=<TOKEN>` |
| Android Embedded MCP Server (`PhoneMcpServer`) | `127.0.0.1:8766` (`/mcp`, `/health`) | `Authorization: Bearer <TOKEN>` |
| Local `whisper.cpp` Server | `127.0.0.1:8767` (`/inference`) | Localhost only |

**Zero-friction auth flow:** On first launch, Agy Phone generates a random 32-char hex token and stores it in Settings. When you tap **Launch Termux Bridge** in the app's Setup screen, it launches Termux via `RUN_COMMAND` and passes that exact token to `bridge/start-bridge.sh` (you can also view or edit the token manually in **Settings**).

---

## 1. Termux & Bridge Setup

### Enable External Apps in Termux
Allow Agy Phone to start the bridge with one tap via `com.termux.RUN_COMMAND`:

```bash
mkdir -p ~/.termux
echo "allow-external-apps=true" >> ~/.termux/termux.properties
termux-reload-settings
```

### Install Dependencies & Build Local `whisper.cpp`
Inside your Termux `proot-distro` (default: `debian`) where `agy` is installed:

```bash
cd /root/agy-phone/bridge
npm install

# Optional (recommended for local voice): builds whisper.cpp for aarch64
# and downloads ggml-base.bin (~142 MB) into bridge/models/
./setup-whisper.sh
```

### Start the Bridge Manually (or via App)
```bash
cd /root/agy-phone/bridge
./start-bridge.sh
```
This starts `whisper-server` (if compiled), launches `bridge/server.mjs` on `127.0.0.1:8765`, installs `rules/agy-phone.md` into `/root/.gemini/antigravity-cli/rules/`, and registers the `phone` MCP server (`http://127.0.0.1:8766/mcp`) in `agy`.

To stop the bridge:
```bash
/root/agy-phone/bridge/stop-bridge.sh
```

### Auto-Start on Boot with `Termux:Boot`
Install the **Termux:Boot** app from F-Droid/GitHub, open it once, then run in Termux:

```bash
/root/agy-phone/bridge/install-termux-boot.sh
```
This installs `~/.termux/boot/start-agy-phone.sh` so the bridge starts automatically whenever your phone reboots.

---

## 2. Build & Download the APK via GitHub Actions

No local Android SDK is required—GitHub Actions builds the APK for you automatically.

### Zero-Friction First Build (Debug APK)
1. Push this repository to GitHub on the `main` branch.
2. Open the **Actions** tab → **Build Agy Phone APK** → download `agy-phone-debug-apk` from the workflow run artifacts.
3. Transfer/download the `.apk` on your phone and install it (enable "Install unknown apps" for your browser/files app).

### Optional: Persistent Signed Release APKs
If you want persistent release signing (so future APK updates install cleanly in-place without uninstalling):

1. Run the helper script on any machine with `keytool` (JDK 17):
   ```bash
   ./scripts/generate-keystore.sh
   ```
2. Run the 4 `gh secret set` commands printed by the script to configure:
   - `KEYSTORE_BASE64`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`
3. Push to `main`, trigger **Run workflow** manually (`workflow_dispatch`), or push a version tag (`git tag v1.0.0 && git push origin v1.0.0`) to automatically publish a **GitHub Release** with the signed `.apk` and `.sha256` checksum attached.

---

## 3. Android Permissions & HONOR MagicOS Checklist

Open **Agy Phone → Setup** and work down the live green/amber checklist:

1. **Termux Bridge** — Tap **Launch Termux Bridge** (or start `./start-bridge.sh` manually). Wait until Bridge shows **Connected**.
2. **Register Phone MCP in `agy`** — Tap the button in Setup once the bridge is connected so `agy` can invoke all 35 phone tools.
3. **Accessibility Service** — Enable **Agy Phone** under *Settings → Accessibility → Installed services*. Required for `get_screen_tree`, `capture_screenshot`, taps, swipes, scrolling, typing, and global actions.
4. **Notification Listener** — Enable **Agy Phone** under *Notification access* for listing, dismissing, and replying to notifications.
5. **Display Over Other Apps (Overlay)** — Grant `SYSTEM_ALERT_WINDOW` for the floating launcher orb, quick-chat panel, automation pill, and tap indicator ring.
6. **Runtime Permissions** — Grant Microphone (voice loop), Camera (`capture_camera`), Location, Contacts, SMS, Phone Calls, Calendar, and Notifications as needed.
7. **Shizuku (Optional, Power-User Tools)** — Install & start [Shizuku](https://shizuku.rikka.app/) via Wireless Debugging, then tap **Request Shizuku** in Setup to enable `shizuku_shell`, `shizuku_setting_get`, and `shizuku_setting_put`.
8. **HONOR MagicOS Background Survival** (crucial so MagicOS doesn't kill Agy Phone or Termux):
   - Tap **Battery Optimization Exemption** in Setup for Agy Phone.
   - In *Settings → Battery → App launch*, switch both **Agy Phone** and **Termux** from *Manage automatically* to **Manage manually**, enabling **Auto-launch**, **Secondary launch**, and **Run in background**.
   - In Recent Apps, swipe down on **Agy Phone** and **Termux** to lock them in memory.
   - In *Settings → Apps → Default apps → Digital assistant app*, you can optionally set **Agy Phone** to summon the floating assistant via the system Assist gesture.

---

## 4. Voice Loop & Floating Overlay Tips

- **Push-to-Talk vs. Continuous Hands-Free:**
  - Tap the **Mic** button for a single spoken turn (`AudioRecord` 16 kHz mono WAV → local `whisper.cpp` → `agy` → Android TTS).
  - Toggle **Hands-Free** for a continuous loop: speak naturally, pause (`silenceTimeoutMs`, default `1200 ms`, tunable in **Settings**), hear the spoken response, and the mic automatically resumes listening.
  - Tap anywhere on the voice control during TTS playback to **barge-in** (interrupt speech and start listening immediately).
- **Floating Overlay States:**
  - **Launcher Orb:** Drag anywhere on screen; tap to open the compact Quick-Chat & Voice panel.
  - **Automation Status Pill:** Whenever `agy` runs a screen or hardware tool, the overlay automatically collapses into a slim live status pill showing the active tool and a red **STOP** button.
  - **Tap Ring & Clean Screenshots:** Every tap/long-press flashes a brief non-touchable cyan/violet ring, and the overlay auto-hides briefly during `capture_screenshot` so it never blocks the UI.
- **Quick Summon:** Add the **Agy Phone** Quick Settings tile or trigger the Android **Assist** gesture (`AssistActivity`) to summon the overlay from any app.
- **Mid-Turn Steer & Emergency Stop:** While `agy` is mid-task, type a steering message and tap **Steer** to redirect it in the same conversation, or tap the red **Stop** button (in Chat, Notification, or Floating Pill) to cancel immediately.

---

## 5. Phone MCP Tool Catalog (35 Tools)

| Category | Tools |
| --- | --- |
| **Screen UI Automation** | `get_screen_tree`, `capture_screenshot`, `tap`, `tap_node`, `long_press`, `swipe`, `scroll`, `type_text`, `global_action` |
| **Apps & Utilities** | `list_apps`, `launch_app`, `open_url`, `clipboard_get`, `clipboard_set`, `set_alarm`, `set_timer` |
| **Notifications** | `list_notifications`, `dismiss_notification`, `reply_notification` |
| **Comms & Calendar** | `search_contacts`, `add_contact`, `read_sms`, `send_sms`, `make_call`, `list_calendar_events`, `create_calendar_event` |
| **Hardware & Sensors** | `get_battery_status`, `set_flashlight`, `get_location`, `media_control`, `capture_camera` |
| **Shizuku** | `shizuku_status`, `shizuku_shell`, `shizuku_setting_get`, `shizuku_setting_put` |

---

## Troubleshooting

- **`401 Unauthorized` between App and Bridge:** Open **Settings** in Agy Phone, copy the Auth Token, and restart the bridge with `./start-bridge.sh --token <TOKEN>` (or use **Launch Termux Bridge** in Setup).
- **`whisper: down` in health check:** Run `/root/agy-phone/bridge/setup-whisper.sh` and restart `./start-bridge.sh`. If `whisper-server` isn't running, the bridge automatically falls back to `whisper-cli` if installed.
- **Termux `RUN_COMMAND` fails:** Ensure `allow-external-apps=true` is set in `~/.termux/termux.properties` and run `termux-reload-settings` (or force-stop and reopen Termux).
- **Accessibility stops working after reboot:** MagicOS occasionally disables Accessibility services on battery-restricted apps; verify manual App Launch settings and re-enable **Agy Phone** in Accessibility settings.
