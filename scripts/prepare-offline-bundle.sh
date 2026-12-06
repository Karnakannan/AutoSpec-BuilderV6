#!/usr/bin/env bash
set -euo pipefail

echo "=== Preparing Offline Antora Bundle for AutoSpec Generator ==="
BUNDLE_DIR="src/main/resources/antora-bundle"
TMP_DIR="target/antora-bundle-tmp"

rm -rf "$TMP_DIR"
mkdir -p "$TMP_DIR" "$BUNDLE_DIR"

(
  cd "$TMP_DIR"
  npm init -y
  npm install --no-audit --no-fund @antora/cli @antora/site-generator
)

echo "Zipping Antora runtime into $BUNDLE_DIR/antora-runtime.zip ..."
(cd "$TMP_DIR" && zip -qr "../../$BUNDLE_DIR/antora-runtime.zip" .)

echo "Downloading Antora UI bundle into $BUNDLE_DIR/ui-bundle.zip ..."
curl -fsSL "https://gitlab.com/antora/antora-ui-default/-/jobs/artifacts/HEAD/raw/build/ui-bundle.zip?job=bundle-stable" \
  -o "$BUNDLE_DIR/ui-bundle.zip"

echo ""
echo "[DONE] Bundled Antora files are ready in $BUNDLE_DIR."
echo "Now run: mvn clean package -DskipTests"
