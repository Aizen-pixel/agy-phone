#!/usr/bin/env bash
set -euo pipefail

# Generate a persistent PKCS12 Android release keystore for Agy Phone
# and print exact `gh secret set` commands for GitHub Actions release signing.

if ! command -v keytool >/dev/null 2>&1; then
  echo "Error: 'keytool' is not installed or not on PATH." >&2
  echo "Install JDK 17 first:" >&2
  echo "  Debian/Ubuntu: sudo apt-get update && sudo apt-get install -y openjdk-17-jre-headless" >&2
  echo "  Termux:        pkg install openjdk-17" >&2
  echo "  macOS:         brew install openjdk@17" >&2
  exit 1
fi

if ! command -v base64 >/dev/null 2>&1; then
  echo "Error: 'base64' command not found." >&2
  exit 1
fi

gen_password() {
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -base64 24 | tr -dc 'A-Za-z0-9' | head -c 24
  else
    LC_ALL=C tr -dc 'A-Za-z0-9' </dev/urandom | head -c 24
  fi
}

KEYSTORE_FILE="${KEYSTORE_FILE:-./agy-phone-release.keystore}"
KEY_ALIAS="${KEY_ALIAS:-agyphone}"
VALIDITY_DAYS="${VALIDITY_DAYS:-10000}"
DNAME="${DNAME:-CN=Agy Phone, OU=Assistant, O=AgyPhone, L=Local, ST=Local, C=US}"

if [ -e "$KEYSTORE_FILE" ]; then
  echo "Error: '$KEYSTORE_FILE' already exists. Refusing to overwrite an existing keystore." >&2
  echo "Set KEYSTORE_FILE=/path/to/new.keystore if you intentionally want a new one." >&2
  exit 1
fi

if [ -z "${KEYSTORE_PASSWORD:-}" ]; then
  KEYSTORE_PASSWORD="$(gen_password)"
fi

if [ -z "${KEY_PASSWORD:-}" ]; then
  KEY_PASSWORD="$KEYSTORE_PASSWORD"
fi

mkdir -p "$(dirname "$KEYSTORE_FILE")"

echo "Generating PKCS12 Android release keystore at: $KEYSTORE_FILE"
keytool -genkeypair \
  -v \
  -storetype PKCS12 \
  -keystore "$KEYSTORE_FILE" \
  -alias "$KEY_ALIAS" \
  -keyalg RSA \
  -keysize 2048 \
  -validity "$VALIDITY_DAYS" \
  -storepass "$KEYSTORE_PASSWORD" \
  -keypass "$KEY_PASSWORD" \
  -dname "$DNAME"

chmod 600 "$KEYSTORE_FILE"

KEYSTORE_B64="$(base64 < "$KEYSTORE_FILE" | tr -d '\n\r')"

cat <<EOF

====================================================================
Keystore generated successfully!
  File:  $KEYSTORE_FILE
  Alias: $KEY_ALIAS

IMPORTANT:
  1. NEVER commit $KEYSTORE_FILE to git (already ignored by .gitignore).
  2. Back up $KEYSTORE_FILE and the passwords below in a password manager.
     Losing the keystore means future APKs cannot upgrade in-place.

Run these commands inside your GitHub repo to enable signed Release APKs:
--------------------------------------------------------------------
gh secret set KEYSTORE_BASE64 --body '${KEYSTORE_B64}'
gh secret set KEYSTORE_PASSWORD --body '${KEYSTORE_PASSWORD}'
gh secret set KEY_ALIAS --body '${KEY_ALIAS}'
gh secret set KEY_PASSWORD --body '${KEY_PASSWORD}'
--------------------------------------------------------------------

Or to build a signed Release APK locally:
  export KEYSTORE_PATH="\$(realpath '${KEYSTORE_FILE}')"
  export KEYSTORE_PASSWORD='${KEYSTORE_PASSWORD}'
  export KEY_ALIAS='${KEY_ALIAS}'
  export KEY_PASSWORD='${KEY_PASSWORD}'
  cd android && ./gradlew assembleRelease
====================================================================
EOF
