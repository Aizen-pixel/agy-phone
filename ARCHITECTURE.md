# Agy Phone — Architecture & Interface Contract

This document is the single source of truth for **Agy Phone** (`com.agyphone.assistant`), ensuring seamless integration between the Termux/Debian `agy` bridge, local `whisper.cpp`, and the native Android app.

## 1. Network Topology & Auth (All `127.0.0.1`)

| Component | Host & Port | Protocol | Auth |
| --- | --- | --- | --- |
| Termux Agy Bridge (`bridge/server.mjs`) | `127.0.0.1:8765` | HTTP REST + WebSocket (`/ws`) | `Authorization: Bearer <TOKEN>` (and `?token=<TOKEN>` on WS) |
| Android Embedded MCP Server (`PhoneMcpServer.kt`) | `127.0.0.1:8766` | Streamable HTTP JSON-RPC (`/mcp`) + `GET /health` | `Authorization: Bearer <TOKEN>` |
| Local `whisper.cpp` Server | `127.0.0.1:8767` | HTTP `POST /inference` | Localhost only |

- **Shared Token**: Generated once by `bridge/start-bridge.sh` (or imported from the Android app) and stored at `/root/.agy-phone/token` (and mirrored to `/sdcard/AgyPhone/token.txt` if user opts in, or pasted/auto-read by the Android app from `/sdcard/AgyPhone/bridge-config.json`!).
  - Wait — `/sdcard/AgyPhone/bridge-config.json` is readable by BOTH Termux AND the Android app (with storage/user flow), OR better: the bridge writes `/root/.agy-phone/token` (chmod 600) AND prints a 1-tap pairing code/token, and the Android app lets the user paste/scan OR auto-launch Termux with the app's own generated token passed via `RUN_COMMAND`!
  - **Best zero-friction flow:** The Android app generates a random 32-byte hex token on first launch, persists it in `SettingsRepository`, and passes `--token <TOKEN>` (via `AGY_PHONE_TOKEN` env / CLI arg) when launching `bridge/start-bridge.sh` via Termux `RUN_COMMAND` — and users can also view/edit the token in Settings if starting manually. Both sides read the same token!

## 2. Bridge API Contract (`http://127.0.0.1:8765`)

### REST Endpoints (header `Authorization: Bearer <TOKEN>`, except `GET /health`)
- `GET /health` → `{ "ok": true, "bridge": "up", "agy": "1.6.4", "whisper": "up"|"down", "phoneMcp": "up"|"down", "activeSessionId": string|null }`
- `GET /models` → `{ "models": [ { "id": "gemini-4-neon-high", "label": "Gemini Neon (High)" }, ... ] }`
- `GET /conversations` → `{ "conversations": [ { "id": string, "agyConversationId": string|null, "title": string, "model": string, "updatedAt": number, "messageCount": number } ] }`
- `POST /conversations` body `{ "title"?: string, "model"?: string }` → `{ "conversation": ... }`
- `GET /conversations/:id/messages` → `{ "messages": [ { "id": string, "role": "user"|"assistant", "text": string, "tools": [ { "name": string, "params": string, "output": string, "state": "ACTIVE"|"DONE"|"ERROR" } ], "timestamp": number } ] }`
- `DELETE /conversations/:id` → `{ "ok": true }`
- `POST /transcribe` (body: raw `audio/wav` 16kHz mono PCM, optional query `?language=auto`) → `{ "text": string, "durationMs": number, "engine": "whisper-server"|"whisper-cli" }`
- `POST /mcp/register` body `{ "mcpUrl": "http://127.0.0.1:8766/mcp", "token": "<TOKEN>" }` → registers `phone` MCP server in `agy` (`agy mcp add --type http --header "Authorization: Bearer <TOKEN>" phone http://127.0.0.1:8766/mcp`).

### WebSocket Protocol (`ws://127.0.0.1:8765/ws?token=<TOKEN>`)

**Client → Bridge:**
- `{ "type": "send_message", "conversationId": string, "text": string, "model"?: string, "voiceMode"?: boolean }`
- `{ "type": "steer", "conversationId": string, "text": string, "model"?: string, "voiceMode"?: boolean }` (cancels active turn if running, immediately sends steering message in the same conversation)
- `{ "type": "stop", "conversationId": string }` (immediately terminates active `agy` turn)
- `{ "type": "set_model", "conversationId": string, "model": string }`

**Bridge → Client:**
- `{ "type": "turn_start", "conversationId": string, "messageId": string }`
- `{ "type": "text_delta", "conversationId": string, "messageId": string, "delta": string }`
- `{ "type": "tool_update", "conversationId": string, "messageId": string, "stepIndex": number, "toolName": string, "state": "ACTIVE"|"DONE"|"ERROR", "params": string, "output": string }`
- `{ "type": "turn_done", "conversationId": string, "messageId": string, "text": string, "agyConversationId": string|null, "status": "SUCCESS"|"CANCELLED"|"ERROR", "error"?: string }`
- `{ "type": "status", "busy": boolean, "activeTool"?: string|null }`
- `{ "type": "error", "message": string }`

## 3. Android MCP Server Contract (`http://127.0.0.1:8766/mcp`)

Implements MCP JSON-RPC 2.0 over HTTP POST (`/mcp`):
- `initialize` → returns `protocolVersion: "2024-11-05"`, `capabilities: { tools: {} }`, `serverInfo: { name: "agy-phone", version: "1.0.0" }`
- `notifications/initialized` → HTTP 202 / `{}`
- `ping` → `{}`
- `tools/list` → lists all 28 phone tools across 6 modules
- `tools/call` → executes tool, emits automation status/tap indicator events, returns `{ "content": [ { "type": "text", "text": "..." }, ... ], "isError"?: boolean }`

### Full Tool Catalog (28 Tools)
1. **Screen UI Automation (Accessibility Service):**
   - `get_screen_tree` (`includeInvisible?: boolean`) — returns indexed compact UI tree with `id`, `text`, `desc`, `resId`, `className`, `bounds`, `clickable`, `editable`, `scrollable`
   - `capture_screenshot` (`savePath?: string`) — hides overlay briefly, captures screenshot to `/sdcard/AgyPhone/screenshots/screen_<ts>.png`, returns path + inline base64 PNG image content block
   - `tap` (`x: number`, `y: number`) — shows tap indicator, dispatches gesture tap
   - `tap_node` (`nodeId: number`) — taps center of node from last `get_screen_tree`
   - `long_press` (`x: number`, `y: number`, `durationMs?: number`)
   - `swipe` (`startX: number`, `startY: number`, `endX: number`, `endY: number`, `durationMs?: number`)
   - `scroll` (`direction: "up"|"down"|"left"|"right"`)
   - `type_text` (`text: string`, `nodeId?: number`, `clearFirst?: boolean`)
   - `global_action` (`action: "home"|"back"|"recents"|"notifications"|"quick_settings"|"power_dialog"|"lock_screen"`)
2. **App & System Utilities:**
   - `list_apps` (`query?: string`, `includeSystem?: boolean`)
   - `launch_app` (`packageOrName: string`)
   - `open_url` (`url: string`)
   - `clipboard_get` ()
   - `clipboard_set` (`text: string`)
   - `set_alarm` (`hour: number`, `minute: number`, `message?: string`)
   - `set_timer` (`seconds: number`, `message?: string`)
3. **Notifications (Notification Listener):**
   - `list_notifications` ()
   - `dismiss_notification` (`key: string`)
   - `reply_notification` (`key: string`, `text: string`)
4. **Contacts, SMS, Calls & Calendar:**
   - `search_contacts` (`query: string`)
   - `add_contact` (`name: string`, `phone: string`, `email?: string`)
   - `read_sms` (`limit?: number`, `sender?: string`)
   - `send_sms` (`phone: string`, `message: string`)
   - `make_call` (`phone: string`)
   - `list_calendar_events` (`daysAhead?: number`)
   - `create_calendar_event` (`title: string`, `startEpochMs: number`, `endEpochMs: number`, `description?: string`, `location?: string`)
5. **Hardware & Sensors:**
   - `get_battery_status` ()
   - `set_flashlight` (`enabled: boolean`)
   - `get_location` ()
   - `media_control` (`action: "play_pause"|"next"|"previous"|"volume_up"|"volume_down"|"mute"|"set_volume"`, `level?: number`)
   - `capture_camera` (`lens?: "back"|"front"`) — saves JPEG to `/sdcard/AgyPhone/photos/` and returns path + base64 image block
6. **Shizuku Integration:**
   - `shizuku_status` ()
   - `shizuku_shell` (`command: string`, `timeoutMs?: number`)
   - `shizuku_setting_get` (`namespace: "system"|"secure"|"global"`, `key: string`)
   - `shizuku_setting_put` (`namespace: "system"|"secure"|"global"`, `key: string`, `value: string`)

## 4. Shared Kotlin Contracts (Between `android-core` and `android-ui`)

Package root: `com.agyphone.assistant`

### Core Singletons / StateFlows exposed by `android-core`:
- `data/Models.kt`:
  - `data class ModelOption(val id: String, val label: String)`
  - `data class ConversationSummary(val id: String, val agyConversationId: String?, val title: String, val model: String, val updatedAt: Long, val messageCount: Int)`
  - `data class ToolActivity(val stepIndex: Int, val name: String, val state: String, val params: String, val output: String)`
  - `data class ChatMessage(val id: String, val role: String, val text: String, val tools: List<ToolActivity> = emptyList(), val timestamp: Long = System.currentTimeMillis(), val isStreaming: Boolean = false)`
  - `data class BridgeHealth(val ok: Boolean, val agyVersion: String?, val whisperUp: Boolean, val phoneMcpUp: Boolean)`
  - `enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }`
  - `enum class VoiceLoopState { IDLE, LISTENING, TRANSCRIBING, THINKING, SPEAKING }`
  - `data class TapEvent(val x: Float, val y: Float, val timestamp: Long = System.currentTimeMillis())`
- `data/AppBus.kt` (object):
  - `val activeAutomationTool: StateFlow<String?>` (non-null while a phone MCP screen/hardware tool is running — triggers overlay auto-collapse into status pill!)
  - `val hideOverlayForCapture: StateFlow<Boolean>` (true briefly before `capture_screenshot` or `tap` so overlay hides cleanly)
  - `val tapEvents: SharedFlow<TapEvent>` (emits `(x, y)` on every `tap` / `tap_node` / `long_press`)
  - `val stopRequested: SharedFlow<Unit>` (emitted when user taps floating red **Stop** button; cancels ongoing agent turn & accessibility gestures)
  - `val openOverlayEvents: SharedFlow<Boolean>` (true = expand overlay, false = collapse; emitted by AssistActivity / QuickSettingsTile)
  - `suspend fun withOverlayHidden(delayMs: Long = 120L, block: suspend () -> T): T`
- `data/SettingsRepository.kt`:
  - `val token: StateFlow<String>` (auto-generated 32-char hex on first run)
  - `val selectedModel: StateFlow<String>` (default `"gemini-4-neon-high"`)
  - `val bridgeHost: StateFlow<String>` (default `"127.0.0.1"`)
  - `val bridgePort: StateFlow<Int>` (default `8765`)
  - `val mcpPort: StateFlow<Int>` (default `8766`)
  - `val ttsEnabled: StateFlow<Boolean>` (default `true`)
  - `val handsFreeDefault: StateFlow<Boolean>` (default `false`)
  - `val voiceLanguage: StateFlow<String>` (default `"auto"`)
  - `val silenceTimeoutMs: StateFlow<Long>` (default `1200L`)
  - `val prootDistroName: StateFlow<String>` (default `"debian"`)
  - Methods: `setToken(String)`, `setSelectedModel(String)`, `setTtsEnabled(Boolean)`, `setVoiceLanguage(String)`, `setSilenceTimeoutMs(Long)`, `setProotDistroName(String)`
- `data/BridgeClient.kt` (singleton initialized in `AgyPhoneApp` via `AppContainer`):
  - `val connectionState: StateFlow<ConnectionState>`
  - `val health: StateFlow<BridgeHealth?>`
  - `val models: StateFlow<List<ModelOption>>`
  - `val conversations: StateFlow<List<ConversationSummary>>`
  - `val currentConversationId: StateFlow<String?>`
  - `val messages: StateFlow<List<ChatMessage>>`
  - `val isBusy: StateFlow<Boolean>`
  - `val activeToolName: StateFlow<String?>`
  - `val lastCompletedReply: SharedFlow<Pair<String, String>>` (`(messageId, finalText)` for TTS in voice loop!)
  - `val errors: SharedFlow<String>`
  - Methods: `connect()`, `disconnect()`, `refreshHealth()`, `refreshModels()`, `refreshConversations()`, `createConversation(title: String? = null)`, `selectConversation(id: String)`, `deleteConversation(id: String)`, `sendMessage(text: String, voiceMode: Boolean = false)`, `steer(text: String, voiceMode: Boolean = false)`, `stopCurrentTurn()`, `setModel(modelId: String)`, `suspend fun transcribeWav(wavBytes: ByteArray, language: String = "auto"): Result<String>`, `suspend fun registerPhoneMcp(): Result<Unit>`
- `data/TermuxLauncher.kt`:
  - `fun launchBridge(context: Context, token: String, prootDistro: String = "debian"): Boolean` (sends `com.termux.RUN_COMMAND` intent to start `bridge/start-bridge.sh`)
  - `fun isTermuxInstalled(context: Context): Boolean`
- `data/AppContainer.kt` (object):
  - Holds initialized singletons: `settings: SettingsRepository`, `bridgeClient: BridgeClient`, `mcpServer: PhoneMcpServer`, `shizukuManager: ShizukuManager`
  - `fun init(context: Context)` (idempotent, called from `AgyPhoneApp.onCreate()`)
- `services/AgyForegroundService.kt`:
  - Starts `PhoneMcpServer` (`127.0.0.1:8766`), connects `BridgeClient`, holds wake/foreground notification, listens to `AppBus.stopRequested` to call `bridgeClient.stopCurrentTurn()`.
  - Companion helpers: `start(context: Context)`, `stop(context: Context)`, `val isRunning: StateFlow<Boolean>`.
- `services/AgyAccessibilityService.kt`:
  - Companion: `val isConnected: StateFlow<Boolean>`, `val instance: AgyAccessibilityService?`
- `services/AgyNotificationService.kt`:
  - Companion: `val isConnected: StateFlow<Boolean>`, `val instance: AgyNotificationService?`
- `shizuku/ShizukuManager.kt`:
  - `val isBinderAlive: StateFlow<Boolean>`
  - `val hasPermission: StateFlow<Boolean>`
  - `fun requestPermission()`
  - `fun init()` / `fun destroy()`
- `overlay/FloatingOverlayService.kt` (owned by `android-ui`, declared in `AndroidManifest.xml` by `android-core`):
  - Companion: `start(context: Context)`, `stop(context: Context)`, `val isRunning: StateFlow<Boolean>`
- `assistant/AssistActivity.kt` & `assistant/AgyQuickSettingsTile.kt` (owned by `android-ui`, declared in `AndroidManifest.xml` by `android-core`).
- `MainActivity.kt` & `AgyPhoneApp.kt` (owned by `android-ui`, declared in `AndroidManifest.xml` by `android-core`).

## 5. Directory Ownership (Swarm Workers)
- `bridge-dev`: `/root/agy-phone/bridge/**`, `/root/agy-phone/rules/**`
- `android-core`: `/root/agy-phone/android/settings.gradle.kts`, `/root/agy-phone/android/build.gradle.kts`, `/root/agy-phone/android/gradle.properties`, `/root/agy-phone/android/gradle/**`, `/root/agy-phone/android/gradlew`, `/root/agy-phone/android/app/build.gradle.kts`, `/root/agy-phone/android/app/proguard-rules.pro`, `/root/agy-phone/android/app/src/main/AndroidManifest.xml`, `/root/agy-phone/android/app/src/main/res/**`, `/root/agy-phone/android/app/src/main/aidl/**`, `/root/agy-phone/android/app/src/main/java/com/agyphone/assistant/{data,mcp,services,tools,shizuku}/**`
- `android-ui`: `/root/agy-phone/android/app/src/main/java/com/agyphone/assistant/{ui,voice,overlay,assistant}/**`, `/root/agy-phone/android/app/src/main/java/com/agyphone/assistant/MainActivity.kt`, `/root/agy-phone/android/app/src/main/java/com/agyphone/assistant/AgyPhoneApp.kt`
- `ci-verifier`: `/root/agy-phone/.github/**`, `/root/agy-phone/scripts/**`, `/root/agy-phone/README.md`, and cross-module verification & fixes after workers finish.
