#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
DISTRO="${AGY_PROOT_DISTRO:-debian}"
TERMUX_HOME=""

while [ "$#" -gt 0 ]; do
  case "$1" in
    --distro)
      DISTRO="${2:-debian}"
      shift 2
      ;;
    --termux-home)
      TERMUX_HOME="${2:-}"
      shift 2
      ;;
    -h|--help)
      echo "Usage: $0 [--distro debian] [--termux-home /data/data/com.termux/files/home]"
      exit 0
      ;;
    *)
      echo "[install-termux-boot] Unknown argument: $1" >&2
      exit 1
      ;;
  esac
done

# 1. Install Agy Phone rule into Antigravity CLI rules directory
RULE_SRC="${REPO_DIR}/rules/agy-phone.md"
RULE_DST_DIR="${AGY_RULES_DIR:-/root/.gemini/antigravity-cli/rules}"
if [ -f "${RULE_SRC}" ]; then
  mkdir -p "${RULE_DST_DIR}"
  cp -f "${RULE_SRC}" "${RULE_DST_DIR}/agy-phone.md"
  echo "[install-termux-boot] Installed rule -> ${RULE_DST_DIR}/agy-phone.md"
fi

# 2. Detect Termux home directory
if [ -z "${TERMUX_HOME}" ]; then
  if [ -n "${PREFIX:-}" ] && [[ "${PREFIX}" == *"com.termux"* ]]; then
    TERMUX_HOME="${HOME}"
  elif [ -d "/data/data/com.termux/files/home" ]; then
    TERMUX_HOME="/data/data/com.termux/files/home"
  fi
fi

BOOT_CONTENT='#!/data/data/com.termux/files/usr/bin/sh
termux-wake-lock
proot-distro login "'"${DISTRO}"'" -- /root/agy-phone/bridge/start-bridge.sh
'

if [ -n "${TERMUX_HOME}" ] && [ -w "${TERMUX_HOME}" ]; then
  BOOT_DIR="${TERMUX_HOME}/.termux/boot"
  BOOT_SCRIPT="${BOOT_DIR}/start-agy-phone.sh"
  mkdir -p "${BOOT_DIR}"
  printf '%s' "${BOOT_CONTENT}" > "${BOOT_SCRIPT}"
  chmod +x "${BOOT_SCRIPT}"
  echo "[install-termux-boot] Installed Termux:Boot script -> ${BOOT_SCRIPT}"
  echo "[install-termux-boot] Ensure the Termux:Boot app is installed and opened once."
else
  echo "[install-termux-boot] Not running directly in Termux (Termux home not accessible from proot)."
  echo "[install-termux-boot] Run this command in the Termux host shell to enable auto-start on boot:"
  echo ""
  echo "  mkdir -p ~/.termux/boot && cat <<'EOF' > ~/.termux/boot/start-agy-phone.sh"
  printf '%s' "${BOOT_CONTENT}"
  echo "EOF"
  echo "  chmod +x ~/.termux/boot/start-agy-phone.sh"
fi
