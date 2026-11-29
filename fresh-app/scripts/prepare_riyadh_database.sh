#!/usr/bin/env bash
set -euo pipefail

SOURCE_DIR="${1:?Pass extracted GitHub Actions artifact directory}"
APP_DIR="${2:?Pass Android app directory}"
EXPECTED_SHA="0b3856d9934f08626e39984b4cca9c52ad529b708411d958f6bfd92a651f0fc1"
DB_NAME="hamed_smart_delivery_riyadh.sqlite"
SOURCE_DB="$SOURCE_DIR/$DB_NAME"
ASSET_DIR="$APP_DIR/src/main/assets"
TARGET_DB="$ASSET_DIR/$DB_NAME"

if [[ ! -f "$SOURCE_DB" ]]; then
  echo "Missing original Riyadh database: $SOURCE_DB" >&2
  exit 10
fi

ACTUAL_SHA="$(sha256sum "$SOURCE_DB" | awk '{print $1}')"
if [[ "$ACTUAL_SHA" != "$EXPECTED_SHA" ]]; then
  echo "Riyadh database checksum mismatch. Expected $EXPECTED_SHA, got $ACTUAL_SHA" >&2
  exit 11
fi

mkdir -p "$ASSET_DIR"
cp "$SOURCE_DB" "$TARGET_DB"
COPIED_SHA="$(sha256sum "$TARGET_DB" | awk '{print $1}')"
[[ "$COPIED_SHA" == "$EXPECTED_SHA" ]]

echo "Verified original Riyadh database copied into Android assets."
echo "SHA-256: $COPIED_SHA"
