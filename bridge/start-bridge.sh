#!/usr/bin/env bash
set -euo pipefail

export PATH="/root/.local/bin:/usr/local/bin:/usr/bin:/bin:${PATH:-}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
STATE_DIR="${AGY_PHONE_STATE_DIR:-/root/.agy-phone}"
TOKEN_FILE="${AGY_PHONE_TOKEN_FILE:-${STATE_DIR}/token}"
PORT="${PORT:-8765}"
MCP_PORT="${MCP_PORT:-8766}"
WHISPER_PORT="${WHISPER_PORT:-8767}"
TOKEN="${AGY_PHONE_TOKEN:-}"
FOREGROUND=0
DAEMON=0

while [ "$#" -gt 0 ]; do
  case "$1" in
    --token)
      TOKEN="${2:-}"
      shift 2
      ;;
    --token=*)
      TOKEN="${1#*=}"
      shift
      ;;
    --port)
      PORT="${2:-8765}"
      shift 2
      ;;
    --port=*)
      PORT="${1#*=}"
      shift
      ;;
    --mcp-port)
      MCP_PORT="${2:-8766}"
      shift 2
      ;;
    --whisper-port)
      WHISPER_PORT="${2:-8767}"
      shift 2
      ;;
    --foreground|-f)
      FOREGROUND=1
      shift
      ;;
    --daemon|-d)
      DAEMON=1
      shift
      ;;
    -h|--help)
      echo "Usage: $0 [--token <TOKEN>] [--port 8765] [--mcp-port 8766] [--whisper-port 8767] [--foreground|--daemon]"
      exit 0
      ;;
    *)
      echo "[start-bridge] Unknown argument: $1" >&2
      exit 1
      ;;
  esac
done

# Keep bridge in foreground when launched non-interactively so proot --kill-on-exit
# does not immediately terminate node and whisper-server.
if [ "${FOREGROUND}" -eq 0 ] && [ "${DAEMON}" -eq 0 ] && [ ! -t 0 ]; then
  FOREGROUND=1
fi

mkdir -p "${STATE_DIR}"
chmod 700 "${STATE_DIR}"

# 1. Resolve and persist shared auth token (chmod 600)
if [ -z "${TOKEN}" ]; then
  if [ -f "${TOKEN_FILE}" ]; then
    TOKEN="$(tr -d '[:space:]' < "${TOKEN_FILE}")"
  fi
fi

if [ -z "${TOKEN}" ]; then
  if command -v node >/dev/null 2>&1; then
    TOKEN="$(node -e "console.log(require('crypto').randomBytes(32).toString('hex'))")"
  elif command -v openssl >/dev/null 2>&1; then
    TOKEN="$(openssl rand -hex 32)"
  else
    TOKEN="$(head -c 32 /dev/urandom | od -An -tx1 | tr -d ' \n')"
  fi
fi

umask 077
printf '%s\n' "${TOKEN}" > "${TOKEN_FILE}"
chmod 600 "${TOKEN_FILE}"

# 2. Install Agy Phone rule into Antigravity CLI rules directory
RULE_SRC="${REPO_DIR}/rules/agy-phone.md"
RULE_DST_DIR="${AGY_RULES_DIR:-/root/.gemini/antigravity-cli/rules}"
if [ -f "${RULE_SRC}" ]; then
  mkdir -p "${RULE_DST_DIR}"
  cp -f "${RULE_SRC}" "${RULE_DST_DIR}/agy-phone.md"
  echo "[start-bridge] Installed rule -> ${RULE_DST_DIR}/agy-phone.md"
fi

# 3. Auto-register Android phone MCP server in agy with the active token
if command -v agy >/dev/null 2>&1; then
  MCP_URL="http://127.0.0.1:${MCP_PORT}/mcp"
  if agy mcp add --type http --header "Authorization: Bearer ${TOKEN}" phone "${MCP_URL}" >/dev/null 2>&1; then
    echo "[start-bridge] Registered MCP server 'phone' -> ${MCP_URL}"
  else
    echo "[start-bridge] Warning: 'agy mcp add' returned non-zero (will retry via /mcp/register)." >&2
  fi
else
  echo "[start-bridge] Warning: 'agy' binary not found in PATH." >&2
fi

# 4. Start local whisper-server if built and model exists (skip if native Android KleidiAI whisper-server is active)
WHISPER_SERVER="${SCRIPT_DIR}/whisper.cpp/build/bin/whisper-server"
if [ -z "${WHISPER_MODEL:-}" ]; then
  for candidate in \
    "${SCRIPT_DIR}/models/ggml-large-v3-turbo-q4_0.bin" \
    "${SCRIPT_DIR}/models/ggml-large-v3-turbo-q5_0.bin" \
    "${SCRIPT_DIR}/models/ggml-large-v3-turbo.bin" \
    "${SCRIPT_DIR}/models/ggml-small-q4_0.bin" \
    "${SCRIPT_DIR}/models/ggml-small-q5_1.bin" \
    "${SCRIPT_DIR}/models/ggml-small.bin" \
    "${SCRIPT_DIR}/models/ggml-base-q4_0.bin" \
    "${SCRIPT_DIR}/models/ggml-base.bin"; do
    if [ -f "${candidate}" ]; then
      WHISPER_MODEL="${candidate}"
      break
    fi
  done
fi
WHISPER_MODEL="${WHISPER_MODEL:-${SCRIPT_DIR}/models/ggml-base.bin}"
WHISPER_PID_FILE="${STATE_DIR}/whisper.pid"

if [ "${AGY_NATIVE_WHISPER:-0}" = "1" ]; then
  echo "[start-bridge] Using native Android KleidiAI whisper-server on 127.0.0.1:${WHISPER_PORT}."
elif [ -x "${WHISPER_SERVER}" ] && [ -f "${WHISPER_MODEL}" ]; then
  WHISPER_RUNNING=0
  if [ -f "${WHISPER_PID_FILE}" ]; then
    OLD_WPID="$(cat "${WHISPER_PID_FILE}" 2>/dev/null || true)"
    if [ -n "${OLD_WPID}" ] && kill -0 "${OLD_WPID}" 2>/dev/null && grep -qa "whisper-server" "/proc/${OLD_WPID}/cmdline" 2>/dev/null; then
      if grep -qa "$(basename "${WHISPER_MODEL}")" "/proc/${OLD_WPID}/cmdline" 2>/dev/null; then
        WHISPER_RUNNING=1
      else
        echo "[start-bridge] Switching whisper-server to newer model $(basename "${WHISPER_MODEL}")..."
        kill "${OLD_WPID}" 2>/dev/null || true
        sleep 0.5
        rm -f "${WHISPER_PID_FILE}"
      fi
    else
      rm -f "${WHISPER_PID_FILE}"
    fi
  fi
  if [ "${WHISPER_RUNNING}" -eq 0 ] && command -v curl >/dev/null 2>&1; then
    if curl -fsS --max-time 1 "http://127.0.0.1:${WHISPER_PORT}/" >/dev/null 2>&1; then
      WHISPER_RUNNING=1
    fi
  fi

  if [ "${WHISPER_RUNNING}" -eq 0 ]; then
    CORES="$(nproc 2>/dev/null || echo 4)"
    if [ "${CORES}" -ge 8 ]; then
      THREADS=6
    elif [ "${CORES}" -gt 4 ]; then
      THREADS=4
    else
      THREADS="${CORES}"
    fi
    echo "[start-bridge] Starting whisper-server ($(basename "${WHISPER_MODEL}")) on 127.0.0.1:${WHISPER_PORT} (${THREADS} threads)..."
    nohup "${WHISPER_SERVER}" \
      -m "${WHISPER_MODEL}" \
      --host 127.0.0.1 \
      --port "${WHISPER_PORT}" \
      -t "${THREADS}" \
      -l auto \
      -bo 1 \
      -nt \
      -nf \
      -sns \
      -fa \
      </dev/null >> "${STATE_DIR}/whisper.log" 2>&1 &
    echo $! > "${WHISPER_PID_FILE}"
  else
    echo "[start-bridge] whisper-server already running (PID $(cat "${WHISPER_PID_FILE}"))."
  fi
else
  echo "[start-bridge] whisper-server or model not found (run bridge/setup-whisper.sh to enable local STT)."
fi

# 5. Ensure bridge Node dependencies are installed
if [ ! -d "${SCRIPT_DIR}/node_modules/ws" ]; then
  echo "[start-bridge] Installing Node dependencies..."
  (cd "${SCRIPT_DIR}" && npm install --omit=dev)
fi

# 6. Stop existing bridge instance if running so new token/config takes effect
BRIDGE_PID_FILE="${STATE_DIR}/bridge.pid"
if [ -f "${BRIDGE_PID_FILE}" ]; then
  OLD_BPID="$(cat "${BRIDGE_PID_FILE}" 2>/dev/null || true)"
  if [ -n "${OLD_BPID}" ] && kill -0 "${OLD_BPID}" 2>/dev/null; then
    echo "[start-bridge] Restarting existing bridge (PID ${OLD_BPID})..."
    kill "${OLD_BPID}" 2>/dev/null || true
    for _ in 1 2 3 4 5 6; do
      kill -0 "${OLD_BPID}" 2>/dev/null || break
      sleep 0.25
    done
    kill -9 "${OLD_BPID}" 2>/dev/null || true
  fi
  rm -f "${BRIDGE_PID_FILE}"
fi
pkill -f "^node ${SCRIPT_DIR}/server\.mjs" 2>/dev/null || true

# 7. Start bridge/server.mjs
export PORT="${PORT}"
export AGY_PHONE_TOKEN="${TOKEN}"
export AGY_PHONE_TOKEN_FILE="${TOKEN_FILE}"
export WHISPER_URL="http://127.0.0.1:${WHISPER_PORT}"
export PHONE_MCP_URL="http://127.0.0.1:${MCP_PORT}"

if [ "${FOREGROUND}" -eq 1 ]; then
  echo "[start-bridge] Running bridge in foreground on http://127.0.0.1:${PORT}..."
  exec node "${SCRIPT_DIR}/server.mjs" --port "${PORT}"
fi

echo "[start-bridge] Starting bridge server on http://127.0.0.1:${PORT}..."
nohup node "${SCRIPT_DIR}/server.mjs" --port "${PORT}" \
  </dev/null >> "${STATE_DIR}/bridge.log" 2>&1 &
BPID=$!
echo "${BPID}" > "${BRIDGE_PID_FILE}"

# Wait briefly for health endpoint to come up
READY=0
for _ in 1 2 3 4 5 6 7 8 9 10; do
  if ! kill -0 "${BPID}" 2>/dev/null; then
    echo "[start-bridge] ERROR: bridge exited unexpectedly. Check ${STATE_DIR}/bridge.log" >&2
    tail -n 20 "${STATE_DIR}/bridge.log" >&2 || true
    exit 1
  fi
  if command -v curl >/dev/null 2>&1; then
    if curl -fsS "http://127.0.0.1:${PORT}/health" >/dev/null 2>&1; then
      READY=1
      break
    fi
  else
    READY=1
    break
  fi
  sleep 0.3
done

if [ "${READY}" -eq 1 ]; then
  echo "[start-bridge] Agy Phone Bridge is UP (PID ${BPID})"
  echo "  HTTP/WS: http://127.0.0.1:${PORT}"
  echo "  Token:   ${TOKEN_FILE}"
  echo "  Logs:    ${STATE_DIR}/bridge.log"
else
  echo "[start-bridge] Bridge started (PID ${BPID}); health endpoint still initializing."
fi
