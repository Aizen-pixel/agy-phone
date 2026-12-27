#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WHISPER_DIR="${SCRIPT_DIR}/whisper.cpp"
MODELS_DIR="${SCRIPT_DIR}/models"
MODEL_NAME="${1:-base}"
MODEL_FILE="${MODELS_DIR}/ggml-${MODEL_NAME}.bin"
MODEL_URL="https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-${MODEL_NAME}.bin"

echo "[setup-whisper] Bridge dir: ${SCRIPT_DIR}"
echo "[setup-whisper] Target model: ggml-${MODEL_NAME}.bin"

# 1. Install build tools if missing
NEED_APT=0
for cmd in cmake git curl g++ make; do
  if ! command -v "$cmd" >/dev/null 2>&1; then
    NEED_APT=1
    break
  fi
done

if [ "$NEED_APT" -eq 1 ]; then
  echo "[setup-whisper] Installing required build packages (cmake, build-essential, git, curl)..."
  if [ "$(id -u)" -eq 0 ]; then
    apt-get update && apt-get install -y cmake build-essential git curl ca-certificates
  elif command -v sudo >/dev/null 2>&1; then
    sudo apt-get update && sudo apt-get install -y cmake build-essential git curl ca-certificates
  else
    echo "[setup-whisper] ERROR: Missing build dependencies and not running as root/sudo." >&2
    exit 1
  fi
fi

# 2. Clone or update whisper.cpp
if [ ! -d "${WHISPER_DIR}/.git" ]; then
  echo "[setup-whisper] Cloning whisper.cpp..."
  git clone --depth 1 https://github.com/ggml-org/whisper.cpp.git "${WHISPER_DIR}"
else
  echo "[setup-whisper] Updating existing whisper.cpp checkout..."
  git -C "${WHISPER_DIR}" pull --ff-only || true
fi

# 3. Configure & build whisper-server and whisper-cli optimized for host arch (aarch64 / x86_64)
ARCH="$(uname -m)"
JOBS="$(nproc 2>/dev/null || echo 4)"
CMAKE_EXTRA_FLAGS=()

if [ "${ARCH}" = "aarch64" ] || [ "${ARCH}" = "arm64" ]; then
  echo "[setup-whisper] Configuring whisper.cpp for aarch64 (${JOBS} jobs)..."
  CMAKE_EXTRA_FLAGS+=(
    "-DCMAKE_C_FLAGS=-O3 -march=armv8-a+fp+simd"
    "-DCMAKE_CXX_FLAGS=-O3 -march=armv8-a+fp+simd"
  )
else
  echo "[setup-whisper] Configuring whisper.cpp for ${ARCH} (${JOBS} jobs)..."
fi

cd "${WHISPER_DIR}"
if ! cmake -B build \
  -DCMAKE_BUILD_TYPE=Release \
  -DWHISPER_BUILD_EXAMPLES=ON \
  -DWHISPER_BUILD_SERVER=ON \
  -DWHISPER_BUILD_TESTS=OFF \
  -DGGML_NATIVE=ON \
  "${CMAKE_EXTRA_FLAGS[@]}"; then
  echo "[setup-whisper] Retrying CMake configuration without GGML_NATIVE (proot/emulated CPU fallback)..."
  rm -rf build
  cmake -B build \
    -DCMAKE_BUILD_TYPE=Release \
    -DWHISPER_BUILD_EXAMPLES=ON \
    -DWHISPER_BUILD_SERVER=ON \
    -DWHISPER_BUILD_TESTS=OFF \
    -DGGML_NATIVE=OFF
fi

cmake --build build --target whisper-server whisper-cli -j "${JOBS}"

SERVER_BIN="${WHISPER_DIR}/build/bin/whisper-server"
CLI_BIN="${WHISPER_DIR}/build/bin/whisper-cli"

if [ ! -x "${SERVER_BIN}" ] || [ ! -x "${CLI_BIN}" ]; then
  echo "[setup-whisper] ERROR: Expected binaries not found after build." >&2
  exit 1
fi

# 4. Download ggml model (~142MB for base)
mkdir -p "${MODELS_DIR}"
if [ -f "${MODEL_FILE}" ] && [ "$(wc -c < "${MODEL_FILE}")" -gt 10000000 ]; then
  echo "[setup-whisper] Model already present: ${MODEL_FILE}"
else
  echo "[setup-whisper] Downloading ${MODEL_URL} -> ${MODEL_FILE}..."
  TMP_MODEL="${MODEL_FILE}.part"
  curl -fL --retry 3 --progress-bar -o "${TMP_MODEL}" "${MODEL_URL}"
  mv -f "${TMP_MODEL}" "${MODEL_FILE}"
fi

echo "[setup-whisper] Done!"
echo "  whisper-server: ${SERVER_BIN}"
echo "  whisper-cli:    ${CLI_BIN}"
echo "  model:          ${MODEL_FILE}"
