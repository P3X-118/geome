#!/usr/bin/env bash
# Build & push legitservices/geome multi-arch image.
#
# Usage:
#   scripts/build-legitservices.sh                    # build only (no push)
#   scripts/build-legitservices.sh --push             # build + push
#   VERSION=v4.0.4-1 scripts/build-legitservices.sh   # override version
#
# Pre-reqs:
#   - docker buildx with multi-arch builder (`docker buildx create --use`)
#   - logged into Docker Hub as a member of `legitservices`
set -euo pipefail

cd "$(dirname "$0")/.."

VERSION="${VERSION:-v4.0.4-1}"
IMAGE_BASE="legitservices/geome"
PLATFORMS="${PLATFORMS:-linux/amd64,linux/arm64}"

PUSH_FLAG="--load"
for arg in "$@"; do
  case "$arg" in
    --push) PUSH_FLAG="--push" ;;
  esac
done

echo "→ building ${IMAGE_BASE}:${VERSION} for ${PLATFORMS}"
docker buildx build \
  --platform "${PLATFORMS}" \
  -f Dockerfile.legitservices \
  -t "${IMAGE_BASE}:${VERSION}" \
  -t "${IMAGE_BASE}:latest" \
  ${PUSH_FLAG} \
  .

echo
if [ "${PUSH_FLAG}" = "--push" ]; then
  echo "✓ pushed ${IMAGE_BASE}:${VERSION} and :latest"
else
  echo "✓ built ${IMAGE_BASE}:${VERSION} locally. Re-run with --push to publish."
fi
