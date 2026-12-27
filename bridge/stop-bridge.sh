#!/usr/bin/env bash
set -euo pipefail

STATE_DIR="${AGY_PHONE_STATE_DIR:-/root/.agy-phone}"
BRIDGE_PID_FILE="${STATE_DIR}/bridge.pid"
WHISPER_PID_FILE="${STATE_DIR}/whisper.pid"

stop_pid_file() {
  local name="$1"
  local pid_file="$2"
  if [ -f "${pid_file}" ]; then
    local pid
    pid="$(cat "${pid_file}" 2>/dev/null || true)"
    if [ -n "${pid}" ] && kill -0 "${pid}" 2>/dev/null; then
      echo "[stop-bridge] Stopping ${name} (PID ${pid})..."
      kill "${pid}" 2>/dev/null || true
      for _ in 1 2 3 4 5 6 7 8 9 10; do
        kill -0 "${pid}" 2>/dev/null || break
        sleep 0.25
      done
      if kill -0 "${pid}" 2>/dev/null; then
        echo "[stop-bridge] Force-killing ${name} (PID ${pid})..."
        kill -9 "${pid}" 2>/dev/null || true
      fi
    fi
    rm -f "${pid_file}"
  fi
}

stop_pid_file "agy-phone-bridge" "${BRIDGE_PID_FILE}"
stop_pid_file "whisper-server" "${WHISPER_PID_FILE}"

# Fallback cleanup if started manually without PID files
if command -v pkill >/dev/null 2>&1; then
  pkill -f "agy-phone/bridge/server.mjs" 2>/dev/null || true
  pkill -f "whisper-server.*--port 8767" 2>/dev/null || true
fi

echo "[stop-bridge] Agy Phone bridge stopped."
